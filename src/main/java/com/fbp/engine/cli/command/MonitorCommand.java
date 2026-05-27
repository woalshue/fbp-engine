package com.fbp.engine.cli.command;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.cli.CliContext;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

// monitor 명령어 처리 - 실시간 메시지 흐름 (tail -f 방식)
@Slf4j
public class MonitorCommand {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(
            runnable -> {
                Thread thread = new Thread(runnable, "Monitor-Thread");
                thread.setDaemon(true);
                return thread;
            }
    );

    private final AtomicBoolean monitoring = new AtomicBoolean(false);
    private ScheduledFuture<?> monitorTask;

    public MonitorCommand(CliContext context) {
        this.context = context;
    }

    public void execute(String[] args) {
        if (args.length < 3) {
            this.printHelp();
            return;
        }

        switch (args[1]) {
            case "flow" -> this.monitorFlow(args);
            case "node" -> this.monitorNode(args);
            case "data" -> this.monitorData(args);
            default -> System.out.println("알 수 없는 명령어: " + args[1]);
        }
    }

    // monitor flow <id> - 플로우 실시간 메시지 흐름
    private void monitorFlow(String[] args) {
        String flowId = args[2];
        System.out.println("플로우 모니터링 시작: " + flowId + " (Ctrl+C 또는 q로 중단)");
        System.out.println("─".repeat(60));

        this.monitoring.set(true);
        this.monitorTask = this.scheduler.scheduleAtFixedRate(() -> {
            try {
                String response = this.context.getRestApiClient().get("/flows/" + flowId);
                JsonNode flow = this.objectMapper.readTree(response);

                String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                String status = flow.path("status").asText();
                String processed = flow.path("processed").asText("0");
                String throughput = flow.path("throughput").asText("0");
                String errors = flow.path("errors").asText("0");

                System.out.printf("[%s] status=%-8s processed=%-10s throughput=%-10s errors=%s%n",
                        time, status, processed, throughput + " msg/s", errors);

            } catch (Exception e) {
                System.out.println("모니터링 오류: " + e.getMessage());
            }
        }, 0, 1, TimeUnit.SECONDS);

        this.waitForStop();
    }

    // monitor node <id> - 노드 입출력 실시간 추적
    private void monitorNode(String[] args) {
        String nodeId = args[2];
        System.out.println("노드 모니터링 시작: " + nodeId + " (Ctrl+C 또는 q로 중단)");
        System.out.println("─".repeat(60));

        this.monitoring.set(true);
        this.monitorTask = this.scheduler.scheduleAtFixedRate(() -> {
            try {
                String response = this.context.getRestApiClient().get("/nodes/" + nodeId + "/stats");
                JsonNode snap = this.objectMapper.readTree(response);

                String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                String inCount = snap.path("inCount").asText("0");
                String outCount = snap.path("outCount").asText("0");
                String avgTime = snap.path("avgTimeMs").asText("0");
                String errors = snap.path("errorCount").asText("0");

                System.out.printf("[%s] in=%-10s out=%-10s avg=%-8s errors=%s%n",
                        time, inCount, outCount, avgTime + "ms", errors);

            } catch (Exception e) {
                System.out.println("모니터링 오류: " + e.getMessage());
            }
        }, 0, 1, TimeUnit.SECONDS);

        this.waitForStop();
    }

    // monitor data <id> --filter <expr> - 조건 필터링 모니터링
    private void monitorData(String[] args) {
        String flowId = args[2];
        String filter = "";

        // --filter 파싱
        for (int i = 3; i < args.length - 1; i++) {
            if ("--filter".equals(args[i])) {
                filter = args[i + 1];
                break;
            }
        }

        System.out.println("데이터 모니터링 시작: " + flowId
                + (filter.isBlank() ? "" : " (filter=" + filter + ")")
                + " (Ctrl+C 또는 q로 중단)");
        System.out.println("─".repeat(60));

        final String filterExpr = filter;
        this.monitoring.set(true);
        this.monitorTask = this.scheduler.scheduleAtFixedRate(() -> {
            try {
                String path = "/flows/" + flowId + "/messages"
                        + (filterExpr.isBlank() ? "" : "?filter=" + filterExpr);
                String response = this.context.getRestApiClient().get(path);
                JsonNode root = this.objectMapper.readTree(response);

                String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                if (root.isArray()) {
                    for (JsonNode msg : root) {
                        System.out.printf("[%s] %s%n", time, msg.toString());
                    }
                }

            } catch (Exception e) {
                System.out.println("모니터링 오류: " + e.getMessage());
            }
        }, 0, 1, TimeUnit.SECONDS);

        this.waitForStop();
    }

    // Ctrl+C 또는 q 입력 대기
    private void waitForStop() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));

        try {
            while (this.monitoring.get()) {
                int ch = System.in.read();
                if (ch == 'q' || ch == 'Q' || ch == 3) { // 3 = Ctrl+C
                    this.stop();
                }
            }
        } catch (Exception e) {
            this.stop();
        }
    }

    public void stop() {
        if (this.monitoring.compareAndSet(true, false)) {
            if (this.monitorTask != null) {
                this.monitorTask.cancel(true);
            }
            System.out.println("\n모니터링 종료");
        }
    }

    private void printHelp() {
        System.out.println("사용법: monitor <command> [options]");
        System.out.println("  flow <id>                        - 플로우 실시간 메시지 흐름");
        System.out.println("  node <id>                        - 노드 입출력 실시간 추적");
        System.out.println("  data <id> --filter <expr>        - 조건 필터링 모니터링");
    }
}