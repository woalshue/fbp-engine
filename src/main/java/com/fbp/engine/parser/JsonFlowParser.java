package com.fbp.engine.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.metrics.collector.DomainMetricDefinition;

import java.io.InputStream;
import java.util.*;

// 제이슨 -> FlowDefinition 변환
public class JsonFlowParser implements FlowParser {

    private final ObjectMapper objectMapper = new ObjectMapper();

    // InputStream 버전
    @Override
    public FlowDefinition parse(InputStream input) {

        try {
            JsonNode root = this.objectMapper.readTree(input);

            return this.parseRoot(root);
        } catch (FlowParserException e) {
            throw e;
        } catch (Exception e) {
            throw new FlowParserException("JSON 파싱 실패", e);
        }
    }

    // String 버전
    @Override
    public FlowDefinition parse(String json) {

        try {
            JsonNode root = this.objectMapper.readTree(json);

            return this.parseRoot(root);
        } catch (FlowParserException e) {
            throw e;
        } catch (Exception e) {
            throw new FlowParserException("JSON 파싱 실패", e);
        }
    }

    private FlowDefinition parseRoot(JsonNode root) {

        // 필수 필드 검증
        if (!root.has("id") || root.get("id").asText().isBlank()) {
            throw new FlowParserException("플로우 id가 없습니다.");
        }

        if (!root.has("nodes")) {
            throw new FlowParserException("nodes 배열이 없습니다.");
        }

        if (root.get("nodes").isEmpty()) {
            throw new FlowParserException("nodes 배열이 비어있습니다.");
        }

        String id = root.get("id").asText();
        String name = root.has("name") ? root.get("name").asText() : null;
        String description = root.has("description") ? root.get("description").asText() : null;
        TransportDefinition transport = null;
        if (root.has("transport")) {
            JsonNode transportJson = root.get("transport");
            String type = transportJson.has("type") ? transportJson.get("type").asText() : "local";
            String broker = transportJson.has("broker") ? transportJson.get("broker").asText() : null;
            int qos = transportJson.has("qos") ? transportJson.get("qos").asInt() : 1;

            transport = new TransportDefinition(type, broker, qos);
        }

        // 노드 파싱
        List<NodeDefinition> nodes = new ArrayList<>(); // 실제 NodeDefinition 저장
        Set<String> nodeIds = new HashSet<>(); // 중복체크, 조회 위해서

        for (JsonNode nodeJson : root.get("nodes")) {

            String nodeId = nodeJson.has("id") ? nodeJson.get("id").asText() : null;
            String nodeType = nodeJson.has("type") ? nodeJson.get("type").asText() : null;

            if (Objects.isNull(nodeId)) {
                throw new FlowParserException("노드 id가 없습니다.");
            }

            // Set의 add는 단순히 넣는 게 아니라 '이번에 실제로 추가됐는지'를 불리언으로 리턴함
            // Set 내부에 넣으려는 요소가 없었는데 추가하면 true 리턴하고, 이미 있을때 중복 추가 하려고 하면 추가 안 되고 false 리턴
            if (!nodeIds.add(nodeId)) { // 이미 존재하는 노드 아이디라면
                throw new FlowParserException("중복된 노드 id: " + nodeId);
            }

            Map<String, Object> config = new HashMap<>();
            if (nodeJson.has("config")) {
                config = this.objectMapper.convertValue(nodeJson.get("config"), Map.class); // 제이슨을 맵으로 변환
            }

            String nodeEngine = nodeJson.has("engine") ? nodeJson.get("engine").asText() : null;
            nodes.add(new NodeDefinition(nodeId, nodeType, config, nodeEngine));
        }

        // 연결 파싱
        List<ConnectionDefinition> connections = new ArrayList<>();

        if (root.has("connections")) {

            for (JsonNode connJson : root.get("connections")) {
                String from = connJson.get("from").asText();
                String to = connJson.get("to").asText();
                String connTransport = connJson.has("transport") ? connJson.get("transport").asText() : null;

                ConnectionDefinition conn = new ConnectionDefinition(from, to, connTransport);

                // 존재하지 않는 노드 참조하고 있지는 않은지 검증
                if (!nodeIds.contains(conn.getSourceNodeId())) {
                    throw new FlowParserException("존재하지 않는 소스 노드: " + conn.getSourceNodeId());
                }

                if (!nodeIds.contains(conn.getTargetNodeId())) {
                    throw new FlowParserException("존재하지 않는 타겟 노드: " + conn.getTargetNodeId());
                }

                connections.add(conn);
            }
        }

        // 추가
        List<DomainMetricDefinition> domainMetrics = new ArrayList<>();

        if (root.has("metrics") && root.get("metrics").has("domain")) {

            for (JsonNode domainJson : root.get("metrics").get("domain")) {
                String metricName = domainJson.get("name").asText();
                JsonNode sourceJson = domainJson.get("source");
                String sourceNode = sourceJson.get("node").asText();
                String sourcePort = sourceJson.get("port").asText();
                String field = domainJson.get("field").asText();

                Map<String, String> tags = new HashMap<>();
                if (domainJson.has("tags")) {
                    domainJson.get("tags").fields().forEachRemaining(
                            entry -> tags.put(entry.getKey(), entry.getValue().asText()));
                }

                List<String> windows = new ArrayList<>();
                if (domainJson.has("windows")) {
                    domainJson.get("windows").forEach(w -> windows.add(w.asText()));
                }

                domainMetrics.add(new DomainMetricDefinition(
                        metricName, sourceNode, sourcePort, field, tags, windows
                ));
            }
        }

        return new FlowDefinition(id, name, description, nodes, connections, transport, domainMetrics);
    }
}