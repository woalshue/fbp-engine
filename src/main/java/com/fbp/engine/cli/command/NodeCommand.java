package com.fbp.engine.cli.command;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

// node 명령어 처리
@Slf4j
public class NodeCommand {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public NodeCommand(CliContext context) {
        this.context = context;
    }

    public void execute(String[] args, boolean jsonOutput) {
        if (args.length < 2) {
            this.printHelp();
            return;
        }

        try {
            switch (args[1]) {
                case "list" -> this.list(args, jsonOutput);
                case "info" -> this.info(args, jsonOutput);
                case "stats" -> this.stats(args, jsonOutput);
                default -> System.out.println("알 수 없는 명령어: " + args[1]);
            }
        } catch (Exception e) {
            System.out.println("오류: " + e.getMessage());
        }
    }

    // node list <flow-id>
    private void list(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: node list <flow-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/flows/" + args[2] + "/nodes");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode root = this.objectMapper.readTree(response);
        List<String> headers = List.of("ID", "TYPE", "STATUS");
        List<List<String>> rows = new ArrayList<>();

        for (JsonNode node : root) {
            rows.add(List.of(
                    node.path("id").asText(""),
                    node.path("type").asText(""),
                    node.path("status").asText("RUNNING")
            ));
        }

        TablePrinter.print(headers, rows);
    }

    // node info <node-id>
    private void info(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: node info <node-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/nodes/" + args[2]);
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode node = this.objectMapper.readTree(response);
        System.out.println("Node: " + args[2]);
        System.out.println("  Type:   " + node.path("type").asText());
        System.out.println("  Status: " + node.path("status").asText());
        System.out.println("  Config: " + node.path("config").toString());
        System.out.println("  Ports:");

        JsonNode ports = node.path("ports");
        if (ports.isArray()) {
            for (JsonNode port : ports) {
                System.out.println("    - " + port.path("name").asText()
                        + " (" + port.path("type").asText() + ")");
            }
        }
    }

    // node stats <node-id>
    private void stats(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: node stats <node-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/nodes/" + args[2] + "/stats");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode snap = this.objectMapper.readTree(response);
        System.out.println("Node: " + args[2]);
        System.out.println("  In:       " + snap.path("inCount").asText("0") + " msg / "
                + formatBytes(snap.path("inBytes").asLong()));
        System.out.println("  Out:      " + snap.path("outCount").asText("0") + " msg / "
                + formatBytes(snap.path("outBytes").asLong()));
        System.out.println("  Errors:   " + snap.path("errorCount").asText("0"));
        System.out.println("  Avg Time: " + snap.path("avgTimeMs").asText("0") + " ms");
        System.out.println("  P99 Time: " + snap.path("p99TimeMs").asText("0") + " ms");
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }

        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }

        return String.format("%.1f MB", bytes / (1024.0 * 1024));
    }

    private void printHelp() {
        System.out.println("사용법: node <command> [options]");
        System.out.println("  list <flow-id>   - 플로우 내 노드 목록");
        System.out.println("  info <node-id>   - 노드 상세 정보");
        System.out.println("  stats <node-id>  - 노드 통계");
    }
}