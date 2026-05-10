package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AbstractNodeTest {

    private TestNode testNode;

    // 테스트를 위한 하위 클래스
    private static class TestNode extends AbstractNode {
        boolean onProcessCalled = false;

        public TestNode(String id) {
            super(id);
        }

        @Override
        protected void onProcess(Message message) {
            this.onProcessCalled = true;
        }

        // 테스트를 위해 protected 메서드 노출
        public void addInputPortExpose(String name) {
            super.addInputPort(name);
        }

        public void addOutputPortExpose(String name) {
            super.addOutputPort(name);
        }

        public void sendExpose(String portName, Message message) {
            super.send(portName, message);
        }
    }

    @BeforeEach
    void setUp() {
        this.testNode = new TestNode("test-id");
    }

    @Test
    @DisplayName("getId 반환")
    void getIdTest() {
        assertEquals("test-id", this.testNode.getId());
    }

    @Test
    @DisplayName("addInputPort 등록")
    void addInputPortTest() {
        this.testNode.addInputPortExpose("test-in");
        assertNotNull(this.testNode.getInputPort("test-in")); // 등록된 입력 포트는 널이 아니어야 함
    }

    @Test
    @DisplayName("addOutputPort 등록")
    void addOutputPortTest() {
        this.testNode.addOutputPortExpose("test-out");
        assertNotNull(this.testNode.getOutputPort("test-out"));
    }

    @Test
    @DisplayName("미등록 포트 조회")
    void unAddedPortViewTest() {
        assertNull(this.testNode.getInputPort("없는포트"));
        assertNull(this.testNode.getOutputPort("없는포트"));
    }

    @Test
    @DisplayName("process -> onProcess 호출")
    void processOnProcessCallTest() {
        // process() 호출 시 하위 클래스의 onProcess()가 실행됨 (간단한 테스트용 하위 클래스 작성)
        assertFalse(this.testNode.onProcessCalled);

        this.testNode.process(new Message(new HashMap<>(Map.of("test", "hello"))));

        assertTrue(this.testNode.onProcessCalled);
    }

    @Test
    @DisplayName("send로 메시지 전달")
    void sendTest() {
        // OutputPort에 Connection을 연결 후 send()하면 상대측에서 수신

        // 출력 포트 추가
        this.testNode.addOutputPortExpose("out");

        // 커넥션 생성
        LocalConnection connection = new LocalConnection("testConnection");

        // out 출력 포트 가져와서 커넥션과 연결
        this.testNode.getOutputPort("out").connect(connection);

        Message message = new Message(new HashMap<>(Map.of("value", 100)));
        this.testNode.sendExpose("out", message);

        Message received = connection.poll();
        assertNotNull(received);
        assertEquals(100, (Integer) received.get("value"));
    }
}
