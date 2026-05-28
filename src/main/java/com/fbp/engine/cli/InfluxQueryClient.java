package com.fbp.engine.cli;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.QueryApi;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

// InfluxDB Flux 쿼리 클라이언트 - 도메인 통계 조회
@Slf4j
public class InfluxQueryClient {

    private InfluxDBClient client;
    private QueryApi queryApi;
    private final String orgName;
    private final String url;
    private final String token;

    public InfluxQueryClient(String url, String token, String org) {
        this.url = url;
        this.token = token;
        this.orgName = org;
        this.client = InfluxDBClientFactory.create(url, token.toCharArray(), org);
        this.queryApi = this.client.getQueryApi();
    }

    // 센서 통계 조회 - window, range 지원
    public List<Map<String, Object>> querySensorStats(String sensorName, String window, String range) {
        String bucket = switch (window) {
            case "1m" -> "fbp-stats-1m";
            case "1h" -> "fbp-stats-1h";
            case "1d" -> "fbp-stats-1d";
            default -> "fbp-stats-1m";
        };

        String measurement = "sensor_stats_" + window;

        String flux = """
                from(bucket: "%s")
                  |> range(start: -%s)
                  |> filter(fn: (r) => r._measurement == "%s" and r.sensor_name == "%s")
                  |> pivot(rowKey: ["_time"], columnKey: ["_field"], valueColumn: "_value")
                  |> sort(columns: ["_time"], desc: false)
                """.formatted(bucket, range, measurement, sensorName);

        return this.executeQuery(flux);
    }

    // 센서 목록 조회
    public List<String> querySensorList() {
        String flux = """
                from(bucket: "fbp-stats-1m")
                  |> range(start: -1h)
                  |> filter(fn: (r) => r._measurement == "sensor_stats_1m")
                  |> keep(columns: ["sensor_name"])
                  |> distinct(column: "sensor_name")
                """;

        List<Map<String, Object>> results = this.executeQuery(flux);
        List<String> sensors = new ArrayList<>();

        for (Map<String, Object> row : results) {
            Object name = row.get("sensor_name");

            if (Objects.nonNull(name)) {
                sensors.add(name.toString());
            }
        }

        return sensors;
    }

    // InfluxDB 연결 상태 확인
    public boolean isConnected() {
        try {
            this.queryApi.query("buckets() |> limit(n: 1)", this.orgName);
            return true;
        } catch (Exception e) {
            // 실패 시 클라이언트 전체 재생성
            try {
                this.client.close();
            } catch (Exception ignored) {
            }

            try {
                this.client = InfluxDBClientFactory.create(
                        this.url, this.token.toCharArray(), this.orgName);
                this.queryApi = this.client.getQueryApi();
                this.queryApi.query("buckets() |> limit(n: 1)", this.orgName);
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    // 일반 Flux 쿼리 실행
    public List<Map<String, Object>> executeQuery(String flux) {
        List<Map<String, Object>> results = new ArrayList<>();

        try {
            List<FluxTable> tables = this.queryApi.query(flux, this.orgName);

            for (FluxTable table : tables) {
                for (FluxRecord record : table.getRecords()) {
                    Map<String, Object> row = new LinkedHashMap<>();

                    row.put("_time", record.getTime());

                    record.getValues().forEach((k, v) -> {
                        if (!k.startsWith("_") || k.equals("_value")) {
                            row.put(k, v);
                        }
                    });

                    results.add(row);
                }
            }
        } catch (Exception e) {
            log.error("[InfluxQueryClient] 쿼리 실패: {}", e.getMessage());
        }

        return results;
    }

    public void close() {
        this.client.close();
        ;
    }
}