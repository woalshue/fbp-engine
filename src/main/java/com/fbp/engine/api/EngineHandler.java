package com.fbp.engine.api;

import com.fbp.engine.engine.EngineDiscoveryService;
import com.fbp.engine.engine.EngineInfo;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.List;
import java.util.Map;

// GET /engines - 알려진 엔진 목록
@Slf4j
@RequiredArgsConstructor
public class EngineHandler implements HttpHandler {

    private final EngineDiscoveryService discoveryService;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("GET".equals(method) && "/engines".equals(path)) {
                this.handleList(exchange);
            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[EngineHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    private void handleList(HttpExchange exchange) throws IOException {
        if (this.discoveryService == null) {
            ApiResponse.send(exchange, 200, List.of());
            return;
        }
        List<EngineInfo> engines = this.discoveryService.listEngines();
        List<Map<String, Object>> result = engines.stream()
                .map(e -> Map.<String, Object>of(
                        "engine_id", e.getEngineId(),
                        "host", e.getHost(),
                        "port", e.getPort(),
                        "started_at", e.getStartedAt(),
                        "status", e.getStatus()
                ))
                .toList();
        ApiResponse.send(exchange, 200, result);
    }
}