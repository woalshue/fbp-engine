package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.InputPort;
import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PrintNodeTest {

    private PrintNode printNode;

    @BeforeEach
    void setUp() {
        this.printNode = new PrintNode("newId");
    }

    @Test
    @DisplayName("getId 반환")
    void getIdTest() {
        assertEquals("newId", printNode.getId());
    }

    @Test
    @DisplayName("process 정상 동작")
    void processTest() {
        Map<String, Object> payload = new HashMap<>();
        payload.put("temperature", 25.5);

        Message message = new Message(payload);

        assertDoesNotThrow(() -> printNode.process(message));
    }

    @Test
    @DisplayName("Node 인터페이스 구현")
    void implementsNodeTest() {
        assertTrue(printNode instanceof Node);

        // Node 타입 변수에 대입된 PrintNode 객체는 널이면 안 됨
        Node node = printNode;
        assertNotNull(node);
    }

    @Test
    @DisplayName("inputPort 조회")
    void inputPortViewTest() {
        InputPort inputPort = this.printNode.getInputPort("in");

        assertNotNull(inputPort);
        assertEquals("in", inputPort.getName());
    }

//    @Test
//    @DisplayName("InputPort를 통한 수신")
//    void receiveWithInputPortTest() {
//        // InputPort의 receive()를 호출하면 process()가 실행됨
//        AtomicBoolean processCalled = new AtomicBoolean(false);
//
//        PrintNode spyPrinter = new PrintNode("spy-printer") {
//            @Override
//            public void process(Message message) {
//                processCalled.set(true);
//            }
//        };
//
//        Message message = new Message(new HashMap<>(Map.of("data", "hello")));
//
//        // 포트를 통해 메시지 주입
//        spyPrinter.getInputPort().receive(message);
//
//        // 노드의 process가 실행되었는지
//        assertTrue(processCalled.get());
//    }

    @Test
    @DisplayName("포트 구성 확인")
    void portComposeTest() {
        assertNotNull(this.printNode.getInputPort("in"));
        assertEquals("in", this.printNode.getInputPort("in").getName());
    }

    @Test
    @DisplayName("process 정상 동작")
    void processActionTest() {
        assertDoesNotThrow(() -> this.printNode.process(new Message(new HashMap<>(Map.of("test", "hello")))));
    }

    @Test
    @DisplayName("AbstractNode 상속 확인")
    void extendsAbstractNodeTest() {
        assertTrue(this.printNode instanceof AbstractNode);
    }
}