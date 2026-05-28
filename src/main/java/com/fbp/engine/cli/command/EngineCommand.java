package com.fbp.engine.cli.command;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class EngineCommand {

    private final CliContext context;
    private final ObjectMapper mapper = new ObjectMapper();

    public EngineCommand(CliContext context) {
        this.context = context;
    }

    public void execute(String[] args, boolean jsonOutput) {
        if (args.length < 2) {
            this.printHelp();
            return;
        }

        try {
            switch (args[1]) {
                case "list" -> this.list(jsonOutput);
                default -> System.out.println("알 수 없는 명령어: " + args[1]);
            }
        } catch (Exception e) {
            System.out.println("오류: " + e.getMessage());
        }
    }

    private void list(boolean jsonOutput) throws Exception {
        String response = this.context.getRestApiClient().get("/engines");

        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode root = this.mapper.readTree(response);
        List<String> headers = List.of("ENGINE-ID", "HOST", "PORT", "UPTIME", "STATUS");
        List<List<String>> rows = new ArrayList<>();

        for (JsonNode engine : root) {
            long startedAt = engine.path("started_at").asLong(0);
            String uptime = startedAt > 0 ? formatUptime(System.currentTimeMillis() - startedAt) : "-";
            String status = engine.path("status").asText("UNKNOWN");

            rows.add(List.of(
                    engine.path("engine_id").asText(""),
                    engine.path("host").asText(""),
                    engine.path("port").asText(""),
                    uptime,
                    status
            ));
        }

        TablePrinter.print(headers, rows);
    }

    private String formatUptime(long uptimeMs) {
        long seconds = uptimeMs / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        return String.format("%dh %dm", hours, minutes);
    }

    private void printHelp() {
        System.out.println("사용법: engine <command>");
        System.out.println("  list  - 알려진 엔진 목록");
    }
}