package com.fbp.engine.cli.command;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.cli.CliContext;
import com.fbp.engine.cli.output.JsonPrinter;
import com.fbp.engine.cli.output.TablePrinter;
import lombok.extern.slf4j.Slf4j;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// flow 명령어 처리
@Slf4j
public class FlowCommand {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public FlowCommand(CliContext context) {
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
                case "deploy" -> this.deploy(args, jsonOutput);
                case "stop" -> this.stop(args, jsonOutput);
                case "restart" -> this.restart(args, jsonOutput);
                case "remove" -> this.remove(args, jsonOutput);
                case "status" -> this.status(args, jsonOutput);
                case "patch" -> this.patch(args, jsonOutput);
                case "add-node" -> this.addNode(args, jsonOutput);
                case "remove-node" -> this.removeNode(args, jsonOutput);
                case "add-wire" -> this.addWire(args, jsonOutput);
                case "remove-wire" -> this.removeWire(args, jsonOutput);
                case "update-config" -> this.updateConfig(args, jsonOutput);
                case "history" -> this.history(args, jsonOutput);
                case "rollback" -> this.rollback(args, jsonOutput);
                case "start" -> this.start(args, jsonOutput);
                case "topology" -> this.topology(args, jsonOutput);
                default -> System.out.println("알 수 없는 명령어: " + args[1]);
            }
        } catch (Exception e) {
            System.out.println("오류: " + e.getMessage());
        }
    }

    // flow list
    private void list(boolean jsonOutput) throws Exception {
        String response = this.context.getRestApiClient().get("/flows");

        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode root = this.objectMapper.readTree(response);
        List<String> headers = List.of("ID", "STATUS", "TRANSPORT", "NODES", "WIRES");
        List<List<String>> rows = new ArrayList<>();

        for (JsonNode flow : root) {
            rows.add(List.of(
                    flow.path("id").asText(""),
                    flow.path("status").asText(""),
                    flow.path("transport").asText("local"),
                    flow.path("nodeCount").asText("0"),
                    flow.path("wireCount").asText("0")
            ));
        }

        TablePrinter.print(headers, rows);
    }

    // flow deploy <file>
    private void deploy(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow deploy <file>");
            return;
        }

        String json = Files.readString(Path.of(args[2]));
        String response = this.context.getRestApiClient().post("/flows", json);

        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        System.out.println("배포 완료: " + response);
    }

    // flow stop <id>
    private void stop(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow stop <id>");
            return;
        }

        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/stop", "");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("정지 완료: " + args[2]);
    }

    // flow restart <id>
    private void restart(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow restart <id>");
            return;
        }

        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/restart", "");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("재시작 완료: " + args[2]);
    }

    // flow remove <id>
    private void remove(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow remove <id>");
            return;
        }

        String response = this.context.getRestApiClient().delete("/flows/" + args[2]);
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("삭제 완료: " + args[2]);
    }

    // flow status <id>
    private void status(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow status <id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/flows/" + args[2]);
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode flow = this.objectMapper.readTree(response);
        System.out.println("Flow: " + args[2]);
        System.out.println("  Status:    " + flow.path("status").asText());
        System.out.println("  Transport: " + flow.path("transport").asText("local"));
        System.out.println("  Nodes:     " + flow.path("nodeCount").asText("0"));
        System.out.println("  Wires:     " + flow.path("wireCount").asText("0"));
        System.out.println("  Processed: " + flow.path("processed").asText("0") + " messages");
        System.out.println("  Errors:    " + flow.path("errors").asText("0"));
        System.out.println("  Revision:  " + flow.path("revision").asText("-"));
        System.out.println("  Uptime:    " + flow.path("uptime").asText("-"));
    }

    // flow patch <id> <file>
    private void patch(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow patch <id> <file>");
            return;
        }

        String flowId = args[2];
        String json = Files.readString(Path.of(args[3]));

        if (jsonOutput) {
            String response = this.context.getRestApiClient().patch("/flows/" + flowId, json, "cli-user");
            JsonPrinter.print(response);
            return;
        }

        // diff 계산을 위해 현재 플로우 정의 조회
        String currentJson = this.context.getRestApiClient().get("/flows/" + flowId);
        JsonNode currentDef = this.objectMapper.readTree(currentJson);
        JsonNode newDef = this.objectMapper.readTree(json);

        // diff 계산
        JsonNode currentNodes = currentDef.path("nodes");
        JsonNode newNodes = newDef.path("nodes");
        JsonNode currentConns = currentDef.path("connections");
        JsonNode newConns = newDef.path("connections");

        // 추가/제거된 노드 계산
        List<String> currentNodeIds = new ArrayList<>();
        List<String> newNodeIds = new ArrayList<>();
        currentNodes.forEach(n -> currentNodeIds.add(n.path("id").asText()));
        newNodes.forEach(n -> newNodeIds.add(n.path("id").asText()));

        List<String> addedNodes = newNodeIds.stream().filter(id -> !currentNodeIds.contains(id)).toList();
        List<String> removedNodes = currentNodeIds.stream().filter(id -> !newNodeIds.contains(id)).toList();
        long changedNodes = newNodes.size() - addedNodes.size();

        // 추가/제거된 연결 계산
        List<String> currentWireIds = new ArrayList<>();
        List<String> newWireIds = new ArrayList<>();
        currentConns.forEach(c -> currentWireIds.add(c.path("from").asText() + "→" + c.path("to").asText()));
        newConns.forEach(c -> newWireIds.add(c.path("from").asText() + "→" + c.path("to").asText()));

        List<String> addedWires = newWireIds.stream().filter(w -> !currentWireIds.contains(w)).toList();
        List<String> removedWires = currentWireIds.stream().filter(w -> !newWireIds.contains(w)).toList();

        // diff 출력
        System.out.printf("Calculating diff... (+%d node, +%d wires, ~%d nodes, -%d)%n",
                addedNodes.size(), addedWires.size(), changedNodes, removedNodes.size());
        System.out.println("Applying:");

        // 추가된 노드 출력
        for (String nodeId : addedNodes) {
            String nodeType = "unknown";
            for (JsonNode n : newNodes) {
                if (n.path("id").asText().equals(nodeId)) {
                    nodeType = n.path("type").asText();
                    break;
                }
            }
            System.out.printf("  + node '%s' (%s)%n", nodeId, nodeType);
        }

        // 추가된 연결 출력
        for (String wire : addedWires) {
            System.out.printf("  + wire %s%n", wire);
        }

        // 제거된 노드 출력
        for (String nodeId : removedNodes) {
            System.out.printf("  - node '%s'%n", nodeId);
        }

        // 제거된 연결 출력
        for (String wire : removedWires) {
            System.out.printf("  - wire %s%n", wire);
        }

        // 패치 적용
        String response = this.context.getRestApiClient().patch("/flows/" + flowId, json, "cli-user");
        JsonNode result = this.objectMapper.readTree(response);
        System.out.println("Patch applied. Revision: " + result.path("revision").asText("-"));
    }

    // flow add-node <id> <spec>
    private void addNode(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow add-node <id> <spec>");
            return;
        }

        String spec = args[3].startsWith("{") ? args[3] : Files.readString(Path.of(args[3]));
        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/nodes", spec, "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("노드 추가 완료: " + response);
    }

    // flow remove-node <id> <node-id>
    private void removeNode(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow remove-node <id> <node-id>");
            return;
        }

        String response = this.context.getRestApiClient().delete("/flows/" + args[2] + "/nodes/" + args[3], "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("노드 제거 완료: " + args[3]);
    }

    // flow add-wire <id> <from> <to>
    private void addWire(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 5) {
            System.out.println("사용법: flow add-wire <id> <from> <to>");
            return;
        }

        String body = this.objectMapper.writeValueAsString(Map.of("from", args[3], "to", args[4]));
        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/wires", body, "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("연결 추가 완료: " + args[3] + " -> " + args[4]);
    }

    // flow remove-wire <id> <wire-id>
    private void removeWire(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow remove-wire <id> <wire-id>");
            return;
        }

        String response = this.context.getRestApiClient().delete("/flows/" + args[2] + "/wires/" + args[3], "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("연결 제거 완료: " + args[3]);
    }

    // flow update-config <id> <node-id> <config>
    private void updateConfig(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 5) {
            System.out.println("사용법: flow update-config <id> <node-id> <config>");
            return;
        }

        String config = args[4].startsWith("{") ? args[4] : Files.readString(Path.of(args[4]));
        String response = this.context.getRestApiClient().patch("/flows/" + args[2] + "/nodes/" + args[3] + "/config", config, "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("설정 변경 완료: " + args[3]);
    }

    // flow history <id>
    private void history(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow history <id>");
            return;
        }

        String response = this.context.getRestApiClient().get("/flows/" + args[2] + "/history");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        JsonNode root = this.objectMapper.readTree(response);
        List<String> headers = List.of("REVISION", "TYPE", "AUTHOR", "DESCRIPTION", "TIMESTAMP");
        List<List<String>> rows = new ArrayList<>();

        for (JsonNode record : root) {
            rows.add(List.of(
                    record.path("revision").asText(),
                    record.path("changeType").asText(),
                    record.path("author").asText(),
                    record.path("description").asText(),
                    record.path("timestamp").asText()
            ));
        }

        TablePrinter.print(headers, rows);
    }

    // flow rollback <id> <rev>
    private void rollback(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow rollback <id> <rev>");
            return;
        }

        String body = this.objectMapper.writeValueAsString(Map.of("revision", args[3]));
        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/rollback", body, "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("롤백 완료: revision=" + args[3]);
    }

    // flow start <id>
    private void start(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow start <id>");
            return;
        }

        String response = this.context.getRestApiClient().post("/flows/" + args[2] + "/start", "");

        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }

        System.out.println("시작 완료: " + args[2]);
    }

    // flow topology <id>
    private void topology(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 3) {
            System.out.println("사용법: flow topology <id>");
            return;
        }

        String flowId = args[2];

        // 노드 목록 (engine 필드 포함)
        String nodesJson = this.context.getRestApiClient().get("/flows/" + flowId + "/nodes");
        // 엔진 목록
        String enginesJson = this.context.getRestApiClient().get("/engines");

        if (jsonOutput) {
            JsonPrinter.print(nodesJson);
            return;
        }

        JsonNode nodes = this.objectMapper.readTree(nodesJson);
        JsonNode engines = this.objectMapper.readTree(enginesJson);

        // 엔진별 노드 분류
        Map<String, List<String>> engineNodes = new java.util.LinkedHashMap<>();
        for (JsonNode node : nodes) {
            String engine = node.path("engine").asText("");
            if (engine.isBlank()) engine = "(local)";
            engineNodes.computeIfAbsent(engine, k -> new ArrayList<>()).add(
                    node.path("id").asText() + " [" + node.path("type").asText() + "]"
            );
        }

        // 엔진 상태 맵
        Map<String, String> engineStatus = new java.util.HashMap<>();
        for (JsonNode eng : engines) {
            engineStatus.put(eng.path("engine_id").asText(), eng.path("status").asText("UNKNOWN"));
        }

        System.out.println("Flow: " + flowId);
        boolean isDistributed = engineNodes.size() > 1 || !engineNodes.containsKey("(local)");
        System.out.println("Type: " + (isDistributed ? "DISTRIBUTED" : "LOCAL"));
        System.out.println();

        engineNodes.forEach((engine, nodeList) -> {
            String status = engineStatus.getOrDefault(engine, "");
            System.out.printf("  [%s]%s%n", engine, status.isBlank() ? "" : " (" + status + ")");
            nodeList.forEach(n -> System.out.println("    - " + n));
            System.out.println();
        });

        // 연결 정보
        String wiresJson = this.context.getRestApiClient().get("/flows/" + flowId + "/wires");
        JsonNode wires = this.objectMapper.readTree(wiresJson);
        if (wires.size() > 0) {
            System.out.println("  Connections:");
            for (JsonNode wire : wires) {
                System.out.printf("    %s → %s [%s]%n",
                        wire.path("from").asText(),
                        wire.path("to").asText(),
                        wire.path("transport").asText("local"));
            }
        }

        // cross-engine 통계 (분산 플로우일 때만)
        if (isDistributed) {
            try {
                String ceStatsJson = this.context.getRestApiClient().get("/flows/" + flowId + "/cross-engine-stats");
                JsonNode ceStats = this.objectMapper.readTree(ceStatsJson);
                if (ceStats.isArray() && ceStats.size() > 0) {
                    double totalThroughput = 0;
                    double totalRttAvg = 0;
                    long maxRttP99 = 0;
                    int count = 0;
                    for (JsonNode stat : ceStats) {
                        totalThroughput += stat.path("throughputMsgPerSec").asDouble();
                        totalRttAvg += stat.path("rttAvgMs").asDouble();
                        maxRttP99 = Math.max(maxRttP99, stat.path("rttP99Ms").asLong());
                        count++;
                    }
                    System.out.printf("  Throughput: %,.0f msg/s end-to-end%n", totalThroughput);
                    System.out.printf("  Cross-engine latency (avg/p99): %.1fms / %dms%n",
                            count > 0 ? totalRttAvg / count : 0.0, maxRttP99);
                    System.out.println();
                }
            } catch (Exception ignored) {
                // stats 조회 실패 시 생략
            }
        }

        System.out.println("  Peer Engines:");
        boolean allOnline = true;
        for (JsonNode eng : engines) {
            String eid = eng.path("engine_id").asText();
            String status = eng.path("status").asText();
            if (!"SELF".equals(status)) {
                System.out.printf("    [%s: %s]%n", eid, status);
                if (!"ONLINE".equals(status)) allOnline = false;
            }
        }

        System.out.println();
        System.out.println("  Status: " + (isDistributed ? (allOnline ? "HEALTHY" : "DEGRADED") : "LOCAL"));
    }

    private void printHelp() {
        System.out.println("사용법: flow <command> [options]");
        System.out.println("  list                              - 플로우 목록");
        System.out.println("  deploy <file>                     - 플로우 배포");
        System.out.println("  start <id>                        - 플로우 시작");
        System.out.println("  stop <id>                         - 플로우 정지");
        System.out.println("  restart <id>                      - 플로우 재시작");
        System.out.println("  remove <id>                       - 플로우 삭제");
        System.out.println("  status <id>                       - 플로우 상태");
        System.out.println("  topology <id>                     - 분산 플로우 토폴로지");
        System.out.println("  patch <id> <file>                 - 플로우 패치");
        System.out.println("  add-node <id> <spec>              - 노드 추가");
        System.out.println("  remove-node <id> <node-id>        - 노드 제거");
        System.out.println("  add-wire <id> <from> <to>         - 연결 추가");
        System.out.println("  remove-wire <id> <wire-id>        - 연결 제거");
        System.out.println("  update-config <id> <node-id> <c>  - 설정 변경");
        System.out.println("  history <id>                      - 변경 이력");
        System.out.println("  rollback <id> <rev>               - 롤백");
    }
}