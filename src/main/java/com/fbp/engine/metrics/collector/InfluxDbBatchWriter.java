package com.fbp.engine.metrics.collector;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.write.Point;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

// InfluxDB 배치 Writer (배치 전송) (Cold Path 전용 스레드)
@Slf4j
public class InfluxDbBatchWriter {

    private final InfluxDbConfig config;
    private final InfluxDBClient client;

    record PointWithBucket(Point point, String bucket) {
    }

    // 배치 큐
    private final ConcurrentLinkedQueue<PointWithBucket> batchQueue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger batchSize = new AtomicInteger(0);

    // 우선 보존 버퍼 - flow_events, sensor_stats_*
    private final ConcurrentLinkedQueue<PointWithBucket> priorityBuffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger priorityBufferSize = new AtomicInteger(0);

    // 일반 버퍼 - sensor_raw, node_stats, wire_stats 등
    private final ConcurrentLinkedQueue<PointWithBucket> normalBuffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger normalBufferSize = new AtomicInteger(0);

    // bucket 별 WriteApi 맵
    private final Map<String, WriteApiBlocking> writeApis = new ConcurrentHashMap<>();

    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            runnable -> {
                Thread thread = new Thread(runnable, "InfluxDB-Writer");
                thread.setDaemon(true);

                return thread;
            });

    public InfluxDbBatchWriter(InfluxDbConfig config) {

        this.config = config;
        this.client = InfluxDBClientFactory.create(
                config.getUrl(),
                config.getToken().toCharArray(),
                config.getOrg(),
                config.getBucket()
        );

        // bucket 별 WriteApi 초기화
        List.of(
                InfluxDbConfig.BUCKET_RAW,
                InfluxDbConfig.BUCKET_STATS_1M,
                InfluxDbConfig.BUCKET_STATS_1H,
                InfluxDbConfig.BUCKET_STATS_1D,
                InfluxDbConfig.BUCKET_EVENTS,
                InfluxDbConfig.BUCKET_METRICS
        ).forEach(bucket -> this.writeApis.put(bucket, this.client.getWriteApiBlocking()));
    }

    public void start() {

        // flush_interval_mx 마다 배치 전송
        this.scheduler.scheduleAtFixedRate(
                this::flush,
                config.getFlushIntervalMs(),
                config.getFlushIntervalMs(),
                TimeUnit.MILLISECONDS
        );

        log.info("[InfluxDbBatchWriter] 시작 - flushInterval = {}ms, batchSize = {}", config.getFlushIntervalMs(), config.getBatchSize());
    }

    public void write(Point point) {

        // Point를 bucket과 함께 저장

        String measurement = this.extractMeasurement(point);
        String bucket = InfluxDbConfig.getBucketForMeasurement(measurement);

        this.batchQueue.offer(new PointWithBucket(point, bucket));

        int size = this.batchSize.incrementAndGet();

        // batchSize 초과 시 즉시 flush
        if (size >= config.getBatchSize()) {
            this.scheduler.execute(this::flush);
        }
    }

    private String extractMeasurement(Point point) {

        String lineProtocol = point.toLineProtocol();

        int index = lineProtocol.indexOf(',');

        if (index == -1) {
            index = lineProtocol.indexOf(' ');
        }

        return index == -1 ? lineProtocol : lineProtocol.substring(0, index);
    }

    private void flush() {

        if (this.batchQueue.isEmpty() && this.priorityBuffer.isEmpty() && this.normalBuffer.isEmpty()) {
            return;
        }

        // bucket 별 Point 묶기
        Map<String, List<Point>> bucketPoints = new HashMap<>();

        // 우선 버퍼 먼저
        PointWithBucket buffered;
        while (Objects.nonNull(buffered = this.priorityBuffer.poll())) {
            bucketPoints.computeIfAbsent(buffered.bucket(), k -> new ArrayList<>()).add(buffered.point());
            this.priorityBufferSize.decrementAndGet();
        }

        // 일반 버퍼
        while (Objects.nonNull(buffered = this.normalBuffer.poll())) {
            bucketPoints.computeIfAbsent(buffered.bucket(), k -> new ArrayList<>()).add(buffered.point());
            this.normalBufferSize.decrementAndGet();
        }

        // 배치 큐
        PointWithBucket pwb;
        while (Objects.nonNull(pwb = this.batchQueue.poll())) {
            bucketPoints.computeIfAbsent(pwb.bucket(), k -> new ArrayList<>()).add(pwb.point());
            this.batchSize.decrementAndGet();
        }

        if (bucketPoints.isEmpty()) {
            return;
        }

        // bucket별 전송
        for (Map.Entry<String, List<Point>> entry : bucketPoints.entrySet()) {
            String bucket = entry.getKey();
            List<Point> points = entry.getValue();

            int attempts = 0;
            long backoff = this.config.getInitialBackoffMs();

            while (attempts < config.getMaxRetryAttempts()) {
                try {
                    this.writeApis.get(bucket).writePoints(config.getOrg(), bucket, points);
                    log.debug("[InfluxDbBatchWriter] bucket={}, {}건 전송 완료", bucket, points.size());
                    break;
                } catch (Exception e) {
                    attempts++;
                    log.warn("[InfluxDbBatchWriter] 전송 실패 {}/{}: {}", attempts, config.getMaxRetryAttempts(), e.getMessage());

                    if (attempts < config.getMaxRetryAttempts()) {
                        try {
                            Thread.sleep(backoff);
                        } catch (InterruptedException ex) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                        backoff *= 2;
                    } else {
                        // 영속 실패 시 로컬 버퍼
                        saveToLocalBuffer(points, bucket);
                    }
                }
            }
        }
    }


    private void saveToLocalBuffer(List<Point> points, String bucket) {
        log.error("[InfluxDbBatchWriter] 영속 실패 - 로컬 버퍼에 {}건 저장", points.size());
        for (Point p : points) {
            PointWithBucket pwb = new PointWithBucket(p, bucket);
            if (isPriority(p)) {
                this.priorityBuffer.offer(pwb);
                this.priorityBufferSize.incrementAndGet();
            } else {
                if (this.normalBufferSize.get() >= config.getBufferMaxSize()) {
                    this.normalBuffer.poll();
                    this.normalBufferSize.decrementAndGet();
                    log.warn("[InfluxDbBatchWriter] 일반 버퍼 가득 참 - 오래된 데이터 폐기");
                }
                this.normalBuffer.offer(pwb);
                this.normalBufferSize.incrementAndGet();
            }
        }
    }

    public void stop() {

        this.scheduler.shutdown(); // shutdownNow를 써야 하나?
        this.flush(); // 남은 데이터 전송
        this.client.close();
        log.info("[InfluxDbBatchWriter] 종료");
    }

    private boolean isPriority(Point point) {
        String lineProtocol = point.toLineProtocol();

        return lineProtocol.startsWith("flow_events") || lineProtocol.startsWith("sensor_stats_");
    }
}