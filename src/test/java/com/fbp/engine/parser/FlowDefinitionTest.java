package com.fbp.engine.parser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FlowDefinitionTest {

    private FlowDefinition definition;

    @BeforeEach
    void setUp() {
        List<NodeDefinition> nodes = List.of(
                new NodeDefinition("sensor", "MqttSubscriber", Map.of("topic", "sensor/temp")),
                new NodeDefinition("rule", "ThresholdFilter", Map.of("threshold", "30.0"))
        );

        List<ConnectionDefinition> connections = List.of(
                new ConnectionDefinition("sensor:out", "rule:in")
        );

        this.definition = new FlowDefinition("flow", "테스트", null, nodes, connections, null);
    }

    @Test
    @DisplayName("불변성 - 생성 후 노드/연결 목록 수정 불가 (unmodifiable)")
    void immutabilityTest() {
        assertThrows(UnsupportedOperationException.class, () -> {
            this.definition.getNodes().add(new NodeDefinition("id", "type", Map.of()));
        });

        assertThrows(UnsupportedOperationException.class, () -> {
            this.definition.getConnections().add(new ConnectionDefinition("a:out", "b:in"));
        });
    }

    @Test
    @DisplayName("노드 조회 - getNode(id)로 특정 노드 정의 조회")
    void getNodeTest() {
        assertTrue(this.definition.getNode("sensor").isPresent());
        assertFalse(this.definition.getNode("unknown").isPresent());
    }

    @Test
    @DisplayName("연결 유효성 - 모든 연결이 존재하는 노드를 참조하는지 검증")
    void validateConnectionsTest() {
        List<String> errors = this.definition.validate();
        assertTrue(errors.isEmpty());
    }
}