package com.fbp.engine.api;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.Node;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.metrics.collector.NodeAggregator;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.NodeDefinition;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.*;

// /nodes 엔트포인트 핸들러
@Slf4j
@RequiredArgsConstructor
public class NodeHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final MetricsCollector metricsCollector;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("GET".equals(method) && path.matches("/nodes/[^/]+/stats")) {
                String nodeId = path.split("/")[2];
                this.handleNodeStats(exchange, nodeId);

            } else if ("GET".equals(method) && path.matches("/nodes/[^/]+")) {
                String nodeId = path.split("/")[2];
                this.handleNodeInfo(exchange, nodeId);

            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[NodeHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // GET /nodes/{id} - 노드 상세
    private void handleNodeInfo(HttpExchange exchange, String nodeId) throws IOException {
        try {
            // 모든 플로우에서 nodeId 검색
            for (String flowId : this.flowManager.list()) {
                Flow flow = this.flowManager.getFlow(flowId);
                FlowDefinition def = this.flowManager.getDefinition(flowId);

                Optional<AbstractNode> nodeOpt = flow.getNodes().stream()
                        .filter(n -> n.getId().equals(nodeId))
                        .findFirst();

                if (nodeOpt.isPresent()) {
                    AbstractNode foundNode = nodeOpt.get();

                    Optional<NodeDefinition> nodeDefOpt = def.getNodes().stream()
                            .filter(n -> n.getId().equals(nodeId))
                            .findFirst();

                    String nodeType = nodeDefOpt.map(NodeDefinition::getType).orElse("unknown");
                    Map<String, Object> config = nodeDefOpt.map(NodeDefinition::getConfig).orElse(Map.of());

                    // 포트 목록 구성
                    List<Map<String, String>> ports = new ArrayList<>();
                    foundNode.getInputPorts().forEach((name, port) ->
                            ports.add(Map.of("name", name, "type", "input")));
                    foundNode.getOutputPorts().forEach((name, port) ->
                            ports.add(Map.of("name", name, "type", "output")));

                    ApiResponse.send(exchange, 200, Map.of(
                            "id", nodeId,
                            "type", nodeType,
                            "status", "RUNNING",
                            "config", config,
                            "flowId", flowId,
                            "ports", ports
                    ));
                    return;
                }
            }
            ApiResponse.sendError(exchange, 404, "존재하지 않는 노드: " + nodeId);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /nodes/{id}/stats - 노드 통계
    private void handleNodeStats(HttpExchange exchange, String nodeId) throws IOException {

        try {
            // 모든 플로우에서 nodeId 검색
            for (String flowId : this.flowManager.list()) {
                Flow flow = this.flowManager.getFlow(flowId);

                boolean exists = flow.getNodes().stream()
                        .anyMatch(n -> n.getId().equals(nodeId));

                if (exists) {
                    // MetricsCollector에서 스냅샷 조회
                    NodeAggregator.Snapshot snapshot = this.metricsCollector.getNodeSnapshot(flowId, nodeId);

                    if (Objects.isNull(snapshot)) {
                        ApiResponse.send(exchange, 200, Map.of(
                                "nodeId", nodeId,
                                "inCount", 0,
                                "outCount", 0,
                                "inBytes", 0,
                                "outBytes", 0,
                                "errorCount", 0,
                                "avgTimeMs", 0,
                                "p99TimeMs", 0
                        ));
                        return;
                    }

                    ApiResponse.send(exchange, 200, Map.ofEntries(
                            Map.entry("nodeId", snapshot.nodeId()),
                            Map.entry("inCount", snapshot.inCount()),
                            Map.entry("outCount", snapshot.outCount()),
                            Map.entry("inBytes", snapshot.inBytes()),
                            Map.entry("outBytes", snapshot.outBytes()),
                            Map.entry("errorCount", snapshot.errorCount()),
                            Map.entry("avgTimeMs", snapshot.avgTimeMs()),
                            Map.entry("p99TimeMs", snapshot.p99TimeMs())
                    ));
                    return;
                }
            }
            ApiResponse.sendError(exchange, 404, "존재하지 않는 노드: " + nodeId);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }
}