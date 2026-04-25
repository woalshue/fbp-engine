package com.fbp.engine.api;

import com.fbp.engine.engine.FlowManager;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.Map;

// /health 엔드포인트 핸들러
@Slf4j
public class HealthHandler implements HttpHandler {
    // HttpHandler는 JDK 내장 인터페이스. handle() 메서드를 구현하면 HTTP 요청이 들어올 때 자동으로 호출됨

    private final FlowManager flowManager;
    private final long startTime = System.currentTimeMillis(); // 서버 시작 시각을 저장 (uptime 계산에 사용)

    public HealthHandler(FlowManager flowManager) {
        this.flowManager = flowManager;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        // /health 는 GET만 허용함. 다른 메서드로 요청이 오면 405를 반환하고 종료함
        if(!"GET".equals(exchange.getRequestMethod())) {
            ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            return;
        }

        // 현재 시각에서 시작 시각을 빼서 경과시간(ms)을 계산
        long uptime = System.currentTimeMillis() - this.startTime;

        // 응답 제이슨에 담을 데이터를 맵으로 구성
        Map<String, Object> response = Map.of(
                "status", "UP", // 엔진 상태
                "uptime", uptime, // 가동 시간(ms)
                "flowCount", this.flowManager.list().size() // 현재 배포된 플로우 수
        );

        // 맵을 제이슨으로 변환해서 200 OK와 함께 응답함
        // 실제 응답 예시:
        // {
        //   "status": "UP",
        //   "uptime": 12345,
        //   "flowCount": 2
        // }
        ApiResponse.send(exchange, 200, response);
        log.debug("[HealthHandler] GET /health 응답");
    }
}