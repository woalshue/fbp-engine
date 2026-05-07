package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransformNodeTest {

    private TransformNode transformNode;
    private LocalConnection connection;

    @BeforeEach
    void setUp() {
        this.connection = new LocalConnection("test-out");
    }

    @Test
    @DisplayName("변환 정상 동작")
    void transformActionTest() {
        // value에 10 더해서 리턴하는 변환 노드
        this.transformNode = new TransformNode("transformer", msg -> {
            int val = (int) msg.get("value");
            return msg.withEntry("value", val + 10);
        });

        this.transformNode.getOutputPort("out").connect(this.connection);

        Message inputMessage = new Message(new HashMap<>(Map.of("value", 100)));

        this.transformNode.process(inputMessage);

        Message outputMessage = this.connection.poll();

        assertNotNull(outputMessage);
        assertEquals(110, (Integer) outputMessage.get("value"));
    }

    @Test
    @DisplayName("null 반환 시 미전달")
    void noDeliverWhenReturnNullTest() {

        // 무조건 널 반환하는 변환 노드
        TransformNode transformNodeNull = new TransformNode("noDeliver", msg -> null);

        LocalConnection mockConnection = mock(LocalConnection.class);
        transformNodeNull.getOutputPort("out").connect(mockConnection);

        Message inputMessage = new Message(new HashMap<>(Map.of("value", 100)));

        transformNodeNull.process(inputMessage);

        // Mock의 deliver 메서드가 호출된 적 없어야 함
        verify(mockConnection, never()).deliver(any(Message.class));
    }

    @Test
    @DisplayName("원본 메시지 불변")
    void originMessageImmutabilityTest() {

        // 새 메시지 생성해서 반환하는 변환 노드
        this.transformNode = new TransformNode("immutability-tester", msg -> {
            return msg.withEntry("newKey", "newValue");
        });
        transformNode.getOutputPort("out").connect(this.connection);

        Map<String, Object> originalPayload = Map.of("oldKey", "oldValue");
        Message inputMsg = new Message(originalPayload);

        // When
        transformNode.onProcess(inputMsg);

        // Then
        // 원본 메시지에 새로운 키가 추가되지 않았는지 확인
        assertFalse(inputMsg.hasKey("newKey"));
        assertEquals("oldValue", inputMsg.get("oldKey"));

        // 출력된 메시지는 새 키를 가지고 있는지 확인
        Message outputMsg = this.connection.poll();
        assertTrue(outputMsg.hasKey("newKey"));
    }
}
