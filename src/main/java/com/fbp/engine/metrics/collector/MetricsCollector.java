package com.fbp.engine.metrics.collector;

import com.fbp.engine.parser.FlowDefinition;
import com.influxdb.client.write.Point;
import com.influxdb.client.domain.WritePrecision;
import lombok.extern.slf4j.Slf4j;

import java.net.InetAddress;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

// 전체 메트릭 수집 통합 - Hot/Cold Path 분리
@Slf4j
public class MetricsCollector {

    private final String engineId; // InfluxDB 태그용 엔진 ID (null이면 "default")

    // Hot Path - lock-free 큐
    private final MetricsQueue queue;

    // Cold Path - 집계기
    private final Map<String, NodeAggregator> nodeAggregators = new ConcurrentHashMap<>();
    private final Map<String, WireAggregator> wireAggregators = new ConcurrentHashMap<>();
    private final Map<String, FlowAggregator> flowAggregators = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> ruleHitCounters = new ConcurrentHashMap<>(); // MetricsEvent에 ruleHitCount 집계를 WireAggregator 대신 별도 Map으로 관리
    private final Map<String, CrossEngineAggregator> crossEngineAggregators = new ConcurrentHashMap<>();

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

    // 샘플링 카운터
    private final AtomicInteger sensorRawCounter = new AtomicInteger(0);

    private final InfluxDbConfig config;

    public MetricsCollector(InfluxDbConfig config) {
        this(config, null);
    }

    public MetricsCollector(InfluxDbConfig config, String engineId) {
        this.config = config;
        this.engineId = engineId;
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
    public void recordWireDeliver(String flowId, String wireId, long bytes) {

        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.WIRE_DELIVER)
                        .flowId(flowId).wireId(wireId).bytes(bytes)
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
                agg.recordDeliver(event.getBytes());
            }
            case WIRE_DROP -> {
                WireAggregator agg = getOrCreateWireAggregator(event.getFlowId(), event.getWireId());
                agg.recordDrop();
            }
            case DOMAIN_VALUE -> {
                this.bucketer.record(event.getPortName(), event.getDomainValue(), event.getTimestamp());
            }
            case SENSOR_RAW -> {
                // 샘플링 - sampleRate마다 1개만 기록
                int count = this.sensorRawCounter.incrementAndGet();

                if (count % this.config.getSampleRate() == 0) {
                    Point point = Point.measurement("sensor_raw")
                            .addTag("flow_id", event.getFlowId())
                            .addTag("node_id", event.getNodeId())
                            .addTag("sensor_name", event.getSensorName())
                            .addTag("location", event.getLocation())
                            .addField("value", event.getDomainValue())
                            .time(event.getTimestamp(), WritePrecision.MS);

                    this.influxWriter.write(point);
                }
            }
            case RULE_HIT -> {
                String key = event.getFlowId() + ":" + event.getNodeId() + ":" + event.getPortName();
                this.ruleHitCounters.computeIfAbsent(key, k -> new LongAdder()).increment();
            }
            case FLOW_EVENT -> {
                Point point = Point.measurement("flow_events")
                        .addTag("flow_id", event.getFlowId())
                        .addTag("event_type", event.getEventType())
                        .addTag("user", event.getNodeId()) // nodeId 필드에 user 저장
                        .addField("revision", Objects.nonNull(event.getRevision()) ? event.getRevision() : "")
                        .addField("change_summary", Objects.nonNull(event.getChangeSummary()) ? event.getChangeSummary() : "")
                        .time(event.getTimestamp(), WritePrecision.MS);

                this.influxWriter.write(point);
            }
        }
    }

    // 10초 주기 스냅샷 → InfluxDB
    private void tick() {

        long now = System.currentTimeMillis();
        String eid = this.engineId != null ? this.engineId : "default";

        // engine_stats 추가
        Runtime runtime = Runtime.getRuntime();
        long heapUsed = runtime.totalMemory() - runtime.freeMemory();
        long activeFlows = this.flowAggregators.size();
        long totalNodes = this.nodeAggregators.size();

        Point enginePoint = Point.measurement("engine_stats")
                .addTag("engine_id", eid)
                .addTag("host", this.getHostName())
                .addField("active_flows", activeFlows)
                .addField("total_nodes", totalNodes)
                .addField("heap_used", heapUsed)
                .addField("throughput", this.calcEngineThroughput())
                .addField("errors", this.calcEngineErrors())
                .time(now, WritePrecision.MS);

        this.influxWriter.write(enginePoint);

        // 노드 스냅샷
        this.nodeAggregators.forEach((key, agg) -> {
            NodeAggregator.Snapshot snap = agg.snapshot();
            String[] parts = key.split(":", 2);
            String flowId = parts[0];
            Point point = Point.measurement("node_stats")
                    .addTag("engine_id", eid)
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
                    .addTag("engine_id", eid)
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
                    .addTag("engine_id", eid)
                    .addTag("flow_id", flowId)
                    .addTag("wire_id", snap.wireId())
                    .addTag("transport", snap.transport())
                    .addTag("topic", snap.topic())
                    .addField("delivered", snap.delivered())
                    .addField("queue_size", snap.queueSize())
                    .addField("dropped", snap.dropped())
                    .addField("mqtt_rtt_ms", snap.mqttRttMs())
                    .time(now, WritePrecision.MS);
            this.influxWriter.write(point);
        });

        // rule hit 카운트
        this.ruleHitCounters.forEach((key, counter) -> {
            String[] parts = key.split(":");
            String flowId = parts[0];
            String nodeId = parts[1];
            String ruleName = parts[2];

            Point point = Point.measurement("domain_rule_hits")
                    .addTag("engine_id", eid)
                    .addTag("flow_id", flowId)
                    .addTag("node_id", nodeId)
                    .addTag("rule_name", ruleName)
                    .addField("count", counter.sum())
                    .time(now, WritePrecision.MS);
            this.influxWriter.write(point);
        });

        // cross-engine 통계
        this.crossEngineAggregators.forEach((key, agg) -> {
            CrossEngineAggregator.Snapshot snap = agg.snapshot();
            String[] parts = key.split(":", 2);
            String flowId = parts[0];
            Point point = Point.measurement("cross_engine_stats")
                    .addTag("engine_id", eid)
                    .addTag("flow_id", flowId)
                    .addTag("wire_id", snap.wireId())
                    .addField("published", snap.published())
                    .addField("received", snap.received())
                    .addField("rtt_avg_ms", snap.rttAvgMs())
                    .addField("rtt_p99_ms", snap.rttP99Ms())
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
        return this.wireAggregators.computeIfAbsent(key, k -> new WireAggregator(wireId, "local", ""));
    }

    public long getEventDropCount() {

        return this.eventDropCount.sum() + this.queue.getDropCount();
    }

    private String getHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private double calcEngineThroughput() {
        return this.flowAggregators.values().stream()
                .mapToDouble(agg -> agg.snapshot().throughput())
                .sum();
    }

    private long calcEngineErrors() {
        return this.flowAggregators.values().stream()
                .mapToLong(agg -> agg.snapshot().errors())
                .sum();
    }

    public void recordWireQueueSize(String flowId, String wireId, long queueSize) {
        WireAggregator agg = this.getOrCreateWireAggregator(flowId, wireId);
        agg.updateQueueSize(queueSize);
    }

    public void recordRuleHit(String flowId, String nodeId, String ruleName) {
        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.RULE_HIT)
                        .flowId(flowId)
                        .nodeId(nodeId)
                        .portName(ruleName)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    public void recordFlowEvent(String flowId, String eventType, String user, String revision, String changeSummary) {
        boolean offered = this.queue.offer(
                MetricsEvent.builder(MetricsEvent.Type.FLOW_EVENT)
                        .flowId(flowId)
                        .nodeId(user) // user를 nodeId 필드 재사용
                        .eventType(eventType)
                        .revision(revision)
                        .changeSummary(changeSummary)
                        .build()
        );

        if (!offered) {
            this.eventDropCount.increment();
        }
    }

    public NodeAggregator.Snapshot getNodeSnapshot(String flowId, String nodeId) {
        String key = flowId + ":" + nodeId;
        NodeAggregator agg = this.nodeAggregators.get(key);

        return Objects.nonNull(agg)
                ? agg.snapshot()
                : null;
    }

    public WireAggregator.Snapshot getWireSnapshot(String flowId, String wireId) {
        String key = flowId + ":" + wireId;
        WireAggregator agg = this.wireAggregators.get(key);

        return Objects.nonNull(agg)
                ? agg.snapshot()
                : null;
    }

    public FlowAggregator.Snapshot getFlowSnapshot(String flowId) {
        FlowAggregator agg = this.flowAggregators.get(flowId);

        return Objects.nonNull(agg)
                ? agg.snapshot()
                : null;
    }

    // cross-engine publisher 측 카운트 (큐 바이패스 - 직접 집계)
    public void recordCrossEnginePublish(String flowId, String wireId) {
        getCrossEngineAgg(flowId, wireId).recordPublish();
    }

    // cross-engine subscriber 측 수신 + RTT
    public void recordCrossEngineReceive(String flowId, String wireId, long latencyMs) {
        getCrossEngineAgg(flowId, wireId).recordReceive(latencyMs);
    }

    private CrossEngineAggregator getCrossEngineAgg(String flowId, String wireId) {
        return this.crossEngineAggregators.computeIfAbsent(flowId + ":" + wireId,
                k -> new CrossEngineAggregator(wireId));
    }

    public List<CrossEngineAggregator.Snapshot> getCrossEngineSnapshots(String flowId) {
        return this.crossEngineAggregators.entrySet().stream()
                .filter(e -> e.getKey().startsWith(flowId + ":"))
                .map(e -> e.getValue().snapshot())
                .toList();
    }

    public String getEngineId() {
        return this.engineId;
    }
}