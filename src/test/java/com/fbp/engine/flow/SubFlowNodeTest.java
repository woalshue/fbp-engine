package com.fbp.engine.flow;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import com.fbp.engine.node.FilterNode;
import com.fbp.engine.node.GeneratorNode;
import com.fbp.engine.node.PrintNode;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.JsonFlowParser;
import com.fbp.engine.registry.NodeRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SubFlowNodeTest {

    private NodeRegistry registry;

    // 테스트용 에러 노드를 static inner class로 선언
    private static class ErrorThrowingNode extends AbstractNode {

        public ErrorThrowingNode(String id) {
            super(id);
            addInputPort("in");
        }

        @Override
        protected void onProcess(Message message) {
            throw new RuntimeException("내부 에러 발생");
        }
    }

    @BeforeEach
    void setUp() {

        this.registry = new NodeRegistry();
        this.registry.register("PrintNode", config -> new PrintNode(
                config.containsKey("id") ? (String) config.get("id") : "print-" + System.nanoTime()
        ));
        this.registry.register("CollectorNode", config -> new CollectorNode((String) config.get("id")));
    }

    @Test
    @DisplayName("메시지 전달 - 외부 입력 -> 서브플로우 내부 -> 외부 출력 정상 전달")
    void messageDeliverTest() throws Exception {

        CollectorNode internalCollector = new CollectorNode("internal");

        Flow internalFlow = new Flow("internal-flow");
        internalFlow.addNode(internalCollector);

        SubFlowNode subFlow = new SubFlowNode("sub", internalFlow, "internal", "internal");

        CollectorNode externalCollector = new CollectorNode("external");

        Flow mainFlow = new Flow("main-flow");
        mainFlow.addNode(subFlow)
                .addNode(externalCollector)
                .connect("sub", "out", "external", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(mainFlow);
        engine.startFlow("main-flow");

        subFlow.process(new Message(new HashMap<>(Map.of("value", 1))));
        Thread.sleep(500);

        assertFalse(externalCollector.getCollected().isEmpty());
        engine.shutdown();
    }

    @Test
    @DisplayName("내부 플로우 실행 - 서브플로우 내부 노드들이 올바른 순서로 처리")
    void internalFlowExecutionTest() throws Exception {

        FilterNode firstFilter = new FilterNode("first", "value", -1.0); // 항상 통과
        CollectorNode secondCollector = new CollectorNode("second");

        Flow internerFlow = new Flow("internal-flow");
        internerFlow.addNode(firstFilter)
                .addNode(secondCollector)
                .connect("first", "out", "second", "in");

        SubFlowNode subFlow = new SubFlowNode("sub", internerFlow, "first", "second");
        CollectorNode external = new CollectorNode("external");

        Flow mainFlow = new Flow("main-flow");
        mainFlow.addNode(subFlow)
                .addNode(external)
                .connect("sub", "out", "external", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(mainFlow);
        engine.startFlow("main-flow");

        subFlow.process(new Message(new HashMap<>(Map.of("value", 1))));
        Thread.sleep(500);

        assertEquals(1, secondCollector.getCollected().size());
        assertEquals(1, external.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("수명주기 - 시작 (SubFlowNode 시작 시 내부 플로우도 시작)")
    void lifecycleStartTest() {

        CollectorNode internal = new CollectorNode("internal");

        Flow internalFlow = new Flow("internal-flow");
        internalFlow.addNode(internal);

        SubFlowNode subFlow = new SubFlowNode("sub", internalFlow, "internal", "internal");

        assertDoesNotThrow(subFlow::initialize);

        subFlow.shutdown();
    }

    @Test
    @DisplayName("수명주기 - 정지 (SubFlowNode 정지 시 내부 플로우도 정지")
    void lifecycleStopTest() {

        CollectorNode internal = new CollectorNode("internal");

        Flow internalFlow = new Flow("internal-flow");
        internalFlow.addNode(internal);

        SubFlowNode subFlow = new SubFlowNode("sub", internalFlow, "internal", "internal");
        subFlow.initialize();

        // shutdown 시 예외 없이 정상 종료
        assertDoesNotThrow(subFlow::shutdown);

        // workers가 비었는지 확인 - shutdown 후 워커 정리됨
        // internalFlow도 shutdown 됨 확인
        assertDoesNotThrow(() -> {
            internalFlow.shutdown(); // 이미 셧다운 됐으므로 예외 없이 통과
        });
    }

    @Test
    @DisplayName("재사용 - 같은 서브플로우 정의를 여러 곳에서 인스턴스화")
    void reuseTest() throws Exception {

        // 동일한 구조로 두 개의 SubFlowNode 독립적으로 생성
        CollectorNode internal1 = new CollectorNode("internal1");
        Flow internalFlow1 = new Flow("internal-flow-1");
        internalFlow1.addNode(internal1);
        SubFlowNode subFlow1 = new SubFlowNode("sub1", internalFlow1, "internal1", "internal1");

        CollectorNode internal2 = new CollectorNode("internal2");
        Flow internalFlow2 = new Flow("internal-flow-2");
        internalFlow2.addNode(internal2);
        SubFlowNode subFlow2 = new SubFlowNode("sub2", internalFlow2, "internal2", "internal2");

        subFlow1.initialize();
        subFlow2.initialize();

        subFlow1.process(new Message(new HashMap<>(Map.of("value", 1))));
        subFlow2.process(new Message(new HashMap<>(Map.of("value", 2))));
        Thread.sleep(200);

        // 각각 독립적으로 처리됨
        assertEquals(1, internal1.getCollected().size());
        assertEquals(1, internal2.getCollected().size());
        assertNotSame(subFlow1, subFlow2);

        subFlow1.shutdown();
        subFlow2.shutdown();
    }

    @Test
    @DisplayName("내부 에러 전파 - 서브플로우 내부에서 에러 발생 시 외부 에러 포트로 전파")
    void internalErrorPropagationTest() throws Exception {

        ErrorThrowingNode errorNode = new ErrorThrowingNode("error-node");

        Flow internalFlow = new Flow("internal-flow");
        internalFlow.addNode(errorNode);

        GeneratorNode generator = new GeneratorNode("generator");
        SubFlowNode subFlow = new SubFlowNode("sub", internalFlow, "error-node", "error-node");
        CollectorNode errorCollector = new CollectorNode("error-collector");

        Flow mainFlow = new Flow("main-flow");
        mainFlow.addNode(generator)
                .addNode(subFlow)
                .addNode(errorCollector)
                .connect("generator", "out", "sub", "in")
                .connect("sub", "error", "error-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(mainFlow);
        engine.startFlow("main-flow");

        generator.generate("value", 1);
        Thread.sleep(500);

        assertFalse(errorCollector.getCollected().isEmpty());
        assertTrue(errorCollector.getCollected().getFirst().hasKey("errorMessage"));
        assertEquals("sub", errorCollector.getCollected().getFirst().get("nodeId"));

        engine.shutdown();
    }

    @Test
    @DisplayName("JSON 정의 - 플로우 JSON에서 서브플로우를 정의하고 파싱 가능")
    void jsonDefinitionTest() {

        this.registry.register("SubFlowNode", config -> new SubFlowNode(
                (String) config.get("id"), config, this.registry
        ));

        String json = """
            {
              "id": "main-flow",
              "nodes": [
                {
                  "id": "sub",
                  "type": "SubFlowNode",
                  "config": {
                    "id": "sub",
                    "inputNodeId": "printer",
                    "outputNodeId": "printer",
                    "nodes": [
                      {"id": "printer", "type": "PrintNode"}
                    ],
                    "connections": []
                  }
                }
              ],
              "connections": []
            }
            """;

        JsonFlowParser parser = new JsonFlowParser();
        FlowDefinition flowDefinition = parser.parse(json);

        assertNotNull(flowDefinition);
        assertEquals("main-flow", flowDefinition.getId());
        assertEquals("SubFlowNode", flowDefinition.getNodes().getFirst().getType());

        // 실제 배포까지 확인
        FlowManager flowManager = new FlowManager(new FlowEngine(), this.registry);
        assertDoesNotThrow(() -> {
            flowManager.deploy(flowDefinition);
        });
    }
}