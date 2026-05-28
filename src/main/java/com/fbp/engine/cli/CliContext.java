package com.fbp.engine.cli;

import lombok.Getter;

// CLI 컨텍스트 - REST API 클라이언트, InfluxDB 클라이언트 보유
@Getter
public class CliContext {

    private final RestApiClient restApiClient;
    private final InfluxQueryClient influxQueryClient;
    private final String engineUrl;
    private final String engineId; // CLI 프롬프트에 표시 (null이면 단일 엔진 모드)

    public CliContext(String engineUrl, String influxUrl, String influxToken, String influxOrg) {
        this(engineUrl, influxUrl, influxToken, influxOrg, null);
    }

    public CliContext(String engineUrl, String influxUrl, String influxToken, String influxOrg, String engineId) {
        this.engineUrl = engineUrl;
        this.engineId = engineId;
        this.restApiClient = new RestApiClient(engineUrl);
        this.influxQueryClient = new InfluxQueryClient(influxUrl, influxToken, influxOrg);
    }

    // 기본값으로 생성
    public static CliContext defaultContext() {
        String engineUrl = System.getenv().getOrDefault("FBP_ENGINE_URL", "http://localhost:8080");
        String influxUrl = System.getenv().getOrDefault("INFLUX_URL", "http://localhost:8086");
        String influxToken = System.getenv().getOrDefault("INFLUX_TOKEN", "");
        String influxOrg = System.getenv().getOrDefault("INFLUX_ORG", "fbp");
        String engineId = System.getenv("FBP_ENGINE_ID");

        return new CliContext(engineUrl, influxUrl, influxToken, influxOrg, engineId);
    }
}