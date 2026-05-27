package com.fbp.engine.cli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jline.reader.Candidate;
import org.jline.reader.Completer;
import org.jline.reader.LineReader;
import org.jline.reader.ParsedLine;

import java.util.List;

// 동적 자동완성 - flow id, node id, sensor name 동적 제공
public class DynamicCompleter implements Completer {

    private final CliContext context;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DynamicCompleter(CliContext context) {
        this.context = context;
    }

    @Override
    public void complete(LineReader reader, ParsedLine line, List<Candidate> candidates) {
        List<String> words = line.words();
        int wordIndex = line.wordIndex();

        if (words.isEmpty()) {
            addTopLevelCommands(candidates);
            return;
        }

        String firstWord = words.get(0);

        // 첫 번째 단어 자동완성
        if (wordIndex == 0) {
            addTopLevelCommands(candidates);
            return;
        }

        // flow 명령어 자동완성
        if ("flow".equals(firstWord)) {
            if (wordIndex == 1) {
                addFlowSubCommands(candidates);
            } else if (wordIndex == 2) {
                // flow <subcommand> <flow-id>
                addFlowIds(candidates);
            }
            return;
        }

        // node 명령어 자동완성
        if ("node".equals(firstWord)) {
            if (wordIndex == 1) {
                List.of("list", "info", "stats").forEach(c -> candidates.add(new Candidate(c)));
            } else if (wordIndex == 2) {
                String subCommand = words.size() > 1 ? words.get(1) : "";
                if ("list".equals(subCommand)) {
                    addFlowIds(candidates); // node list <flow-id>
                } else {
                    addNodeIds(candidates); // node info/stats <node-id>
                }
            }
            return;
        }

        // wire 명령어 자동완성
        if ("wire".equals(firstWord)) {
            if (wordIndex == 1) {
                List.of("list", "info", "stats").forEach(c -> candidates.add(new Candidate(c)));
            } else if (wordIndex == 2) {
                String subCommand = words.size() > 1 ? words.get(1) : "";
                if ("list".equals(subCommand)) {
                    addFlowIds(candidates); // wire list <flow-id>
                } else {
                    addWireIds(candidates); // wire info/stats <wire-id>
                }
            }
            return;
        }

        // monitor 명령어 자동완성
        if ("monitor".equals(firstWord)) {
            if (wordIndex == 1) {
                List.of("flow", "node", "data").forEach(c -> candidates.add(new Candidate(c)));
            } else if (wordIndex == 2) {
                String subCommand = words.size() > 1 ? words.get(1) : "";
                if ("node".equals(subCommand)) {
                    addNodeIds(candidates);
                } else {
                    addFlowIds(candidates);
                }
            }
            return;
        }

        // sensor 명령어 자동완성
        if ("sensor".equals(firstWord)) {
            if (wordIndex == 1) {
                List.of("list", "stats").forEach(c -> candidates.add(new Candidate(c)));
            } else if (wordIndex == 2) {
                addSensorNames(candidates); // sensor stats <name>
            } else if (wordIndex == 3) {
                candidates.add(new Candidate("--window"));
            } else if (wordIndex == 4) {
                List.of("1m", "1h", "1d").forEach(c -> candidates.add(new Candidate(c)));
            } else if (wordIndex == 5) {
                candidates.add(new Candidate("--range"));
            } else if (wordIndex == 6) {
                List.of("1h", "6h", "24h", "7d", "30d").forEach(c -> candidates.add(new Candidate(c)));
            }
            return;
        }

        // broker/influx 자동완성
        if ("broker".equals(firstWord) || "influx".equals(firstWord)) {
            if (wordIndex == 1) {
                candidates.add(new Candidate("status"));
            }
        }
    }

    private void addTopLevelCommands(List<Candidate> candidates) {
        List.of("flow", "node", "wire", "monitor", "sensor",
                        "stats", "broker", "influx", "help", "exit")
                .forEach(c -> candidates.add(new Candidate(c)));
    }

    private void addFlowSubCommands(List<Candidate> candidates) {
        List.of("list", "deploy", "start", "stop", "restart", "remove",
                        "status", "patch", "add-node", "remove-node", "add-wire",
                        "remove-wire", "update-config", "history", "rollback")
                .forEach(c -> candidates.add(new Candidate(c)));
    }

    // REST API에서 flow id 목록 동적 조회
    private void addFlowIds(List<Candidate> candidates) {
        try {
            String response = this.context.getRestApiClient().get("/flows");
            JsonNode root = this.objectMapper.readTree(response);
            for (JsonNode flow : root) {
                String id = flow.path("id").asText();
                if (!id.isBlank()) candidates.add(new Candidate(id));
            }
        } catch (Exception e) {
            // 엔진 연결 실패 시 자동완성 생략
        }
    }

    // REST API에서 node id 목록 동적 조회 (모든 플로우)
    private void addNodeIds(List<Candidate> candidates) {
        try {
            String flowsResponse = this.context.getRestApiClient().get("/flows");
            JsonNode flows = this.objectMapper.readTree(flowsResponse);

            for (JsonNode flow : flows) {
                String flowId = flow.path("id").asText();
                if (flowId.isBlank()) continue;

                String nodesResponse = this.context.getRestApiClient().get("/flows/" + flowId + "/nodes");
                JsonNode nodes = this.objectMapper.readTree(nodesResponse);

                for (JsonNode node : nodes) {
                    String nodeId = node.path("id").asText();
                    if (!nodeId.isBlank()) candidates.add(new Candidate(nodeId));
                }
            }
        } catch (Exception e) {
            // 엔진 연결 실패 시 자동완성 생략
        }
    }

    // REST API에서 wire id 목록 동적 조회 (모든 플로우)
    private void addWireIds(List<Candidate> candidates) {
        try {
            String flowsResponse = this.context.getRestApiClient().get("/flows");
            JsonNode flows = this.objectMapper.readTree(flowsResponse);

            for (JsonNode flow : flows) {
                String flowId = flow.path("id").asText();
                if (flowId.isBlank()) continue;

                String wiresResponse = this.context.getRestApiClient().get("/flows/" + flowId + "/wires");
                JsonNode wires = this.objectMapper.readTree(wiresResponse);

                for (JsonNode wire : wires) {
                    String wireId = wire.path("id").asText();
                    if (!wireId.isBlank()) candidates.add(new Candidate(wireId));
                }
            }
        } catch (Exception e) {
            // 엔진 연결 실패 시 자동완성 생략
        }
    }

    // InfluxDB에서 sensor name 목록 동적 조회
    private void addSensorNames(List<Candidate> candidates) {
        try {
            List<String> sensors = this.context.getInfluxQueryClient().querySensorList();
            sensors.forEach(s -> candidates.add(new Candidate(s)));
        } catch (Exception e) {
            // InfluxDB 연결 실패 시 자동완성 생략
        }
    }
}