package com.fbp.engine.cli.command;

import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

// wire 명령어 처리
@Slf4j
public class WireCommand {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public WireCommand(CliContext context) {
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

    // wire list <flow-id>
    private void list(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: wire list <flow-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/flows/" + args[2] + "/wires");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode root = this.objectMapper.readTree(response);
        List<String> headers = List.of("ID", "FROM → TO", "TRANSPORT", "TOPIC", "QUEUE");
        List<List<String>> rows = new ArrayList<>();

        for (JsonNode wire : root) {
            String from = wire.path("from").asText("");
            String to = wire.path("to").asText("");
            String fromTo = from + "  →  " + to;

            rows.add(List.of(
                    wire.path("id").asText(""),
                    fromTo,
                    wire.path("transport").asText("local"),
                    wire.path("topic").asText("-"),
                    wire.path("queueSize").asText("0")
            ));
        }

        TablePrinter.print(headers, rows);
    }

    // wire info <wire-id>
    private void info(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: wire info <wire-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/wires/" + args[2]);
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode wire = this.objectMapper.readTree(response);
        System.out.println("Wire: " + args[2]);
        System.out.println("  From:       " + wire.path("from").asText());
        System.out.println("  To:         " + wire.path("to").asText());
        System.out.println("  Transport:  " + wire.path("transport").asText("local"));
        System.out.println("  Broker:     " + wire.path("broker").asText("-"));
        System.out.println("  Topic:      " + wire.path("topic").asText("-"));
        System.out.println("  QoS:        " + wire.path("qos").asText("-"));
        System.out.println("  Queue Size: " + wire.path("queueSize").asText("0")
                + " / " + wire.path("queueCapacity").asText("100"));
        System.out.println("  Delivered:  " + wire.path("delivered").asText("0")
                + " (" + formatBytes(wire.path("deliveredBytes").asLong()) + ")");
        System.out.println("  Dropped:    " + wire.path("dropped").asText("0"));
    }

    // wire stats <wire-id>
    private void stats(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: wire stats <wire-id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/wires/" + args[2] + "/stats");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode snap = this.objectMapper.readTree(response);
        System.out.println("Wire: " + args[2]);
        System.out.println("  Delivered:  " + snap.path("delivered").asText("0")
                + " (" + formatBytes(snap.path("deliveredBytes").asLong()) + ")");
        System.out.println("  Queue Size: " + snap.path("queueSize").asText("0"));
        System.out.println("  Dropped:    " + snap.path("dropped").asText("0"));
        System.out.println("  MQTT RTT:   " + snap.path("mqttRttMs").asText("-") + " ms");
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
        System.out.println("사용법: wire <command> [options]");
        System.out.println("  list <flow-id>   - 연결 목록");
        System.out.println("  info <wire-id>   - 연결 상세 정보");
        System.out.println("  stats <wire-id>  - 연결 통계");
    }
}