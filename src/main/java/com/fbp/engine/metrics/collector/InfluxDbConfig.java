package com.fbp.engine.metrics.collector;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// InfluxDB 연결 설정 (환경변수 기반, 코드 기본값)
@Getter
@RequiredArgsConstructor
public class InfluxDbConfig {

    private final String url;
    private final String token;
    private final String org;
    private final String bucket;
    private final int batchSize;
    private final int flushIntervalMs;
    private final int maxRetryAttempts;
    private final int initialBackoffMs;
    private final int bufferMaxSize;
    private final int sampleRate; // sensor_raw 샘플링 - N개 메시지마다 1개 기록

    // bucket 구성
    public static final String BUCKET_RAW = "fbp-raw";       // 7일
    public static final String BUCKET_STATS_1M = "fbp-stats-1m";  // 30일
    public static final String BUCKET_STATS_1H = "fbp-stats-1h";  // 1년
    public static final String BUCKET_STATS_1D = "fbp-stats-1d";  // 영구
    public static final String BUCKET_EVENTS = "fbp-events";    // 영구
    public static final String BUCKET_METRICS = "fbp-metrics";   // 10일 (engine_stats, flow_stats)

    // measurement -> bucket 매핑 메서드
    public static String getBucketForMeasurement(String measurement) {
        return switch (measurement) {
            case "sensor_raw", "node_stats", "wire_stats" -> BUCKET_RAW;
            case "sensor_stats_1m" -> BUCKET_STATS_1M;
            case "sensor_stats_1h" -> BUCKET_STATS_1H;
            case "sensor_stats_1d" -> BUCKET_STATS_1D;
            case "flow_events" -> BUCKET_EVENTS;
            default -> BUCKET_METRICS;
        };
    }

    // 환경변수 기반 생성 (없으면 기본값)
    public static InfluxDbConfig fromEnv() {
        return new InfluxDbConfig(
                System.getenv().getOrDefault("INFLUX_URL", "http://localhost:8086"),
                System.getenv().getOrDefault("INFLUX_TOKEN", ""),
                System.getenv().getOrDefault("INFLUX_ORG", "fbp"),
                System.getenv().getOrDefault("INFLUX_BUCKET", "fbp-metrics"),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_BATCH_SIZE", "1000")),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_FLUSH_INTERVAL_MS", "1000")),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_MAX_RETRY", "5")),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_INITIAL_BACKOFF_MS", "200")),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_BUFFER_MAX_SIZE", "100000")),
                Integer.parseInt(System.getenv().getOrDefault("INFLUX_SAMPLE_RATE", "10"))
        );
    }
}