package com.fbp.engine.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.JsonFlowParser;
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
    private final JsonFlowParser parser = new JsonFlowParser();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public FlowHandler(FlowManager flowManager) {
        this.flowManager = flowManager;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {

            if ("GET".equals(method) && "/flows".equals(path)) { // GET /flows
                this.handleList(exchange);

            } else if ("POST".equals(method) && "/flows".equals(path)) { // POST /flows
                this.handleDeploy(exchange);

            } else if ("DELETE".equals(method) && path.startsWith("/flows/")) { // DELETE /flows/{id}
                String flowId = this.extractId(path);
                this.handleDelete(exchange, flowId);

            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[FlowHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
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
                            "name", Objects.nonNull(definition.getName()) ? definition.getName() : "", // name이 널이면 빈 문자열로 대체
                            "status", this.flowManager.getStatus(id).name()
                    );
                })
                .toList(); // 스트림을 다시 List로 수집

        // 결과 예시
        // [
        //   {"id": "flow1", "name": "온도 모니터링", "status": "RUNNING"},
        //   {"id": "flow2", "name": "", "status": "STOPPED"}
        // ]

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

    // /flows/{id} 에서 id 추출
    private String extractId(String path) {
        // lastIndexOf 로 마지막 / 이후 추출
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
