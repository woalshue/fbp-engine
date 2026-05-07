package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Map;

class DelayNodeTest {

    private DelayNode delayNode;
    private LocalConnection mockConn;

    @BeforeEach
    void setUp() {
        this.delayNode = new DelayNode("delayNode", 500); // 0.5초 지연
        this.mockConn = mock(LocalConnection.class);

        this.delayNode.getOutputPort("out").connect(this.mockConn);
    }

    /*
    지연 후 전달 	메시지가 지정된 지연 시간 이후에 OutputPort로 전달됨 (시간 측정)
2 	메시지 내용 보존 	지연 후에도 메시지 내용이 동일함
     */

    @Test
    @DisplayName("지연 후 전달")
    void deliverAfterDelayTest() {
        Message msg = new Message(Map.of("data", "slow-mo"));

        long startTime = System.currentTimeMillis();

        this.delayNode.process(msg);

        long endTime = System.currentTimeMillis();

        long duration = endTime - startTime;

        assertTrue(duration >= 500);
        assertTrue(duration < 600); // 지연 시간이 너무 초과된 경우 (오차범위 100 초과)

        verify(this.mockConn, times(1)).deliver(msg);
    }

    @Test
    @DisplayName("메시지 내용 보존")
    void keepMessageContentTest() {
        Message msg = new Message(Map.of("data", "keep"));

        this.delayNode.process(msg);

        verify(mockConn).deliver(argThat(sentMsg ->
                sentMsg.get("data").equals("keep")
        ));
    }
}
