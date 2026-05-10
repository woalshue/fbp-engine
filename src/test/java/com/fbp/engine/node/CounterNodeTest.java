package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.mockito.Mockito.*;

class CounterNodeTest {

    private CounterNode counterNode;
    private LocalConnection mockConn;

    @BeforeEach
    void setUp() {
        this.counterNode = new CounterNode("counter");
        this.mockConn = mock(LocalConnection.class);

        this.counterNode.getOutputPort("out").connect(this.mockConn);
    }

    @Test
    @DisplayName("count 키 추가")
    void addCountKeyTest() {
        Message msg = new Message(Map.of("data", "hello"));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);

        this.counterNode.process(msg);

        verify(this.mockConn).deliver(captor.capture());

        Message sentMsg = captor.getValue();

        Assertions.assertEquals(1, (Integer) sentMsg.get("count"));
    }

    @Test
    @DisplayName("count 누적")
    void accumulateCountTest() {
        Message m1 = new Message(Map.of("id", "a"));
        Message m2 = new Message(Map.of("id", "b"));
        Message m3 = new Message(Map.of("id", "c"));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);

        counterNode.onProcess(m1);
        counterNode.onProcess(m2);
        counterNode.onProcess(m3);

        verify(this.mockConn, times(3)).deliver(captor.capture());

        Message lastMsg = captor.getAllValues().get(2); // 3번째

        Assertions.assertEquals(3, (Integer) lastMsg.get("count"));
    }

    @Test
    @DisplayName("원본 키 유지")
    void keepOriginKeyTest() {
        Message msg = new Message(Map.of("user", "jaemin", "role", "developer"));
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);

        this.counterNode.process(msg);

        verify(this.mockConn).deliver(captor.capture());

        Message sentMsg = captor.getValue();

        Assertions.assertEquals("jaemin", sentMsg.get("user"));
        Assertions.assertEquals("developer", sentMsg.get("role"));
        Assertions.assertEquals(1, (Integer) sentMsg.get("count"));
    }
}
