package com.fbp.engine.engine;

import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.node.PrintNode;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.FlowParserException;
import com.fbp.engine.parser.JsonFlowParser;
import com.fbp.engine.registry.NodeRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FlowManagerTest {

    private FlowManager manager;
    private NodeRegistry registry;
    private JsonFlowParser parser;

    @BeforeEach
    void setUp() {
        this.registry = new NodeRegistry();
        this.registry.register("PrintNode", config -> new PrintNode("print-" + System.nanoTime()));

        this.manager = new FlowManager(new FlowEngine(), registry);
        this.parser = new JsonFlowParser();
    }

    private FlowDefinition singleNodeFlow(String flowId) {
        return this.parser.parse("""
                {"id": "%s", "nodes": [{"id": "print", "type": "PrintNode"}]}
                """.formatted(flowId));
    }

    @Test
    @DisplayName("deploy - FlowDefinition으로 플로우 배포 -> 실행 상태 확인")
    void deployTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));
    }

    @Test
    @DisplayName("list - 배포된 플로우 목록 확인")
    void listTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));
        this.manager.deploy(this.singleNodeFlow("flow2"));

        assertTrue(this.manager.list().containsAll(List.of("flow1", "flow2")));
    }

    @Test
    @DisplayName("getStatus - 특정 플로우의 상태(RUNNING, STOPPED) 조회")
    void getStatusTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));
    }

    @Test
    @DisplayName("stop - 실행 중인 플로우 정지")
    void stopTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));

        this.manager.stop("flow1");

        assertEquals(FlowManager.FlowStatus.STOPPED, this.manager.getStatus("flow1"));
    }

    @Test
    @DisplayName("restart - 정지된 플로우 재시작")
    void restartTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));

        this.manager.stop("flow1");

        assertEquals(FlowManager.FlowStatus.STOPPED, this.manager.getStatus("flow1"));

        this.manager.restart("flow1");

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));
    }

    @Test
    @DisplayName("remove - 플로우 삭제 (정지 후 제거)")
    void removeTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertTrue(this.manager.list().contains("flow1"));

        this.manager.remove("flow1");

        assertFalse(this.manager.list().contains("flow1"));
    }

    @Test
    @DisplayName("실행 중 삭제 - RUNNING 상태의 플로우 삭제 시 자동 정지 후 삭제")
    void removeRunningFlowTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertEquals(FlowManager.FlowStatus.RUNNING, this.manager.getStatus("flow1"));

        this.manager.remove("flow1"); // 실행 중 삭제

        assertFalse(this.manager.list().contains("flow1"));
    }

    @Test
    @DisplayName("존재하지 않는 id 조작 - 없는 id로 stop/restart/remove 시 예외")
    void unknownIdTest() {
        assertThrows(FlowParserException.class, () -> {
            this.manager.stop("unknown");
        });

        assertThrows(FlowParserException.class, () -> {
            this.manager.restart("unknown");
        });

        assertThrows(FlowParserException.class, () -> {
            this.manager.remove("unknown");
        });
    }

    @Test
    @DisplayName("중복 id 배포 - 이미 존재하는 id의 플로우 배포 시 예외")
    void duplicateIdDeployTest() {
        this.manager.deploy(this.singleNodeFlow("flow1"));

        assertThrows(FlowParserException.class, () -> {
            this.manager.deploy(this.singleNodeFlow("flow1"));
        });
    }

    @Test
    @DisplayName("미등록 노드 타입 - FlowDefinition에 NodeRegistry에 없는 타입이 있으면 배포 실패")
    void unregisteredNodeTypeTest() {
        // 현재 NodeRegistry에 "PrintNode" 타입만 있음
        FlowDefinition def = this.parser.parse("""
                {"id": "flow1", "nodes": [{"id": "x", "type": "UnknownNode"}]}
                """);

        assertThrows(FlowParserException.class, () -> {
            this.manager.deploy(def);
        });
    }
}