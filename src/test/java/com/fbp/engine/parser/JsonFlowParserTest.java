package com.fbp.engine.parser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JsonFlowParserTest {

    private JsonFlowParser parser;

    @BeforeEach
    void setUp() {
        this.parser = new JsonFlowParser();
    }

    private static final String VALID_JSON = """
            {
              "id": "test-flow",
              "name": "테스트",
              "nodes": [
                {"id": "sensor", "type": "MqttSubscriber", "config": {"topic": "sensor/temp", "qos": 1, "enabled": true}},
                {"id": "rule",   "type": "ThresholdFilter", "config": {"threshold": 30.0}}
              ],
              "connections": [
                {"from": "sensor:out", "to": "rule:in"}
              ]
            }
            """;

    @Test
    @DisplayName("정상 파싱 - 유효한 JSON -> FlowDefinition 정상 변환")
    void parseValidJsonTest() {
        FlowDefinition def = this.parser.parse(VALID_JSON);

        assertEquals("test-flow", def.getId());
        assertEquals("테스트", def.getName());
    }

    @Test
    @DisplayName("노드 목록 - 파싱된 FlowDefinition의 노드 수와 각 노드의 id, type, config 일치")
    void nodeListTest() {
        FlowDefinition def = this.parser.parse(VALID_JSON);

        assertEquals(2, def.getNodes().size());
        assertEquals("sensor", def.getNodes().getFirst().getId());
        assertEquals("MqttSubscriber", def.getNodes().getFirst().getType());
    }

    @Test
    @DisplayName("연결 목록 - 파싱된 연결의 from/to 정보가 JSON과 일치")
    void connectionListTest() {
        FlowDefinition def = this.parser.parse(VALID_JSON);

        assertEquals(1, def.getConnections().size());
        assertEquals("sensor", def.getConnections().getFirst().getSourceNodeId());
        assertEquals("out", def.getConnections().getFirst().getSourcePort());
        assertEquals("rule", def.getConnections().getFirst().getTargetNodeId());
        assertEquals("in", def.getConnections().getFirst().getTargetPort());
    }

    @Test
    @DisplayName("필수 필드 누락 - id (플로우 id가 없으면 FlowParserException")
    void missingIdTest() {
        String invalidJson = """
            {
              "name": "테스트",
              "nodes": [
                {"id": "sensor", "type": "MqttSubscriber", "config": {"topic": "sensor/temp", "qos": 1, "enabled": true}},
                {"id": "rule",   "type": "ThresholdFilter", "config": {"threshold": 30.0}}
              ],
              "connections": [
                {"from": "sensor:out", "to": "rule:in"}
              ]
            }
            """;

        assertThrows(FlowParserException.class, () -> {
            this.parser.parse(invalidJson);
        });
    }

    @Test
    @DisplayName("필수 필드 누락 - nodes (nodes 배열이 없으면 예외)")
    void missingNodesTest() {
        String invalidJson = """
            {
              "id": "test-flow",
              "name": "테스트",
              "connections": [
                {"from": "sensor:out", "to": "rule:in"}
              ]
            }
            """;

        assertThrows(FlowParserException.class, () -> {
            this.parser.parse(invalidJson);
        });
    }

    @Test
    @DisplayName("빈 노드 목록 (nodes가 빈 배열이면 예외)")
    void emptyNodesTest() {
        String invalidJson = """
            {
              "id": "test-flow",
              "name": "테스트",
              "nodes": [],
              "connections": [
                {"from": "sensor:out", "to": "rule:in"}
              ]
            }
            """;

        assertThrows(FlowParserException.class, () -> {
            this.parser.parse(invalidJson);
        });
    }

    @Test
    @DisplayName("잘못된 JSON 형식 (문법 오류 JSON -> 적절한 예외)")
    void invalidJsonTest() {
        assertThrows(FlowParserException.class, () -> {
            this.parser.parse("{invalid}");
        });
    }

    @Test
    @DisplayName("연결의 포트 파싱")
    void portParsingTest() {
        // "sensor:out" → sourceNode="sensor", sourcePort="out"
        ConnectionDefinition conn = new ConnectionDefinition("sensor:out", "rule:in");

        assertEquals("sensor", conn.getSourceNodeId());
        assertEquals("out", conn.getSourcePort());
    }

    @Test
    @DisplayName("잘못된 연결 형식")
    void invalidConnectionFormatTest() {
        // "sensor" (포트 없음) → 예외
        assertThrows(FlowParserException.class, () -> {
            new ConnectionDefinition("sensor", "rule:in");
        });
    }

    @Test
    @DisplayName("존재하지 않는 노드 참조")
    void undefinedNodeReferenceTest() {
        // 연결에서 정의되지 않은 노드 id 참조 시 예외
        String json = """
                {"id": "f", "nodes": [{"id": "a", "type": "T"}],
                 "connections": [{"from": "a:out", "to": "unknown:in"}]}
                """;
        // nodes 배열에 노드 아이디는 a 밖에 없는데 connections 배열에 존재하지 않는 노드 아이디인 unknown이 있음

        assertThrows(FlowParserException.class, () -> {
            this.parser.parse(json);
        });
    }

    @Test
    @DisplayName("중복 노드 id - 같은 id의 노드가 두 개 이상이면 예외")
    void duplicateNodeTest() {

        String json = """
                {"id": "f", "nodes": [
                  {"id": "a", "type": "T"},
                  {"id": "a", "type": "T"}
                ]}
                """;

        assertThrows(FlowParserException.class, () -> {
            this.parser.parse(json);
        });
    }

    @Test
    @DisplayName("config 타입 보존 - config의 숫자, 문자열, boolean 값이 타입을 유지한 채 파싱됨")
    void configTypePreservationTest() {
        FlowDefinition def = this.parser.parse(VALID_JSON);

        NodeDefinition sensor = def.getNodes().getFirst();

        // {"id": "sensor", "type": "MqttSubscriber", "config": {"topic": "sensor/temp", "qos": 1, "enabled": true}}

        assertEquals("sensor/temp", sensor.getConfig().get("topic"));
        assertEquals(1, sensor.getConfig().get("qos"));
        assertEquals(true, sensor.getConfig().get("enabled"));
    }
}