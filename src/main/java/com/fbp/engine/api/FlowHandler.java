package com.fbp.engine.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.MqttBridgeConnection;
import com.fbp.engine.engine.FlowChangeRecord;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.engine.FlowPatchManager;
import com.fbp.engine.metrics.collector.FlowAggregator;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.JsonFlowParser;
import com.fbp.engine.parser.NodeDefinition;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// /flows 엔드포인트 핸들러
@Slf4j
public class FlowHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final FlowPatchManager patchManager;
    private final JsonFlowParser parser = new JsonFlowParser();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final MetricsCollector metricsCollector;

    public FlowHandler(FlowManager flowManager, FlowPatchManager patchManager, MetricsCollector metricsCollector) {
        this.flowManager = flowManager;
        this.patchManager = patchManager;
        this.metricsCollector = metricsCollector;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("GET".equals(method) && "/flows".equals(path)) {
                this.handleList(exchange);

            } else if ("POST".equals(method) && "/flows".equals(path)) {
                this.handleDeploy(exchange);

            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/nodes")) {
                this.handleAddNode(exchange, this.extractFlowId(path));

            } else if ("DELETE".equals(method) && path.matches("/flows/[^/]+/nodes/[^/]+")) {
                this.handleRemoveNode(exchange, this.extractFlowId(path), this.extractLastId(path));

            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/wires")) {
                this.handleAddWire(exchange, this.extractFlowId(path));

            } else if ("DELETE".equals(method) && path.matches("/flows/[^/]+/wires/[^/]+")) {
                this.handleRemoveWire(exchange, this.extractFlowId(path), this.extractLastId(path));

            } else if ("PATCH".equals(method) && path.matches("/flows/[^/]+/nodes/[^/]+/config")) {
                this.handleUpdateConfig(exchange, this.extractFlowId(path), path.split("/")[4]);

            } else if ("GET".equals(method) && path.matches("/flows/[^/]+/history")) {
                this.handleGetHistory(exchange, this.extractFlowId(path));

            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/rollback")) {
                this.handleRollback(exchange, this.extractFlowId(path));

            } else if ("PATCH".equals(method) && path.matches("/flows/[^/]+")) {
                this.handlePatch(exchange, this.extractFlowId(path));

            } else if ("DELETE".equals(method) && path.matches("/flows/[^/]+")) {
                this.handleDelete(exchange, this.extractFlowId(path));

            } else if ("GET".equals(method) && path.matches("/flows/[^/]+") && !path.contains("/nodes") && !path.contains("/wires")) {
                this.handleStatus(exchange, this.extractFlowId(path));

            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/stop")) {
                this.handleStop(exchange, this.extractFlowId(path));

            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/restart")) {
                this.handleRestart(exchange, this.extractFlowId(path));

            } else if ("GET".equals(method) && path.matches("/flows/[^/]+/nodes")) {
                this.handleListNodes(exchange, this.extractFlowId(path));

            } else if ("GET".equals(method) && path.matches("/flows/[^/]+/wires")) {
                this.handleListWires(exchange, this.extractFlowId(path));
            } else if ("POST".equals(method) && path.matches("/flows/[^/]+/start")) {
                this.handleStart(exchange, this.extractFlowId(path));
            } else if ("GET".equals(method) && path.matches("/flows/[^/]+/cross-engine-stats")) {
                this.handleCrossEngineStats(exchange, this.extractFlowId(path));
            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[FlowHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // POST /flows/{id}/start
    private void handleStart(HttpExchange exchange, String flowId) throws IOException {
        try {
            this.flowManager.start(flowId);
            ApiResponse.send(exchange, 200, Map.of(
                    "message", "플로우 시작 완료: " + flowId
            ));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // GET /flows (실행 중인 플로우 목록)
    private void handleList(HttpExchange exchange) throws IOException {
        // 배포된 플로우 아이디 목록(List<String>)을 스트림으로 변환
        // 예: ["flow1", "flow2"]
        List<Map<String, Object>> result = this.flowManager.list().stream()

                // 각 id를 맵으로 변환
                // id로 FlowDefinition을 조회해서 name을 꺼내고, status도 가져옴
                .map(id -> {
                    FlowDefinition definition = this.flowManager.getDefinition(id);

                    // Map.<String, Object>of() 에서 <String, Object>를 명시한 이유는,
                    // 값 타입이 String과 FlowStatus 등 혼합이라 컴파일러가 타입을 추론하지 못해서임
                    return Map.<String, Object>of(
                            "id", id,
                            "name", Objects.nonNull(definition.getName()) ? definition.getName() : "",
                            "status", this.flowManager.getStatus(id).name(),
                            "transport", definition.isMqttTransport() ? "mqtt" : "local",
                            "nodeCount", this.flowManager.getFlow(id).getNodes().size(),
                            "wireCount", this.flowManager.getFlow(id).getConnections().size()
                    );
                })
                .toList(); // 스트림을 다시 List로 수집

        ApiResponse.send(exchange, 200, result);
    }

    // POST /flows (새 플로우 배포)
    private void handleDeploy(HttpExchange exchange) throws IOException {
        // HTTP 요청 본문을 바이트로 읽어서 문자열로 변환
        // POST 요청 시 클라이언트가 보낸 제이슨이 여기에 담겨있음
        String body = new String(exchange.getRequestBody().readAllBytes());

        // 본문 비어있으면 400 Bad Request 반환하고 종료
        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다.");
            return;
        }

        try {
            // 제이슨 문자열을 FlowDefinition 객체로 파싱 (잘못된 제이슨이면 여기서 예외 터짐)
            FlowDefinition definition = this.parser.parse(body);

            // 파싱된 FlowDefinition으로 플로우 배포 (중복 id이면 여기서 예외 터짐)
            this.flowManager.deploy(definition);

            // 배포 성공 시 201 Created와 함께 플로우 id와 상태를 반환
            ApiResponse.send(exchange, 201, Map.of(
                    "id", definition.getId(),
                    "status", "RUNNING"
            ));

            // 실제 요청/응답 예시:
            // POST /flows
            // Body: {"id": "flow1", "nodes": [...], "connections": [...]}

            // 성공: 201 {"id": "flow1", "status": "RUNNING"}
            // 실패: 400 {"message": "이미 배포된 플로우 id: flow1"}
        } catch (Exception e) {
            log.error("[FlowHandler] 배포 실패: {}", e.getMessage(), e);
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // DELETE /flows/{id} (플로우 중지 및 삭제)
    private void handleDelete(HttpExchange exchange, String flowId) throws IOException {
        try {
            this.flowManager.remove(flowId);
            ApiResponse.send(exchange, 200, Map.of(
                    "message", "플로우 삭제 완료: " + flowId
            ));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // POST /flows/{id}/nodes → addNode
    private void handleAddNode(HttpExchange exchange, String flowId) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes());

        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다.");
            return;
        }

        try {
            String author = this.getAuthor(exchange);
            NodeDefinition nodeDef = this.objectMapper.readValue(body, NodeDefinition.class);

            this.patchManager.addNode(flowId, nodeDef, author);

            ApiResponse.send(exchange, 201, Map.of("message", "노드 추가 완료: " + nodeDef.getId()));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // DELETE /flows/{id}/nodes/{nodeId} → removeNode
    private void handleRemoveNode(HttpExchange exchange, String flowId, String nodeId) throws IOException {
        try {
            String author = this.getAuthor(exchange);
            this.patchManager.removeNode(flowId, nodeId, author);

            ApiResponse.send(exchange, 200, Map.of("message", "노드 제거 완료: " + nodeId));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // POST /flows/{id}/wires → addWire
    private void handleAddWire(HttpExchange exchange, String flowId) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes());

        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다.");
            return;
        }

        try {
            String author = this.getAuthor(exchange);
            Map<String, String> wire = this.objectMapper.readValue(body, Map.class);

            this.patchManager.addWire(flowId, wire.get("from"), wire.get("to"), author);
            ApiResponse.send(exchange, 201, Map.of("message", "연결 추가 완료"));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // DELETE /flows/{id}/wires/{wireId} → removeWire
    private void handleRemoveWire(HttpExchange exchange, String flowId, String wireId) throws IOException {
        try {
            String author = this.getAuthor(exchange);

            this.patchManager.removeWire(flowId, wireId, author);
            ApiResponse.send(exchange, 200, Map.of("message", "연결 제거 완료: " + wireId));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // PATCH /flows/{id}/nodes/{nodeId}/config → updateConfig
    private void handleUpdateConfig(HttpExchange exchange, String flowId, String nodeId) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes());

        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다");
            return;
        }

        try {
            String author = this.getAuthor(exchange);
            Map<String, Object> config = this.objectMapper.readValue(body, Map.class);

            this.patchManager.updateConfig(flowId, nodeId, config, author);
            ApiResponse.send(exchange, 200, Map.of("message", "설정 변경 완료: " + nodeId));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // PATCH /flows/{id} → patch
    private void handlePatch(HttpExchange exchange, String flowId) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes());

        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다.");
            return;
        }

        try {
            String author = this.getAuthor(exchange);
            FlowDefinition newFlowDef = this.parser.parse(body);

            this.patchManager.patch(flowId, newFlowDef, author);
            ApiResponse.send(exchange, 200, Map.of("message", "패치 완료: " + flowId));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // GET /flows/{id}/history → getHistory
    private void handleGetHistory(HttpExchange exchange, String flowId) throws IOException {
        try {
            List<Map<String, Object>> history = this.patchManager.getHistory(flowId).stream()
                    .map(record -> Map.<String, Object>of(
                            "revision", record.getRevision(),
                            "changeType", record.getChangeType(),
                            "description", record.getDescription(),
                            "author", record.getAuthor(),
                            "timestamp", record.getTimestamp()
                    ))
                    .toList();

            ApiResponse.send(exchange, 200, history);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // POST /flows/{id}/rollback → rollback
    private void handleRollback(HttpExchange exchange, String flowId) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes());

        if (body.isBlank()) {
            ApiResponse.sendError(exchange, 400, "요청 본문이 비어있습니다.");
            return;
        }

        try {
            String author = this.getAuthor(exchange);
            Map<String, String> req = this.objectMapper.readValue(body, Map.class);
            String revision = req.get("revision");

            this.patchManager.rollback(flowId, revision, author);
            ApiResponse.send(exchange, 200, Map.of("message", "롤백 완료: revision = " + revision));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // GET /flows/{id} - 플로우 상태 상세
    private void handleStatus(HttpExchange exchange, String flowId) throws Exception {
        try {
            FlowDefinition def = this.flowManager.getDefinition(flowId);
            Flow flow = this.flowManager.getFlow(flowId);
            FlowManager.FlowStatus status = this.flowManager.getStatus(flowId);

            String transport = def.isMqttTransport() && Objects.nonNull(def.getTransport())
                    ? "mqtt (" + def.getTransport().getBroker() + ", QoS = " + def.getTransport().getQos() + ")"
                    : "local";

            List<FlowChangeRecord> history = this.patchManager.getHistory(flowId);
            String revision = "-";
            if (!history.isEmpty()) {
                FlowChangeRecord last = history.get(history.size() - 1);

                revision = last.getRevision() + " (last patched " + formatTimestamp(last.getTimestamp())
                        + " by " + last.getAuthor() + ")";
            }

            FlowAggregator.Snapshot snap = this.metricsCollector.getFlowSnapshot(flowId);
            long processed = snap != null ? snap.processed() : 0;
            long errors = snap != null ? snap.errors() : 0;
            double errorRate = processed > 0 ? (double) errors / processed * 100 : 0;

            long startTime = this.flowManager.getStartTime(flowId);
            long uptimeMs = startTime > 0
                    ? System.currentTimeMillis() - startTime
                    : 0;
            String uptime = formatUptime(uptimeMs);

            ApiResponse.send(exchange, 200, Map.ofEntries(
                    Map.entry("id", flowId),
                    Map.entry("name", Objects.nonNull(def.getName()) ? def.getName() : ""),
                    Map.entry("status", status.name()),
                    Map.entry("transport", transport),
                    Map.entry("nodeCount", flow.getNodes().size()),
                    Map.entry("wireCount", flow.getConnections().size()),
                    Map.entry("revision", revision),
                    Map.entry("processed", processed),
                    Map.entry("errors", errors),
                    Map.entry("errorRate", String.format("%.3f%%", errorRate)),
                    Map.entry("uptime", uptime)
            ));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // POST /flows/{id}/stop
    private void handleStop(HttpExchange exchange, String flowId) throws Exception {
        try {
            this.flowManager.stop(flowId);
            ApiResponse.send(exchange, 200, Map.of(
                    "message", "플로우 정지 완료: " + flowId
            ));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // POST /flows/{id}/restart
    private void handleRestart(HttpExchange exchange, String flowId) throws Exception {
        try {
            this.flowManager.restart(flowId);
            ApiResponse.send(exchange, 200, Map.of(
                    "message", "플로우 재시작 완료: " + flowId
            ));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 400, e.getMessage());
        }
    }

    // GET /flows/{id}/nodes - 노드 목록
    private void handleListNodes(HttpExchange exchange, String flowId) throws Exception {
        try {
            Flow flow = this.flowManager.getFlow(flowId);
            FlowDefinition def = this.flowManager.getDefinition(flowId);

            List<Map<String, Object>> nodes = flow.getNodes().stream()
                    .map(node -> {
                        var nodeDef = def.getNodes().stream()
                                .filter(n -> n.getId().equals(node.getId()))
                                .findFirst();

                        String nodeType = nodeDef.map(n -> n.getType()).orElse("unknown");
                        String nodeEngine = nodeDef.map(n -> n.getEngine()).filter(e -> e != null).orElse("");

                        return Map.<String, Object>of(
                                "id", node.getId(),
                                "type", nodeType,
                                "engine", nodeEngine,
                                "status", "RUNNING"
                        );
                    })
                    .toList();

            ApiResponse.send(exchange, 200, nodes);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /flows/{id}/wires - 연결 목록
    private void handleListWires(HttpExchange exchange, String flowId) throws IOException {
        try {
            Flow flow = this.flowManager.getFlow(flowId);
            FlowDefinition def = this.flowManager.getDefinition(flowId);

            List<Map<String, Object>> wires = flow.getConnections().stream()
                    .map(conn -> {
                        // ConnectionDefinition에서 from/to 가져오기
                        String from = def.getConnections().stream()
                                .filter(c -> Objects.equals(c.getSourceNodeId() + "." + c.getSourcePort()
                                        + "_to_" + c.getTargetNodeId() + "." + c.getTargetPort(), conn.getId()))
                                .findFirst()
                                .map(c -> c.getSourceNodeId() + ":" + c.getSourcePort())
                                .orElse("");

                        String to = def.getConnections().stream()
                                .filter(c -> Objects.equals(c.getSourceNodeId() + "." + c.getSourcePort()
                                        + "_to_" + c.getTargetNodeId() + "." + c.getTargetPort(), conn.getId()))
                                .findFirst()
                                .map(c -> c.getTargetNodeId() + ":" + c.getTargetPort())
                                .orElse("");

                        return Map.<String, Object>of(
                                "id", conn.getId(),
                                "from", from,
                                "to", to,
                                "transport", conn instanceof MqttBridgeConnection ? "mqtt" : "local",
                                "queueSize", conn.getBufferSize()
                        );
                    })
                    .toList();

            ApiResponse.send(exchange, 200, wires);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /flows/{id}/cross-engine-stats - cross-engine 처리량 및 지연 통계
    private void handleCrossEngineStats(HttpExchange exchange, String flowId) throws IOException {
        try {
            List<Map<String, Object>> result = this.metricsCollector.getCrossEngineSnapshots(flowId).stream()
                    .map(snap -> Map.<String, Object>of(
                            "wireId", snap.wireId(),
                            "published", snap.published(),
                            "received", snap.received(),
                            "rttAvgMs", snap.rttAvgMs(),
                            "rttP99Ms", snap.rttP99Ms(),
                            "throughputMsgPerSec", snap.throughputMsgPerSec()
                    ))
                    .toList();
            ApiResponse.send(exchange, 200, result);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // X-User-Id 헤더에서 author 추출
    private String getAuthor(HttpExchange exchange) {
        String author = exchange.getRequestHeaders().getFirst("X-User-Id");

        return Objects.nonNull(author) ? author : "system";
    }

    private String extractFlowId(String path) {
        return path.split("/")[2];
    }

    // /flows/{id} 에서 id 추출
    private String extractLastId(String path) {
        // lastIndexOf 로 마지막 / 이후 추출
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private String formatUptime(long uptimeMs) {
        long seconds = uptimeMs / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return String.format("%dh %dm %ds", hours, minutes, secs);
    }

    private String formatTimestamp(long timestamp) {
        return java.time.Instant.ofEpochMilli(timestamp)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
    }
}