package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;

class GeneratorNodeTest {

    private GeneratorNode generatorNode;
    private LocalConnection mockConnection;

    @BeforeEach
    void setUp() {
        this.generatorNode = new GeneratorNode("test-genNode");
        this.mockConnection = mock(LocalConnection.class); // 커넥션을 모킹해서 내부에서 블로킹 되는 로직 피하기

        this.generatorNode.getOutputPort("out").connect(this.mockConnection);

    }

    @Test
    @DisplayName("generate 메시지 생성")
    void generateTest() {

        this.generatorNode.generate("temp", 25.5);

        verify(this.mockConnection, times(1)).deliver(any(Message.class));
    }

    @Test
    @DisplayName("메시지 내용 확인")
    void checkMessageTest() {

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);

        this.generatorNode.generate("temp", 25.5);

        verify(this.mockConnection).deliver(captor.capture());

        Message sentMsg = captor.getValue();

        assertNotNull(sentMsg);
        assertEquals(25.5, sentMsg.get("temp"));
    }

    @Test
    @DisplayName("OutputPort 조회")
    void getOutputPortTest() {
        assertNotNull(this.generatorNode.getOutputPort("out"));
    }

    @Test
    @DisplayName("다수 generate 호출")
    void multipleGenerateCallTest() {

        this.generatorNode.generate("seq", 1);
        this.generatorNode.generate("seq", 2);
        this.generatorNode.generate("seq", 3);

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);

        // 총 3번의 호출이 있었는지 검증하고 데이터를 모두 캡처
        verify(this.mockConnection, times(3)).deliver(captor.capture());

        List<Message> capturedMessages = captor.getAllValues();
        assertEquals(3, capturedMessages.size());

        // 순서대로 값 검증
        assertEquals(1, (Integer) capturedMessages.get(0).get("seq"));
        assertEquals(2, (Integer) capturedMessages.get(1).get("seq"));
        assertEquals(3, (Integer) capturedMessages.get(2).get("seq"));
    }
}
