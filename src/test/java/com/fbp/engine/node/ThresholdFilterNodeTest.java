package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class ThresholdFilterNodeTest {

    private ThresholdFilterNode filter;
    private LocalConnection alertConn;
    private LocalConnection normalConn;

    @BeforeEach
    void setUp() {
        this.filter = new ThresholdFilterNode("test-filter", "temperature", 30.0);
        this.alertConn = mock(LocalConnection.class);
        this.normalConn = mock(LocalConnection.class);

        this.filter.getOutputPort("alert").connect(this.alertConn);
        this.filter.getOutputPort("normal").connect(this.normalConn);
    }

    @Test
    @DisplayName("초과 -> alert 포트")
    void alertTest() {

        Message message = new Message(new HashMap<>(Map.of("temperature", 30.1)));

        this.filter.process(message);

        verify(this.alertConn, times(1)).deliver(message);
        verify(this.normalConn, never()).deliver(any(Message.class));
    }

    @Test
    @DisplayName("이하 -> normal 포트")
    void normalTest() {

        Message message = new Message(new HashMap<>(Map.of("temperature", 29.9)));

        this.filter.process(message);

        verify(this.alertConn, never()).deliver(any(Message.class));
        verify(this.normalConn, times(1)).deliver(message);
    }

    @Test
    @DisplayName("경계값 (정확히 같은 값)")
    void boundaryValueTest() {

        // 임계값과 같은 분기 방향 확인 (초과 이므로 normal)
        Message message = new Message(new HashMap<>(Map.of("temperature", 30.0)));

        this.filter.process(message);

        verify(this.alertConn, never()).deliver(any(Message.class));
        verify(this.normalConn, times(1)).deliver(message);
    }

    @Test
    @DisplayName("키 없는 메시지")
    void noKeyMessageReceiveTest() {

        // 대상 필드가 없는 메시지 수신 시 예외 없이 처리
        Message message = new Message(new HashMap<>(Map.of("noKey", "hack")));

        // 예외 X
        assertDoesNotThrow(() -> {
            this.filter.process(message);
        });

        // 어느 포트로도 나가면 안 됨
        verify(this.alertConn, never()).deliver(any());
        verify(this.normalConn, never()).deliver(any());
    }

    @Test
    @DisplayName("양쪽 동시 검증")
    void eachConcurrentTest() {

        // alert와 normal 양쪽에 CollectorNode를 연결하여, 각각 올바른 메시지만 수신되는지 확인
        Message high = new Message(new HashMap<>(Map.of("temperature", 30.1)));

        this.filter.process(high);

        Message low = new Message(new HashMap<>(Map.of("temperature", 29.9)));

        this.filter.process(low);

        // 각각 한 번씩만 나가는지
        verify(alertConn, times(1)).deliver(high);
        verify(normalConn, times(1)).deliver(low);
    }
}