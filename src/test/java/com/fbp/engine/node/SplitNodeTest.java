package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.Mockito.*;

class SplitNodeTest {

    private SplitNode splitNode;
    private LocalConnection matchConn;
    private LocalConnection mismatchConn;
    private final String KEY = "temp";
    private final double THRESHOLD = 30.0;

    @BeforeEach
    void setUp() {
        this.splitNode = new SplitNode("splitter", KEY, THRESHOLD);
        this.matchConn = mock(LocalConnection.class);
        this.mismatchConn = mock(LocalConnection.class);

        this.splitNode.getOutputPort("match").connect(this.matchConn);
        this.splitNode.getOutputPort("mismatch").connect(this.mismatchConn);
    }


    /*
    조건 만족 → match 포트 	threshold 이상인 메시지가 "match" OutputPort로 전달됨
2 	조건 미달 → mismatch 포트 	threshold 미만인 메시지가 "mismatch" OutputPort로 전달됨
3 	양쪽 동시 확인 	만족/미달 메시지를 각각 보내면 양쪽 포트에서 각각 수신됨
4 	경계값 처리 	threshold와 같은 값의 분기 방향 확인
     */

    @Test
    @DisplayName("조건 만족 -> match 포트")
    void conditionMatchTest() {
        Message msg = new Message(new HashMap<>(Map.of(KEY, 35.0)));

        this.splitNode.process(msg);

        verify(this.matchConn, times(1)).deliver(msg);
        verify(this.mismatchConn, never()).deliver(any());
    }

    @Test
    @DisplayName("조건 미달 -> mismatch 포트")
    void conditionMismatchTest() {
        Message msg = new Message(new HashMap<>(Map.of(KEY, 25.5)));

        this.splitNode.process(msg);

        verify(this.mismatchConn, times(1)).deliver(msg);
        verify(this.matchConn, never()).deliver(any());
    }

    @Test
    @DisplayName("양쪽 동시 확인")
    void sendToRespectivePortsTest() {
        Message highMsg = new Message(new HashMap<>(Map.of(KEY, 35.0)));
        Message lowMsg = new Message(new HashMap<>(Map.of(KEY, 25.5)));

        this.splitNode.process(highMsg);
        this.splitNode.process(lowMsg);

        verify(this.matchConn, times(1)).deliver(highMsg);
        verify(this.mismatchConn, times(1)).deliver(lowMsg);
    }

    @Test
    @DisplayName("경계값 처리")
    void boundaryValueTest() {
        Message msg = new Message(new HashMap<>(Map.of(KEY, 30.0)));

        this.splitNode.process(msg);

        verify(this.matchConn, times(1)).deliver(msg);
        verify(this.mismatchConn, never()).deliver(any());
    }
}
