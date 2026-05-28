package com.fbp.engine.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;

@Slf4j
@RequiredArgsConstructor
public class RouterHandler implements HttpHandler {

    private final FlowHandler  flowHandler;
    private final MetricsHandler metricsHandler;
    private final HealthHandler healthHandler;
    private final NodeHandler  nodeHandler;
    private final WireHandler  wireHandler;
    private final StatsHandler statsHandler;
    private final EngineHandler engineHandler;

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();

        log.debug("[RouterHandler] {} {}", exchange.getRequestMethod(), path);

        if ("/health".equals(path)) {
            this.healthHandler.handle(exchange);

        } else if (path.matches("/flows/[^/]+/metrics")) {
            this.metricsHandler.handle(exchange);

        } else if (path.startsWith("/nodes")) {
            this.nodeHandler.handle(exchange);

        } else if (path.startsWith("/wires")) {
            this.wireHandler.handle(exchange);

        } else if ("/stats".equals(path) || path.startsWith("/broker") || path.startsWith("/influx")) {
            this.statsHandler.handle(exchange);

        } else if (path.startsWith("/engines")) {
            this.engineHandler.handle(exchange);

        } else if (path.startsWith("/flows")) {
            this.flowHandler.handle(exchange);

        } else {
            ApiResponse.sendError(exchange, 404, "Not Found");
        }
    }
}