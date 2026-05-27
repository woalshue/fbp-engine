package com.fbp.engine.api;

import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.ThreadMXBean;
import java.util.Map;
import java.util.Objects;

// /stats, /broker/status, /influx/status 엔드포인트 핸들러
@Slf4j
@RequiredArgsConstructor
public class StatsHandler implements HttpHandler {

    private final FlowManager flowManager;
    private final MetricsCollector metricsCollector;
    private final InfluxDbConfig influxDbConfig;
    private final long startTime = System.currentTimeMillis();

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("GET".equals(method) && "/stats".equals(path)) {
                this.handleStats(exchange);

            } else if ("GET".equals(method) && "/broker/status".equals(path)) {
                this.handleBrokerStatus(exchange);

            } else if ("GET".equals(method) && "/influx/status".equals(path)) {
                this.handleInfluxStatus(exchange);

            } else {
                ApiResponse.sendError(exchange, 405, "Method Not Allowed");
            }
        } catch (Exception e) {
            log.error("[StatsHandler] 처리 중 오류: {}", e.getMessage());
            ApiResponse.sendError(exchange, 500, e.getMessage());
        }
    }

    // GET /stats - 엔진 전체 통계
    private void handleStats(HttpExchange exchange) throws IOException {
        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();

        long heapUsed = memoryBean.getHeapMemoryUsage().getUsed() / (1024 * 1024);
        long heapMax = memoryBean.getHeapMemoryUsage().getMax() / (1024 * 1024);
        int activeThreads = threadBean.getThreadCount();

        // 플로우 통계
        long activeFlows = this.flowManager.list().stream()
                .filter(id -> this.flowManager.getStatus(id) == FlowManager.FlowStatus.RUNNING)
                .count();
        long stoppedFlows = this.flowManager.list().size() - activeFlows;

        long mqttFlows = this.flowManager.list().stream()
                .filter(id -> this.flowManager.getDefinition(id).isMqttTransport())
                .count();
        long localFlows = activeFlows - mqttFlows;

        // 노드/연결 수
        long totalNodes = this.flowManager.list().stream()
                .mapToLong(id -> this.flowManager.getFlow(id).getNodes().size())
                .sum();

        long totalWires = this.flowManager.list().stream()
                .mapToLong(id -> this.flowManager.getFlow(id).getConnections().size())
                .sum();

        long mqttWires = this.flowManager.list().stream()
                .filter(id -> this.flowManager.getDefinition(id).isMqttTransport())
                .mapToLong(id -> this.flowManager.getFlow(id).getConnections().size())
                .sum();
        long localWires = totalWires - mqttWires;

        // uptime
        long uptimeMs = System.currentTimeMillis() - this.startTime;
        String uptime = formatUptime(uptimeMs);

        ApiResponse.send(exchange, 200, Map.ofEntries(
                Map.entry("status", "RUNNING"),
                Map.entry("uptime", uptime),
                Map.entry("activeFlows", activeFlows),
                Map.entry("stoppedFlows", stoppedFlows),
                Map.entry("mqttFlows", mqttFlows),
                Map.entry("localFlows", localFlows),
                Map.entry("totalNodes", totalNodes),
                Map.entry("totalWires", totalWires),
                Map.entry("mqttWires", mqttWires),
                Map.entry("localWires", localWires),
                Map.entry("heapUsedMb", heapUsed),
                Map.entry("heapMaxMb", heapMax),
                Map.entry("activeThreads", (long) activeThreads),
                Map.entry("eventDropCount", this.metricsCollector.getEventDropCount()),
                Map.entry("influxStatus", "OK")
        ));
    }

    // GET /broker/status - 브로커 연결 상태
    private void handleBrokerStatus(HttpExchange exchange) throws IOException {
        // MQTT 플로우가 있는 경우 브로커 정보 조회
        String brokerUrl = this.flowManager.list().stream()
                .map(this.flowManager::getDefinition)
                .filter(def -> def.isMqttTransport() && Objects.nonNull(def.getTransport()))
                .map(def -> def.getTransport().getBroker())
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("-");

        long activeTopics = this.flowManager.list().stream()
                .filter(id -> this.flowManager.getDefinition(id).isMqttTransport())
                .mapToLong(id -> this.flowManager.getFlow(id).getConnections().size())
                .sum();

        ApiResponse.send(exchange, 200, Map.of(
                "url", brokerUrl,
                "status", "-".equals(brokerUrl) ? "NOT_CONFIGURED" : "CONNECTED",
                "clientId", "fbp-engine-01",
                "activeTopics", activeTopics,
                "inRate", 0,
                "outRate", 0
        ));
    }

    // GET /influx/status - InfluxDB 연결 상태
    private void handleInfluxStatus(HttpExchange exchange) throws IOException {
        ApiResponse.send(exchange, 200, Map.of(
                "url", this.influxDbConfig.getUrl(),
                "bucket", this.influxDbConfig.getBucket(),
                "batchQueueSize", 0,
                "batchQueueMax", this.influxDbConfig.getBufferMaxSize(),
                "lastFlushMs", 0,
                "lastFlushPoints", 0,
                "totalWritten", 0,
                "lastError", "-"
        ));
    }

    private String formatUptime(long uptimeMs) {
        long seconds = uptimeMs / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        return String.format("%dh %dm %ds", hours, minutes, secs);
    }
}