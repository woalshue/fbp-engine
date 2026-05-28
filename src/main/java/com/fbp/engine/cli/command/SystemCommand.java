package com.fbp.engine.cli.command;

import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

// stats, broker status, influx status 명령어 처리
@Slf4j
public class SystemCommand {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SystemCommand(CliContext context) {
        this.context = context;
    }

    public void execute(String[] args, boolean jsonOutput) {
        try {
            switch (args[0]) {
                case "stats" -> this.stats(jsonOutput);
                case "broker" -> this.brokerStatus(jsonOutput);
                case "influx" -> this.influxStatus(jsonOutput);
                default -> System.out.println("알 수 없는 명령어: " + args[0]);
            }
        } catch (Exception e) {
            System.out.println("오류: " + e.getMessage());
        }
    }

    // stats - 엔진 전체 통계
    private void stats(boolean jsonOutput) throws Exception {
        String response = this.context.getRestApiClient().get("/stats");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode stats = this.objectMapper.readTree(response);

        List<String[]> entries = new ArrayList<>();
        entries.add(new String[]{"Status:", stats.path("status").asText("RUNNING")});
        entries.add(new String[]{"Uptime:", stats.path("uptime").asText("-")});
        entries.add(new String[]{"Active Flows:", stats.path("activeFlows").asText("0")
                + " (local: " + stats.path("localFlows").asText("0")
                + ", mqtt: " + stats.path("mqttFlows").asText("0") + ")"});
        entries.add(new String[]{"Stopped Flows:", stats.path("stoppedFlows").asText("0")});
        entries.add(new String[]{"Total Nodes:", stats.path("totalNodes").asText("0")});
        entries.add(new String[]{"Total Wires:", stats.path("totalWires").asText("0")
                + " (local: " + stats.path("localWires").asText("0")
                + ", mqtt: " + stats.path("mqttWires").asText("0") + ")"});
        entries.add(new String[]{"Throughput:", stats.path("throughput").asText("0") + " msg/s"});
        entries.add(new String[]{"Total Errors:", stats.path("totalErrors").asText("0")
                + " (" + stats.path("errorRate").asText("0") + "%)"});
        entries.add(new String[]{"Heap Used:", stats.path("heapUsedMb").asText("0") + " MB"
                + " / " + stats.path("heapMaxMb").asText("0") + " MB"});
        entries.add(new String[]{"Active Threads:", stats.path("activeThreads").asText("0")});
        entries.add(new String[]{"Influx:", stats.path("influxStatus").asText("-")});

        TablePrinter.printBox("FBP Engine Statistics", entries);
    }

    // broker status - 브로커 연결 상태
    private void brokerStatus(boolean jsonOutput) throws Exception {
        String response = this.context.getRestApiClient().get("/broker/status");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode broker = this.objectMapper.readTree(response);
        System.out.println("System Broker: " + broker.path("url").asText("-"));
        System.out.println("  Status:        " + broker.path("status").asText("-"));
        System.out.println("  Client ID:     " + broker.path("clientId").asText("-"));
        System.out.println("  Active Topics: " + broker.path("activeTopics").asText("0"));
        System.out.println("  Messages/sec:  " + broker.path("inRate").asText("0")
                + " (in) / " + broker.path("outRate").asText("0") + " (out)");
    }

    // influx status - InfluxDB 연결 상태
    private void influxStatus(boolean jsonOutput) throws Exception {
        boolean connected = false;
        String lastError = "-";

        try {
            connected = this.context.getInfluxQueryClient().isConnected();
        } catch (Exception e) {
            lastError = e.getMessage();
        }

        String response = this.context.getRestApiClient().get("/influx/status");

        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode influx = this.objectMapper.readTree(response);
        System.out.println("InfluxDB: " + this.context.getRestApiClient().get("/health"));
        System.out.println("  Status:        " + (connected ? "CONNECTED" : "DISCONNECTED"));
        System.out.println("  Batch Queue:   " + influx.path("batchQueueSize").asText("0")
                + " / " + influx.path("batchQueueMax").asText("0"));
        System.out.println("  Last Flush:    " + influx.path("lastFlushMs").asText("-") + "ms ago"
                + " (" + influx.path("lastFlushPoints").asText("0") + " points written)");
        System.out.println("  Total Written: " + influx.path("totalWritten").asText("0") + " points");
        System.out.println("  Last Error:    " + lastError);
    }
}