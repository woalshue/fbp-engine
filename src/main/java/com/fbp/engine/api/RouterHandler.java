package com.fbp.engine.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;

@Slf4j
public class RouterHandler implements HttpHandler {

    private final FlowHandler flowHandler;
    private final MetricsHandler metricsHandler;
    private final HealthHandler healthHandler;

    public RouterHandler(FlowHandler flowHandler, MetricsHandler metricsHandler, HealthHandler healthHandler) {
        this.flowHandler = flowHandler;
        this.metricsHandler = metricsHandler;
        this.healthHandler = healthHandler;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {

        String path = exchange.getRequestURI().getPath();

        log.debug("[RouterHandler] {} {}", exchange.getRequestMethod(), path);

        if ("/health".equals(path)) {
            this.healthHandler.handle(exchange);

        } else if (path.matches("/flows/[^/]+/metrics")) {
            this.metricsHandler.handle(exchange);

        } else if (path.matches("/nodes/[^/]+/stats")) {
            this.metricsHandler.handle(exchange);

        } else if (path.startsWith("/flows")) {
            this.flowHandler.handle(exchange);

        } else {
            ApiResponse.sendError(exchange, 404, "Not Found");
        }
    }
}