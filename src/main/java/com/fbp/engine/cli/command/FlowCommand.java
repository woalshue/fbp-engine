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
        if (args.length > 2) {
            this.printHelp();
            return;
        }

        try {
            switch (args[1]) {
                case "list"          -> this.list(jsonOutput);
                case "deploy"        -> this.deploy(args, jsonOutput);
                case "stop"          -> this.stop(args, jsonOutput);
                case "restart"       -> this.restart(args, jsonOutput);
                case "remove"        -> this.remove(args, jsonOutput);
                case "status"        -> this.status(args, jsonOutput);
                case "patch"         -> this.patch(args, jsonOutput);
                case "add-node"      -> this.addNode(args, jsonOutput);
                case "remove-node"   -> this.removeNode(args, jsonOutput);
                case "add-wire"      -> this.addWire(args, jsonOutput);
                case "remove-wire"   -> this.removeWire(args, jsonOutput);
                case "update-config" -> this.updateConfig(args, jsonOutput);
                case "history"       -> this.history(args, jsonOutput);
                case "rollback"      -> this.rollback(args, jsonOutput);
                default              -> System.out.println("알 수 없는 명령어: " + args[1]);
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
    }

    // flow patch <id> <file>
    private void patch(String[] args, boolean jsonOutput) throws Exception {
        if (args.length < 4) {
            System.out.println("사용법: flow patch <id> <file>");
            return;
        }

        String json = Files.readString(Path.of(args[3]));
        String response = this.context.getRestApiClient().patch("/flows/" + args[2], json, "cli-user");
        if (jsonOutput) {
            JsonPrinter.print(response);
            return;
        }
        System.out.println("패치 완료: " + response);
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

    private void printHelp() {
        System.out.println("사용법: flow <command> [options]");
        System.out.println("  list                              - 플로우 목록");
        System.out.println("  deploy <file>                     - 플로우 배포");
        System.out.println("  stop <id>                         - 플로우 정지");
        System.out.println("  restart <id>                      - 플로우 재시작");
        System.out.println("  remove <id>                       - 플로우 삭제");
        System.out.println("  status <id>                       - 플로우 상태");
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