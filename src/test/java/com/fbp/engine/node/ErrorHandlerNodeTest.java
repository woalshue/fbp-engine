package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.ErrorPort;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

// ErrorPort / ErrorHandlerNode 테스트
class ErrorHandlerNodeTest {

    // 에러 포트를 가진 테스트용 노드
    private static class ErrorableNode extends AbstractNode {

        private final boolean shouldThrow;

        public ErrorableNode(String id, boolean shouldThrow) {
            super(id);
            this.shouldThrow = shouldThrow;
            addInputPort("in");
            addOutputPort("out");
            outputPorts.put("error", new ErrorPort());
        }

        @Override
        protected void onProcess(Message message) {
            if(this.shouldThrow) {
                throw new RuntimeException("테스트 에러 발생");
            }
            send("out", message);
        }
    }

    @Test
    @DisplayName("에러 발생 시 분기 - process()에서 예외 -> 에러 포트로 메시지 전달")
    void errorBranchTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        ErrorableNode errorableNode = new ErrorableNode("error-node", true);
        CollectorNode errorCollector = new CollectorNode("error-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(generator)
                .addNode(errorableNode)
                .addNode(errorCollector)
                .connect("generator", "out", "error-node", "in")
                .connect("error-node", "error", "error-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        generator.generate("value", 1);
        Thread.sleep(300);

        assertFalse(errorCollector.getCollected().isEmpty());

        engine.shutdown();
    }

    @Test
    @DisplayName("에러 메시지 내용 - 에러 메시지에 원본 메시지, 예외 정보, 노드 id 포함")
    void errorMessageContentTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        ErrorableNode errorableNode = new ErrorableNode("error-node", true);
        CollectorNode errorCollector = new CollectorNode("error-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(generator)
                .addNode(errorableNode)
                .addNode(errorCollector)
                .connect("generator",  "out",   "error-node",      "in")
                .connect("error-node", "error", "error-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        generator.generate("value", 1);
        Thread.sleep(300);

        Message errorMsg = errorCollector.getCollected().getFirst();
        assertEquals("error-node", errorMsg.get("nodeId"));
        assertEquals("테스트 에러 발생", errorMsg.get("errorMessage"));
        assertEquals("RuntimeException", errorMsg.get("errorType"));
        assertNotNull(errorMsg.get("originalPayload"));
        assertNotNull(errorMsg.get("timestamp"));

        engine.shutdown();
    }

    @Test
    @DisplayName("에러 포트 미연결 - 에러 포트가 연결되지 않았으면 로그 기록 후 계속")
    void errorPortNotConnectedTest() {

        ErrorableNode errorableNode = new ErrorableNode("error-node", true);

        // 에러 포트 미연결 시 예외 올라옴 (에러 포트가 없으므로 로그만 찍고 예외 전파)
        assertThrows(RuntimeException.class, () -> {
            errorableNode.process(new Message(new HashMap<>(Map.of("value", 1))));
        });
    }

    @Test
    @DisplayName("정상 처리 시 - 예외 없으면 에러 포트에 메시지 전달하지 않음")
    void normalProcessTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        ErrorableNode normalNode = new ErrorableNode("normal-node", false);
        CollectorNode outCollector = new CollectorNode("out-collector");
        CollectorNode errorCollector = new CollectorNode("error-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(generator)
                .addNode(normalNode)
                .addNode(outCollector)
                .addNode(errorCollector)
                .connect("generator",   "out",   "normal-node",     "in")
                .connect("normal-node", "out",   "out-collector",   "in")
                .connect("normal-node", "error", "error-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        generator.generate("value", 1);
        Thread.sleep(300);

        assertEquals(1, outCollector.getCollected().size());
        assertTrue(errorCollector.getCollected().isEmpty());

        engine.shutdown();
    }

    @Test
    @DisplayName("ErrorHandlerNode 수신 - ErrorHandlerNode가 에러 메시지를 수신하고 처리")
    void errorHandlerNodeReceiveTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        ErrorableNode errorSource = new ErrorableNode("error-source", true);
        ErrorableNode retryTarget = new ErrorableNode("retry-target", false);
        ErrorHandlerNode handler = new ErrorHandlerNode("handler", retryTarget, 1);
        CollectorNode outCollector = new CollectorNode("out-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(generator)
                .addNode(errorSource)
                .addNode(handler)
                .addNode(outCollector)
                .connect("generator",    "out",   "error-source", "in")
                .connect("error-source", "error", "handler",      "in")
                .connect("handler",      "out",   "out-collector","in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        generator.generate("value", 1);
        Thread.sleep(300);

        assertFalse(outCollector.getCollected().isEmpty());

        engine.shutdown();
    }

    @Test
    @DisplayName("재시도 로직 - ErrorHandlerNode에서 재시도 설정 시 원래 노드로 재전달")
    void retryLogicTest() throws Exception {

        ErrorableNode retryTarget = new ErrorableNode("retry-target", false);
        ErrorHandlerNode handler = new ErrorHandlerNode("handler", retryTarget, 3);
        CollectorNode outCollector = new CollectorNode("out-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(handler)
                .addNode(outCollector)
                .connect("handler", "out", "out-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        // 에러 메시지 직접 전달
        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("nodeId", "some-node");
        errorPayload.put("errorMessage", "에러");
        errorPayload.put("errorType", "RuntimeException");
        errorPayload.put("originalPayload", Map.of("value", 1));
        errorPayload.put("timestamp", System.currentTimeMillis());

        handler.process(new Message(errorPayload));
        Thread.sleep(300);

        // 재시도 성공 -> out으로 전달
        assertFalse(outCollector.getCollected().isEmpty());

        engine.shutdown();
    }

    @Test
    @DisplayName("DeadLetterNode - 재시도 초과 시 DeadLetterNode로 전달")
    void deadLetterTest() throws Exception {

        // 항상 실패하는 노드
        ErrorableNode alwaysFailNode = new ErrorableNode("always-fail", true);
        ErrorHandlerNode handler = new ErrorHandlerNode("handler", alwaysFailNode, 2);
        DeadLetterNode deadLetter = new DeadLetterNode("dead-letter");

        Flow flow = new Flow("test-flow");
        flow.addNode(handler)
                .addNode(deadLetter)
                .connect("handler", "deadLetter", "dead-letter", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("nodeId", "some-node");
        errorPayload.put("errorMessage", "에러");
        errorPayload.put("errorType", "RuntimeException");
        errorPayload.put("originalPayload", Map.of("value", 1));
        errorPayload.put("timestamp", System.currentTimeMillis());

        handler.process(new Message(errorPayload));
        Thread.sleep(300);

        assertEquals(1, deadLetter.getDeadLetterCount());

        engine.shutdown();
    }
}