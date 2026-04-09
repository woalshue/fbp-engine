package com.fbp.engine.node;

import static org.junit.jupiter.api.Assertions.*;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.AlertNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.mockito.Mockito.mock;

class AlertNodeTest {

    private AlertNode alertNode;

    @BeforeEach
    void setUp() {
        this.alertNode = new AlertNode("test-alert");
    }

    @Test
    @DisplayName("정상 처리")
    void normalProcessTest() {

        // sensorId와 temperature가 포함된 메시지 수신 시 예외 없이 동작

        // 온도
        Message tempMsg = new Message(new HashMap<>(Map.of(
                "sensorId", "SN-001",
                "temperature", 35.5,
                "unit", "°C",
                "timestamp", System.currentTimeMillis()
        )));

        // 습도
        Message humMsg = new Message(new HashMap<>(Map.of(
                "sensorId", "SN-002",
                "humidity", 85,
                "unit", "%",
                "timestamp", System.currentTimeMillis()
        )));

        assertDoesNotThrow(() -> this.alertNode.process(tempMsg));
        assertDoesNotThrow(() -> this.alertNode.process(humMsg));
    }

    @Test
    @DisplayName("키 누락 시 처리")
    void keyFailProcessTest() {

        // "temperature" 키가 없는 메시지 수신 시 예외가 발생하지 않음

        // sensorId는 있지만 temperature/humidity가 모두 없는 경우
        Message invalidMsg = new Message(Map.of(
                "sensorId", "SN-999",
                "unit", "??",
                "timestamp", System.currentTimeMillis()
        ));

        // if-else 로직에서 value가 null이 되어 무시되거나
        // "알 수 없는 데이터" 로그를 찍고 안전하게 종료되어야 함
        assertDoesNotThrow(() -> this.alertNode.process(invalidMsg));
    }
}
