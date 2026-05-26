package com.fbp.engine.metrics.collector;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.write.Point;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// InfluxDB 배치 Writer (배치 전송) (Cold Path 전용 스레드)
@Slf4j
public class InfluxDbBatchWriter {

    private final InfluxDbConfig config;
    private final InfluxDBClient client;
    private final WriteApiBlocking writeApi;

    // 배치 큐
    private final ConcurrentLinkedQueue<Point> batchQueue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger batchSize = new AtomicInteger(0);

    // 로컬 버퍼 (InfluxDB 장애 시)
    private final ConcurrentLinkedQueue<Point> localBuffer = new ConcurrentLinkedQueue<>();
    private final AtomicInteger bufferSize = new AtomicInteger(0);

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
        this.writeApi = this.client.getWriteApiBlocking();
    }

    public void start() {

        // flush_interval_mx 마다 배치 전송
        this.scheduler.scheduleAtFixedRate(
                this::flush,
                config.getFlushIntervalMs(),
                config.getFlushIntervalMs(),
                TimeUnit.MICROSECONDS
        );

        log.info("[InfluxDbBatchWriter] 시작 - flushInterval = {}ms, batchSize = {}", config.getFlushIntervalMs(), config.getBatchSize());
    }

    public void write(Point point) {

        this.batchQueue.offer(point);

        int size = this.batchSize.incrementAndGet();

        // batchSize 초과 시 즉시 flush
        if (size >= config.getBatchSize()) {
            this.scheduler.execute(this::flush);
        }
    }

    private void flush() {

        if (this.batchQueue.isEmpty() && this.localBuffer.isEmpty()) {
            return;
        }

        List<Point> points = new ArrayList<>();

        // 로컬 버퍼 먼저 재전송 시도
        Point buffered;
        while (Objects.nonNull(buffered = this.localBuffer.poll())) {
            points.add(buffered);
            this.bufferSize.decrementAndGet();
        }

        // 배치 큐에서 수집
        Point point;
        while (Objects.nonNull(point = this.batchQueue.poll())) {
            points.add(point);
            this.batchSize.decrementAndGet();
        }

        if (points.isEmpty()) {
            return;
        }

        // InfluxDB 전송 (지수 backoff 재시도)
        int attempts = 0;
        long backoff = this.config.getInitialBackoffMs();

        while (attempts < config.getMaxRetryAttempts()) {

            try {
                this.writeApi.writePoints(points);
                log.debug("[InfluxDbBatchWriter] {}건 전송 완료", points.size());
                return;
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

                    backoff *= 2; // 지수 backoff
                }
            }
        }

        // 영속 실패 시 로컬 버퍼에 저장
        log.error("[InfluxDbBatchWriter] 영속 실패 - 로컬 버퍼에 {}건 저장", points.size());
        for (Point p : points) {

            if(this.bufferSize.get() >= config.getBufferMaxSize()) {

                // 버퍼 가득 차면 오래된 것부터 폐기
                this.localBuffer.poll();
                this.bufferSize.decrementAndGet();
                log.warn("[InfluxDbBatchWriter] 로컬 버퍼 가득 참 - 오래된 데이터 폐기");
            }

            this.localBuffer.offer(p);
            this.bufferSize.incrementAndGet();
        }
    }

    public void stop() {

        this.scheduler.shutdown(); // shutdownNow를 써야 하나?
        this.flush(); // 남은 데이터 전송
        this.client.close();
        log.info("[InfluxDbBatchWriter] 종료");
    }
}