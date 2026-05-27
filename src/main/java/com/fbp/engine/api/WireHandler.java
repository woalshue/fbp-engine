package com.fbp.engine.api;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.MqttBridgeConnection;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.metrics.collector.WireAggregator;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

// /wires 엔드포인트 핸들러
@Slf4j
@RequiredArgsConstructor
public class WireHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final MetricsCollector metricsCollector;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("GET".equals(method) && path.matches("/wires/[^/]+/stats")) {
                String wireId = path.split("/")[2];
                this.handleWireStats(exchange, wireId);

            } else if ("GET".equals(method) && path.matches("/wires/[^/]+")) {
                String wireId = path.split("/")[2];
                this.handleWireInfo(exchange, wireId);

            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[WireHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // GET /wires/{id} - 연결 상세
    private void handleWireInfo(HttpExchange exchange, String wireId) throws IOException {
        try {
            for (String flowId : this.flowManager.list()) {
                Flow flow = this.flowManager.getFlow(flowId);
                FlowDefinition def = this.flowManager.getDefinition(flowId);

                Optional<Connection> connOpt = flow.getConnections().stream()
                        .filter(c -> c.getId().equals(wireId))
                        .findFirst();

                if (connOpt.isPresent()) {
                    Connection conn = connOpt.get();

                    // ConnectionDefinition에서 from/to 찾기
                    Optional<ConnectionDefinition> connDefOpt = def.getConnections().stream()
                            .filter(c -> (c.getSourceNodeId() + "." + c.getSourcePort()
                                    + "_to_" + c.getTargetNodeId() + "." + c.getTargetPort())
                                    .equals(wireId))
                            .findFirst();

                    String from = connDefOpt.map(c -> c.getSourceNodeId() + ":" + c.getSourcePort()).orElse("");
                    String to = connDefOpt.map(c -> c.getTargetNodeId() + ":" + c.getTargetPort()).orElse("");
                    boolean isMqtt = conn instanceof MqttBridgeConnection;
                    String transport = isMqtt ? "mqtt" : "local";
                    String topic = isMqtt ? wireId : "-";
                    String broker = def.isMqttTransport() && def.getTransport() != null
                            ? def.getTransport().getBroker() : "-";

                    WireAggregator.Snapshot snapshot = this.metricsCollector.getWireSnapshot(flowId, wireId);
                    long delivered = Objects.nonNull(snapshot)
                            ? snapshot.delivered()
                            : 0;
                    long deliveredBytes = Objects.nonNull(snapshot)
                            ? snapshot.deliveredBytes()
                            : 0;

                    ApiResponse.send(exchange, 200, Map.ofEntries(
                            Map.entry("id", wireId),
                            Map.entry("from", from),
                            Map.entry("to", to),
                            Map.entry("transport", transport),
                            Map.entry("broker", Objects.nonNull(broker) ? broker : "-"),
                            Map.entry("topic", topic),
                            Map.entry("qos", isMqtt ? 1 : 0),
                            Map.entry("queueSize", conn.getBufferSize()),
                            Map.entry("queueCapacity", 100),
                            Map.entry("delivered", delivered),
                            Map.entry("deliveredBytes", deliveredBytes)
                    ));

                    return;
                }
            }
            ApiResponse.sendError(exchange, 404, "존재하지 않는 연결: " + wireId);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /wires/{id}/stats - 연결 통계
    private void handleWireStats(HttpExchange exchange, String wireId) throws IOException {
        try {
            for (String flowId : this.flowManager.list()) {
                Flow flow = this.flowManager.getFlow(flowId);

                boolean exists = flow.getConnections().stream()
                        .anyMatch(c -> c.getId().equals(wireId));

                if (exists) {
                    WireAggregator.Snapshot snapshot =
                            this.metricsCollector.getWireSnapshot(flowId, wireId);

                    if (Objects.isNull(snapshot)) {
                        ApiResponse.send(exchange, 200, Map.of(
                                "wireId", wireId,
                                "delivered", 0,
                                "queueSize", 0,
                                "dropped", 0,
                                "mqttRttMs", 0
                        ));
                        return;
                    }

                    ApiResponse.send(exchange, 200, Map.of(
                            "wireId", snapshot.wireId(),
                            "delivered", snapshot.delivered(),
                            "queueSize", snapshot.queueSize(),
                            "dropped", snapshot.dropped(),
                            "mqttRttMs", snapshot.mqttRttMs()
                    ));
                    return;
                }
            }
            ApiResponse.sendError(exchange, 404, "존재하지 않는 연결: " + wireId);
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }
}