package com.fbp.engine.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.QueryApi;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import com.influxdb.query.FluxRecord;
import com.influxdb.query.FluxTable;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.parser.FlowDefinition;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

@Slf4j
public class InfluxDbChangeHistoryStore implements ChangeHistoryStore {

    private static final String BUCKET = "fbp-events";
    private static final String MEASUREMENT = "flow_change_history";

    private final InfluxDBClient client;
    private final WriteApiBlocking writeApi;
    private final QueryApi queryApi;
    private final String orgName;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public InfluxDbChangeHistoryStore(InfluxDbConfig config) {
        this.orgName = config.getOrg(); // "iot-lab" 이어야 함
        this.client = InfluxDBClientFactory.create(
                config.getUrl(),
                config.getToken().toCharArray(),
                this.orgName,
                BUCKET);
        this.writeApi = this.client.getWriteApiBlocking();
        this.queryApi = this.client.getQueryApi();
    }

    @Override
    public void save(FlowChangeRecord record) {
        try {
            String snapshotJson = this.objectMapper.writeValueAsString(record.getSnapshot());

            Point point = Point.measurement(MEASUREMENT)
                    .addTag("flow_id", record.getFlowId())
                    .addTag("change_type", record.getChangeType())
                    .addTag("author", record.getAuthor())
                    .addField("revision", record.getRevision())
                    .addField("description", record.getDescription())
                    .addField("snapshot", snapshotJson)
                    .time(record.getTimestamp(), WritePrecision.MS);

            // orgName과 BUCKET 명시적으로 전달
            this.writeApi.writePoint(point); // org, bucket은 클라이어트에 이미 저장됨
            log.debug("[InfluxDbChangeHistoryStore] 저장: flowId={}, revision={}",
                    record.getFlowId(), record.getRevision());
        } catch (Exception e) {
            log.error("[InfluxDbChangeHistoryStore] 저장 실패: {}", e.getMessage());
        }
    }

    @Override
    public List<FlowChangeRecord> getHistory(String flowId) {
        String flux = """
                from(bucket: "%s")
                  |> range(start: -30d)
                  |> filter(fn: (r) => r._measurement == "%s")
                  |> filter(fn: (r) => r.flow_id == "%s")
                  |> pivot(rowKey: ["_time"], columnKey: ["_field"], valueColumn: "_value")
                  |> sort(columns: ["_time"], desc: false)
                """.formatted(BUCKET, MEASUREMENT, flowId);

        return this.executeQuery(flowId, flux);
    }

    @Override
    public Optional<FlowChangeRecord> getRevision(String flowId, String revision) {
        String flux = """
                from(bucket: "%s")
                  |> range(start: -30d)
                  |> filter(fn: (r) => r._measurement == "%s")
                  |> filter(fn: (r) => r.flow_id == "%s")
                  |> pivot(rowKey: ["_time"], columnKey: ["_field"], valueColumn: "_value")
                  |> filter(fn: (r) => r.revision == "%s")
                  |> limit(n: 1)
                """.formatted(BUCKET, MEASUREMENT, flowId, revision);

        List<FlowChangeRecord> records = this.executeQuery(flowId, flux);
        return records.isEmpty() ? Optional.empty() : Optional.of(records.get(0));
    }

    @Override
    public void clearHistory(String flowId) {
        // InfluxDB v2에서 특정 태그 기반 삭제
        try {
            this.client.getDeleteApi().delete(
                    java.time.OffsetDateTime.now().minusYears(10),
                    java.time.OffsetDateTime.now(),
                    "_measurement=\"" + MEASUREMENT + "\" AND flow_id=\"" + flowId + "\"",
                    BUCKET,
                    this.orgName
            );
            log.info("[InfluxDbChangeHistoryStore] 이력 삭제: flowId={}", flowId);
        } catch (Exception e) {
            log.error("[InfluxDbChangeHistoryStore] 이력 삭제 실패: {}", e.getMessage());
        }
    }

    private List<FlowChangeRecord> executeQuery(String flowId, String flux) {
        List<FlowChangeRecord> records = new ArrayList<>();
        try {
            List<FluxTable> tables = this.queryApi.query(flux, this.orgName);
            for (FluxTable table : tables) {
                for (FluxRecord fluxRecord : table.getRecords()) {
                    log.debug("[DEBUG] record values: {}", fluxRecord.getValues());

                    try {
                        String revision = Objects.toString(fluxRecord.getValueByKey("revision"), "");
                        String changeType = Objects.toString(fluxRecord.getValueByKey("change_type"), "");
                        String author = Objects.toString(fluxRecord.getValueByKey("author"), "");
                        String description = Objects.toString(fluxRecord.getValueByKey("description"), "");
                        String snapshotJson = Objects.toString(fluxRecord.getValueByKey("snapshot"), "");

                        FlowDefinition snapshot = null;
                        if (!snapshotJson.isBlank()) {
                            snapshot = this.objectMapper.readValue(snapshotJson, FlowDefinition.class);
                        }

                        FlowChangeRecord record = new FlowChangeRecord(
                                revision, flowId, changeType, description, author, snapshot);
                        records.add(record);
                    } catch (Exception e) {
                        log.warn("[InfluxDbChangeHistoryStore] 레코드 파싱 실패: {}", e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            log.error("[InfluxDbChangeHistoryStore] 조회 실패: {}", e.getMessage());
        }
        return records;
    }
}