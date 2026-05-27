package com.fbp.engine.api;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.DefaultInputPort;
import com.fbp.engine.core.Flow;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.metrics.collector.NodeAggregator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// /flows/{id}/metrics, /nodes/{id}/stats 핸들러
@Slf4j
@RequiredArgsConstructor
public class MetricsHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final MetricsCollector collector;

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!"GET".equals(exchange.getRequestMethod())) {
            ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            return;
        }

        String path = exchange.getRequestURI().getPath();

        try {
            if (path.matches("/flows/[^/]+/metrics")) {
                String flowId = path.split("/")[2];
                this.handleFlowMetrics(exchange, flowId);

            } else if (path.matches("/nodes/[^/]+/stats")) {
                String nodeId = path.split("/")[2];
                this.handleNodeStats(exchange, nodeId);

            } else {
                ApiResponse.sendError(exchange, 404, "Not Found");
            }
        } catch (Exception e) {
            log.error("[MetricsHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // GET /flows/{id}/metrics
    private void handleFlowMetrics(HttpExchange exchange, String flowId) throws IOException {
        try {
            Flow flow = this.flowManager.getFlow(flowId);

            List<Map<String, Object>> nodeMetrics = flow.getNodes().stream()
                    .map(node -> {
                        NodeAggregator.Snapshot snapshot =
                                this.collector.getNodeSnapshot(flowId, node.getId());

                        if (Objects.isNull(snapshot)) {
                            return Map.<String, Object>of(
                                    "id", node.getId(),
                                    "processed", 0,
                                    "errors", 0,
                                    "avgTime", 0.0
                            );
                        }

                        return Map.<String, Object>of(
                                "id", snapshot.nodeId(),
                                "processed", snapshot.inCount(),
                                "errors", snapshot.errorCount(),
                                "avgTime", (double) snapshot.avgTimeMs()
                        );
                    })
                    .toList();

            ApiResponse.send(exchange, 200, Map.of("nodes", nodeMetrics));
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /nodes/{id}/stats
    private void handleNodeStats(HttpExchange exchange, String nodeId) throws IOException {
        try {
            // 모든 플로우에서 nodeId 검색
            for (String flowId : this.flowManager.list()) {
                Flow flow = this.flowManager.getFlow(flowId);

                boolean exists = flow.getNodes().stream()
                        .anyMatch(n -> n.getId().equals(nodeId));

                if (exists) {
                    NodeAggregator.Snapshot snapshot =
                            this.collector.getNodeSnapshot(flowId, nodeId);

                    int queueSize = flow.getConnections().stream()
                            .filter(conn -> {
                                if (conn.getTarget() instanceof DefaultInputPort dip) {
                                    return nodeId.equals(dip.getOwner().getId());
                                }
                                return false;
                            })
                            .mapToInt(Connection::getBufferSize)
                            .sum();

                    if (Objects.isNull(snapshot)) {
                        ApiResponse.send(exchange, 200, Map.of(
                                "processed", 0,
                                "errors", 0,
                                "avgTime", 0.0,
                                "queueSize", queueSize
                        ));
                        return;
                    }

                    ApiResponse.send(exchange, 200, Map.of(
                            "processed", snapshot.inCount(),
                            "errors", snapshot.errorCount(),
                            "avgTime", (double) snapshot.avgTimeMs(),
                            "queueSize", queueSize
                    ));
                    return;
                }
            }
            ApiResponse.sendError(exchange, 404, "노드를 찾을 수 없습니다: " + nodeId);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }
}