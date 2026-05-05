package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class DefaultInputPortTest {

    private String portName;
    private Message message;
    private AtomicBoolean processCalled;
    private DefaultInputPort inputPort;
    private Node mockNode;

    @BeforeEach
    void setUp() {
        this.portName = "test-in";
        this.message = new Message(new HashMap<>(Map.of("data", "hello")));
        this.processCalled = new AtomicBoolean(false);

        this.mockNode = new Node() {
            @Override
            public String getId() {
                return "mock-node";
            }

            @Override
            public void process(Message message) {
                processCalled.set(true); // 호출됨을 표시
            }

            @Override
            public void processWithException(Message message) throws Exception {
                processCalled.set(true);
            }

            @Override
            public void initialize() {

            }

            @Override
            public void shutdown() {

            }
        };


        this.inputPort = new DefaultInputPort(portName, this.mockNode);
    }

    @Test
    @DisplayName("receive 시 owner 호출")
    void callOwnerWhenReceiveTest() {

        // 포트가 메시지를 받으면 소속 노드의 process()가 실행됨
        this.inputPort.receive(this.message);

        assertTrue(this.processCalled.get()); // true로 바뀌어있어야 함
    }

    @Test
    @DisplayName("포트 이름 확인")
    void getNameTest() {
        assertEquals(this.portName, this.inputPort.getName());
    }
}
