package com.fbp.engine.metrics.collector;

import com.fbp.engine.parser.FlowDefinition;
import com.influxdb.client.write.Point;
import com.influxdb.client.domain.WritePrecision;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

// 전체 메트릭 수집 통합 - Hot/Cold Path 분리
@Slf4j
public class MetricsCollector {

    // Hot Path - lock-free 큐
    private final MetricsQueue queue;

    // Cold Path - 집계기
    private final Map<String, NodeAggregator> nodeAggregators = new ConcurrentHashMap<>();
    private final Map<String, WireAggregator> wireAggregators = new ConcurrentHashMap<>();
    private final Map<String, FlowAggregator> flowAggregators = new ConcurrentHashMap<>();

    // 도메인 메트릭
    private final DomainMetricsExtractor domainExtractor;
    private final TimeWindowBucketer bucketer;

    // InfluxDB Writer
    private final InfluxDbBatchWriter influxWriter;

    // Cold Path 전용 스레드
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "MetricsCollector-Cold");
                thread.setDaemon(true);
                return thread;
            });

    // 드롭 카운터
    private final LongAdder eventDropCount = new LongAdder();

    public MetricsCollector(InfluxDbConfig config) {
        this.queue = new MetricsQueue(100_000);
        this.bucketer = new TimeWindowBucketer();
        this.domainExtractor = new DomainMetricsExtractor(this.queue);
        this.influxWriter = new InfluxDbBatchWriter(config);
    }

    public void start() {
        this.influxWriter.start();

        // Cold Path - 큐 drain 및 집계 (100ms 주기)
        this.scheduler.scheduleAtFixedRate(this::processBatch, 100, 100, TimeUnit.MILLISECONDS);

        // 10초 주기 스냅샷 → InfluxDB
        this.scheduler.scheduleAtFixedRate(this::tick, 10, 10, TimeUnit.SECONDS);

        // 윈도우 flush - 1분 주기
        this.scheduler.scheduleAtFixedRate(this::flushWindows, 1, 1, TimeUnit.MINUTES);

        log.info("[MetricsCollector] 시작");
    }

    public void stop() {
        this.scheduler.shutdown();
        this.influxWriter.stop();
        log.info("[MetricsCollector] 종료");
    }

    // ==================== Hot Path API ====================

    // 노드 입력 이벤트 - Hot Path에서 호출
    public void recordNodeIn(String flowId, String nodeId, long bytes) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.NODE_IN)
                        .flowId(flowId).nodeId(nodeId).bytes(bytes).count(1)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 노드 출력 이벤트
    public void recordNodeOut(String flowId, String nodeId, String portName, long bytes) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.NODE_OUT)
                        .flowId(flowId).nodeId(nodeId).portName(portName).bytes(bytes).count(1)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 노드 처리 시간 이벤트
    public void recordNodeProcess(String flowId, String nodeId, long elapsedNanos) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.NODE_PROCESS)
                        .flowId(flowId).nodeId(nodeId).elapsedNanos(elapsedNanos)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 노드 에러 이벤트
    public void recordNodeError(String flowId, String nodeId) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.NODE_ERROR)
                        .flowId(flowId).nodeId(nodeId)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 연결 전달 이벤트
    public void recordWireDeliver(String flowId, String wireId) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.WIRE_DELIVER)
                        .flowId(flowId).wireId(wireId)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 연결 드롭 이벤트
    public void recordWireDrop(String flowId, String wireId) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.WIRE_DROP)
                        .flowId(flowId).wireId(wireId)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    // 플로우 등록 - 집계기 초기화
    public void registerFlow(FlowDefinition definition) {

        String flowId = definition.getId();
        String transport = definition.isMqttTransport() ? "mqtt" : "local";

        this.flowAggregators.computeIfAbsent(flowId, id -> new FlowAggregator(id, transport));

        // 도메인 메트릭 정의 등록
        if (!definition.getDomainMetrics().isEmpty()) {
            this.domainExtractor.register(flowId, definition.getDomainMetrics());
        }

        log.info("[MetricsCollector] 플로우 등록: flowId={}", flowId);
    }

    // 플로우 제거
    public void unregisterFlow(String flowId) {

        this.flowAggregators.remove(flowId);
        this.nodeAggregators.entrySet().removeIf(e -> e.getKey().startsWith(flowId + ":"));
        this.wireAggregators.entrySet().removeIf(e -> e.getKey().startsWith(flowId + ":"));
        this.domainExtractor.unregister(flowId);

        log.info("[MetricsCollector] 플로우 제거: flowId={}", flowId);
    }

    // ==================== Cold Path ====================

    // 큐 drain 및 집계
    private void processBatch() {

        List<MetricsEvent> batch = this.queue.drain(1000);
        for (MetricsEvent event : batch) {
            this.aggregate(event);
        }
    }

    private void aggregate(MetricsEvent event) {

        switch (event.getType()) {
            case NODE_IN -> {
                NodeAggregator agg = getOrCreateNodeAggregator(event.getFlowId(), event.getNodeId());
                agg.recordIn(event.getBytes());
                FlowAggregator flowAgg = this.flowAggregators.get(event.getFlowId());
                if (flowAgg != null) flowAgg.recordProcessed();
            }
            case NODE_OUT -> {
                NodeAggregator agg = getOrCreateNodeAggregator(event.getFlowId(), event.getNodeId());
                agg.recordOut(event.getBytes());
            }
            case NODE_PROCESS -> {
                NodeAggregator agg = getOrCreateNodeAggregator(event.getFlowId(), event.getNodeId());
                agg.recordProcessing(event.getElapsedNanos());
            }
            case NODE_ERROR -> {
                NodeAggregator agg = getOrCreateNodeAggregator(event.getFlowId(), event.getNodeId());
                agg.recordError();
                FlowAggregator flowAgg = this.flowAggregators.get(event.getFlowId());
                if (flowAgg != null) flowAgg.recordError();
            }
            case WIRE_DELIVER -> {
                WireAggregator agg = getOrCreateWireAggregator(event.getFlowId(), event.getWireId());
                agg.recordDeliver();
            }
            case WIRE_DROP -> {
                WireAggregator agg = getOrCreateWireAggregator(event.getFlowId(), event.getWireId());
                agg.recordDrop();
            }
            case DOMAIN_VALUE -> {
                this.bucketer.record(event.getPortName(), event.getDomainValue(), event.getTimestamp());
            }
        }
    }

    // 10초 주기 스냅샷 → InfluxDB
    private void tick() {

        long now = System.currentTimeMillis();

        // 노드 스냅샷
        this.nodeAggregators.forEach((key, agg) -> {
            NodeAggregator.Snapshot snap = agg.snapshot();
            String[] parts = key.split(":", 2);
            String flowId = parts[0];
            Point point = Point.measurement("node_stats")
                    .addTag("flow_id", flowId)
                    .addTag("node_id", snap.nodeId())
                    .addTag("node_type", snap.nodeType())
                    .addField("in_count", snap.inCount())
                    .addField("out_count", snap.outCount())
                    .addField("in_bytes", snap.inBytes())
                    .addField("out_bytes", snap.outBytes())
                    .addField("avg_time_ms", snap.avgTimeMs())
                    .addField("p99_time_ms", snap.p99TimeMs())
                    .addField("errors", snap.errorCount())
                    .time(now, WritePrecision.MS);
            this.influxWriter.write(point);
        });

        // 플로우 스냅샷
        this.flowAggregators.forEach((flowId, agg) -> {
            FlowAggregator.Snapshot snap = agg.snapshot();
            Point point = Point.measurement("flow_stats")
                    .addTag("flow_id", flowId)
                    .addTag("transport", snap.transport())
                    .addField("processed", snap.processed())
                    .addField("errors", snap.errors())
                    .addField("throughput", snap.throughput())
                    .addField("avg_latency_ms", snap.avgLatencyMs())
                    .time(now, WritePrecision.MS);
            this.influxWriter.write(point);
        });

        // 연결 스냅샷
        this.wireAggregators.forEach((key, agg) -> {
            WireAggregator.Snapshot snap = agg.snapshot();
            String[] parts = key.split(":", 2);
            String flowId = parts[0];
            Point point = Point.measurement("wire_stats")
                    .addTag("flow_id", flowId)
                    .addTag("wire_id", snap.wireId())
                    .addTag("transport", snap.transport())
                    .addField("delivered", snap.delivered())
                    .addField("queue_size", snap.queueSize())
                    .addField("dropped", snap.dropped())
                    .addField("mqtt_rtt_ms", snap.mqttRttMs())
                    .time(now, WritePrecision.MS);
            this.influxWriter.write(point);
        });

        log.debug("[MetricsCollector] tick 완료 - 이벤트 드롭: {}", this.queue.getDropCount());
    }

    // 윈도우 flush
    private void flushWindows() {

        List<TimeWindowBucketer.WindowSnapshot> snapshots = this.bucketer.drainCompleted();
        long now = System.currentTimeMillis();

        for (TimeWindowBucketer.WindowSnapshot snap : snapshots) {

            String measurement = switch (snap.windowSize()) {
                case ONE_MINUTE -> "sensor_stats_1m";
                case ONE_HOUR -> "sensor_stats_1h";
                case ONE_DAY -> "sensor_stats_1d";
            };

            String[] keyParts = snap.key().split(":", 2);
            String sensorName = keyParts[0];
            String location = keyParts.length > 1 ? keyParts[1] : "";

            Point point = Point.measurement(measurement)
                    .addTag("sensor_name", sensorName)
                    .addTag("location", location)
                    .addField("avg", snap.avg())
                    .addField("min", snap.min())
                    .addField("max", snap.max())
                    .addField("count", snap.count())
                    .time(now, WritePrecision.MS);

            this.influxWriter.write(point);
        }
    }

    private NodeAggregator getOrCreateNodeAggregator(String flowId, String nodeId) {

        String key = flowId + ":" + nodeId;
        return this.nodeAggregators.computeIfAbsent(key, k -> new NodeAggregator(nodeId, "unknown"));
    }

    private WireAggregator getOrCreateWireAggregator(String flowId, String wireId) {

        String key = flowId + ":" + wireId;
        return this.wireAggregators.computeIfAbsent(key, k -> new WireAggregator(wireId, "local"));
    }

    public long getEventDropCount() {

        return this.eventDropCount.sum() + this.queue.getDropCount();
    }
}