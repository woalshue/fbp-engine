package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

class LogNodeTest {

    private LogNode logNode;
    private LocalConnection outConn;

    @BeforeEach
    void setUp() {
        this.logNode = new LogNode("testId");
        this.outConn = new LocalConnection("testConn");

        // ? -> logNode -> outConn
        this.logNode.getOutputPort("out").connect(outConn);
    }

    @Test
    @DisplayName("메시지 통과 전달")
    void messageDeliverTest() {
        // 수신한 메시지가 그대로 OutputPort로 전달됨 (내용 동일)
        assertEquals(0, this.outConn.getBufferSize());

        Message msg = new Message(new HashMap<>(Map.of("temperature", 25.5)));
        this.logNode.process(msg);

        assertEquals(1, this.outConn.getBufferSize());

        Message receive = this.outConn.poll();
        assertNotNull(receive);
        assertEquals(msg, receive);
        assertEquals(25.5, receive.get("temperature"));
    }

    @Test
    @DisplayName("중간 삽입 가능")
    void middleInsertTest() {
        // A -> LogNode -> B 연결해서 A가 보낸 메시지를 B가 수신
        // (A)직접주입 -> conn1 -> LogNode -> conn2 -> (B)PrintNode
        LogNode middleLogNode = new LogNode("logNode");
        PrintNode printNode = new PrintNode("printNode");

        LocalConnection conn2 = new LocalConnection("conn2");

        middleLogNode.getOutputPort("out").connect(conn2);
        conn2.setTarget(printNode.getInputPort("in"));

        Message msg = new Message(new HashMap<>(Map.of("temperature", 25.5)));

        // A가 메시지 보낸 상황
        // LogNode가 메시지 받아서 출력하고 out으로 던져야 함
        middleLogNode.process(msg);

        // LogNode가 send("out", msg)를 호출 제대로 했으면 conn2 버퍼에 쌓여있어야 함
        assertEquals(1, conn2.getBufferSize());

        // PrintNode가 받을 메시지 내용 검증
        Message receive = conn2.poll();
        assertNotNull(receive);
        assertEquals(25.5, receive.get("temperature"));
        assertEquals(msg, receive);
    }
}
