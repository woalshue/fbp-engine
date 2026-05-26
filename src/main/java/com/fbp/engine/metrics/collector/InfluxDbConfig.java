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

    // 환경변수 기반 생성 (없으면 기본값)
    public static InfluxDbConfig fromEnv() {
        return new InfluxDbConfig(
                System.getenv().getOrDefault("INFLUX_URL", "http://localhost:8086"),
                System.getenv().getOrDefault("INFLUX_TOKEN", ""),
                System.getenv().getOrDefault("INFLUX_ORG", "fbp"),
                System.getenv().getOrDefault("INFLUX_BUCKET", "fbp-metrics"),
                1000,
                1000,
                5,
                200,
                100_000
        );
    }
}