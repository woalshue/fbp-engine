package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FilterNodeTest {

    private LocalConnection connection;
    private FilterNode filterNode;
    private final String targetKey = "temperature";
    private final double threshold = 30.0;

    @BeforeEach
    void setUp() {
        this.filterNode = new FilterNode("temp-filter", this.targetKey, this.threshold);

        this.connection = new LocalConnection("out-conn");

        this.filterNode.getOutputPort("out").connect(connection);
    }

    @Test
    @DisplayName("조건 만족 시 통과")
    void passWhenAboveThresholdTest() {

        Message message = new Message(new HashMap<>(Map.of(targetKey, 35.0)));

        this.filterNode.process(message);

        // 조건 만족하므로 출력 포트로 전달돼야함
        assertEquals(1, this.connection.getBufferSize());
    }

    @Test
    @DisplayName("조건 미달 시 차단")
    void blockWhenBelowThresholdTest() {

        Message message = new Message(new HashMap<>(Map.of(targetKey, 20.0)));

        this.filterNode.process(message);

        // 조건 미달이므로 출력 포트로 전달되면 안 됨
        assertEquals(0, this.connection.getBufferSize());
    }

    @Test
    @DisplayName("경계값 처리")
    void boundaryValueTest() {
        // threshold와 정확히 같은 값의 동작 확인 (이상 조건이므로 통과)
        Message message = new Message(new HashMap<>(Map.of(targetKey, 30.0)));

        this.filterNode.process(message);

        // 이상 조건이므로 출력 포트로 전달돼야함
        assertEquals(1, this.connection.getBufferSize());
    }

    @Test
    @DisplayName("키 없는 메시지")
    void noKeyMessageTest() {
        // 필터링 대상 키가 없는 메시지가 들어왔을 때 예외 없이 처리됨
        // 다른 키(humidity)만 있는 메시지 생성
        Message message = new Message(new HashMap<>(Map.of("humidity", 60.0)));

        assertDoesNotThrow(() -> this.filterNode.process(message)); // 예외 발생하면 안 됨 (그냥 return; 해서 무시하고 있음)
        assertEquals(0, this.connection.getBufferSize()); // 키가 없는 메시지는 출력 포트로 전달되면 안 됨
    }

    @Test
    @DisplayName("조건 만족 -> send 호출")
    void onConditionCallSendTest() {
        Message message = new Message(new HashMap<>(Map.of(targetKey, 35.0)));

        this.filterNode.process(message);

        assertEquals(1, this.connection.getBufferSize());

        Message receive = this.connection.poll();
        assertEquals(35.0, receive.get(targetKey));
    }

    @Test
    @DisplayName("조건 미달 -> 차단")
    void failConditionBlockingTest() {
        Message message = new Message(new HashMap<>(Map.of(targetKey, 20.0)));

        this.filterNode.process(message);

        assertEquals(0, this.connection.getBufferSize()); // 비어있어야 함
    }

    @Test
    @DisplayName("포트 구성 확인")
    void portComposeTest() {
        assertNotNull(this.filterNode.getInputPort("in"));
        assertNotNull(this.filterNode.getOutputPort("out"));
    }
}
