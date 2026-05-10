package com.fbp.engine.api;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.DefaultInputPort;
import com.fbp.engine.core.Flow;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.metrics.MetricsCollector;
import com.fbp.engine.metrics.NodeMetrics;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// /flows/{id}/metrics, /nodes/{id}/stats 핸들러
@Slf4j
public class MetricsHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final MetricsCollector collector;

    public MetricsHandler(FlowManager flowManager, MetricsCollector collector) {
        this.flowManager = flowManager;
        this.collector = collector;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        if (!"GET".equals(exchange.getRequestMethod())) {
            ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            return;
        }

        String path = exchange.getRequestURI().getPath();

        try {
            if (path.matches("/flows/[^/]+/metrics")) { // GET /flows/{id}/metrics
                String flowId = path.split("/")[2];
                this.handleFlowMetrics(exchange, flowId);

            } else if (path.matches("/nodes/[^/]+/stats")) { // GET /flows/{id}/stats
                String nodeId = path.split("/")[2];
                this.handleNodeStats(exchange, nodeId);

            } else {
                ApiResponse.sendError(exchange, 404, "Not Found");
            }
        } catch (Exception e) {
            log.error("[MetricsHandler] 처리 중 오류: " + e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // GET /flows/{id}/metrics (플로우 메트릭 조회)
    private void handleFlowMetrics(HttpExchange exchange, String flowId) throws IOException {

        try {
            // flowId로 Flow 객체 가져옴. 존재하지 않으면 예외 발생해서 캐치 블락으로 넘어감
            Flow flow = this.flowManager.getFlow(flowId);

            // 플로우에 속한 노드들의 메트릭 수집
            // flow.getNodes().stream() : 플로우에 등록된 모든 노드 목록을 스트림으로 변환
            List<Map<String, Object>> nodeMetrics = flow.getNodes().stream()
                    // 각 노드를 맵으로 변환
                    .map(node -> {
                        // 노드 아이디로 MetricsCollector에서 해당 노드의 메트릭 스냅샷을 조회
                        NodeMetrics.Snapshot snapshot = this.collector.getNodeMetrics(node.getId());

                        // 메트릭이 아직 없는 노드(한 번도 처리 안 한 노드)는 모든 값을 0으로 반환
                        if (Objects.isNull(snapshot)) {
                            return Map.<String, Object>of(
                                    "id", node.getId(),
                                    "processed", 0,
                                    "errors", 0,
                                    "avgTime", 0.0
                            );
                        }

                        // 메트릭이 있으면 실제 값을 담아서 반환
                        return Map.<String, Object>of(
                                "id", snapshot.nodeId(),
                                "processed", snapshot.processed(),
                                "errors", snapshot.errors(),
                                "avgTime", snapshot.avgTimeMs()
                        );
                    })
                    .toList();

            // 노드 메트릭 목록을 nodes 키로 감싸서 응답
            ApiResponse.send(exchange, 200, Map.of("nodes", nodeMetrics));

            // 실제 응답 예시:
            // {
            //   "nodes": [
            //     {"id": "sub-node", "processed": 10, "errors": 0, "avgTime": 1.5},
            //     {"id": "rule-node", "processed": 10, "errors": 0, "avgTime": 0.3}
            //   ]
            // }
        } catch (Exception e) {
            ApiResponse.sendError(exchange, 404, e.getMessage());
        }
    }

    // GET /nodes/{id}/stats (노드 상세 통계)
    private void handleNodeStats(HttpExchange exchange, String nodeId) throws IOException {

        // nodeId로 메트릭 조회. 한 번도 처리된 적 없는 노드면 널 반환되므로 404 응답하고 종료
        NodeMetrics.Snapshot snapshot = this.collector.getNodeMetrics(nodeId);

        if (Objects.isNull(snapshot)) {
            ApiResponse.sendError(exchange, 404, "노드를 찾을 수 없습니다: " + nodeId);
            return;
        }

        // queueSize: 해당 노드로 향하는 Connection 큐 크기 합산
        // 배포된 모든 플로우 아이디 목록을 스트림으로 변환
        int queueSize = this.flowManager.list().stream()
                // 각 플로우의 Connection 목록을 꺼내서 하나의 스트림으로 펼침
                // flatMap은 List<List<Connection>>을 List<Connection>으로 평탄화 함
                // 예시:
                // flow1의 connections: [conn1, conn2]
                // flow2의 connections: [conn3]
                // flatMap 후: [conn1, conn2, conn3]
                .flatMap(flowId -> this.flowManager.getFlow(flowId).getConnections().stream())
                .filter(conn -> {
                    // conn.getTarget()이 반환하는 InputPort가 DefaultInputPort 인스턴스인지 확인
                    if (conn.getTarget() instanceof DefaultInputPort dip) {
                        // dip.getOwner()로 이 포트가 속한 노드를 가져오고 노드 아이디를 꺼내서 찾고 있는 nodeId와 비교
                        // 일치하면 true
                        // 이 Connection이 찾는 노드로 향하는 것 불일치하면 false (다른 노드로 향하는 커넥션)
                        return nodeId.equals(dip.getOwner().getId());
                    }

                    return false;
                })

                // 각 Connection의 현재 블로킹 큐 사이즈를 int로 변환 후 합산
                .mapToInt(Connection::getBufferSize)
                .sum();

        ApiResponse.send(exchange, 200, Map.of(
                "processed", snapshot.processed(), // 처리 건수
                "errors", snapshot.errors(), // 에러 수
                "avgTime", snapshot.avgTimeMs(), // 평균 처리 시간
                "queueSize", queueSize // 큐 크기
        ));

        // 실제 응답 예시:
        // {
        //   "processed": 100,
        //   "errors": 2,
        //   "avgTime": 1.5,
        //   "queueSize": 3
        // }
    }
}