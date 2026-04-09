package com.fbp.engine.node;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.OutputPort;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.Mockito.*;

class MergeNodeTest {

    private MergeNode mergeNode;
    private Connection mockConn;

    @BeforeEach
    void setUp() {

        this.mergeNode = new MergeNode("test-merger");
        this.mockConn = mock(Connection.class);

        this.mergeNode.getOutputPort("out").connect(this.mockConn);
    }

    @Test
    @DisplayName("양쪽 입력 수신")
    void eachReceiveInputTest() {

        // in-1과 in-2 양쪽에서 메시지를 수신할 수 있음

        // 데이터
        Message msg1 = new Message(new HashMap<>(Map.of("id", "jaemin")));
        Message msg2 = new Message(new HashMap<>(Map.of("score", 100)));

        // 양쪽 포트로 메시지 투입
        this.mergeNode.getInputPort("in-1").receive(msg1);
        this.mergeNode.getInputPort("in-2").receive(msg2);

        // mockConn의 deliver()가 정확히 1번 호출됐는지 확인
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(this.mockConn, times(1)).deliver(captor.capture());
    }

    @Test
    @DisplayName("합쳐진 메시지 출력")
    void mergedMessagePrintTest() {

        // 데이터
        Message msg1 = new Message(new HashMap<>(Map.of("id", "jaemin")));
        Message msg2 = new Message(new HashMap<>(Map.of("score", 100)));

        // 양쪽 포트로 메시지 투입
        this.mergeNode.getInputPort("in-1").receive(msg1);
        this.mergeNode.getInputPort("in-2").receive(msg2);

        // mockConn의 deliver()가 정확히 1번 호출됐는지 확인
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(this.mockConn, times(1)).deliver(captor.capture());

        // 머지 된 내용물 검증
        Message result = captor.getValue();
        assertEquals("jaemin", result.get("id"));
        assertEquals(100, (Integer) result.get("score"));

        // 전송 후 pending 초기화 확인 (한 번 더 보내서 대기하는지)
        this.mergeNode.getInputPort("in-1").receive(msg1);
        verify(this.mockConn, times(1)).deliver(any(Message.class)); // 여전히 추가 호출 없어야 함
    }

    @Test
    @DisplayName("한쪽만 도착 시 대기")
    void waitWhenArriveJustOneTest() {

        // 한쪽 입력만 도착하면 출력이 즉시 발생하지 않음 (매칭 대기)

        // in-1 에만 메시지 전달
        Message msg1 = new Message(new HashMap<>(Map.of("data", "A")));
        this.mergeNode.getInputPort("in-1").receive(msg1);

        // 아직 in-2 안 왔으니 deliver 호출되면 안 됨
        verify(this.mockConn, never()).deliver(any(Message.class));
    }

    @Test
    @DisplayName("포트 구성 확인")
    void portConfigurationTest() {

        // getInputPort("in-1"), getInputPort("in-2"), getOutputPort("out")이 모두 null이 아님

        assertNotNull(this.mergeNode.getInputPort("in-1"));
        assertNotNull(this.mergeNode.getInputPort("in-2"));
        assertNotNull(this.mergeNode.getOutputPort("out"));
    }
}
