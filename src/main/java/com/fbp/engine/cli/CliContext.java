package com.fbp.engine.cli;

import lombok.Getter;

// CLI 컨텍스트 - REST API 클라이언트, InfluxDB 클라이언트 보유
@Getter
public class CliContext {

    private final RestApiClient restApiClient;
    private final InfluxQueryClient influxQueryClient;
    private final String engineUrl;

    public CliContext(String engineUrl, String influxUrl, String influxToken, String influxOrg) {
        this.engineUrl = engineUrl;
        this.restApiClient = new RestApiClient(engineUrl);
        this.influxQueryClient = new InfluxQueryClient(influxUrl, influxToken, influxOrg);
    }

    // 기본값으로 생성
    public static CliContext defaultContext() {
        String engineUrl = System.getenv().getOrDefault("FBP_ENGINE_URL", "http://localhost:8080");
        String influxUrl = System.getenv().getOrDefault("INFLUX_URL", "http://localhost:8086");
        String influxToken = System.getenv().getOrDefault("INFLUX_TOKEN", "");
        String influxOrg = System.getenv().getOrDefault("INFLUX_ORG", "fbp");

        return new CliContext(engineUrl, influxUrl, influxToken, influxOrg);
    }
}