package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HumiditySensorNodeTest {

    private HumiditySensorNode humSensor;
    private LocalConnection connection;

    @BeforeEach
    void setUp() {
        this.humSensor = new HumiditySensorNode("humSensor", 30.0, 90.0); // 범위 30 - 90
        this.connection = new LocalConnection("test-out");

        this.humSensor.getOutputPort("out").connect(this.connection);
    }

    /*
2 	필수 키 포함 	출력 메시지에 "sensorId", "humidity", "unit" 키가 존재
3 	sensorId 일치 	메시지의 "sensorId"가 노드 ID와 일치
4 	트리거마다 생성 	트리거 메시지를 3번 보내면 3개의 출력 메시지 생성
     */

    @Test
    @DisplayName("습도 범위 확인")
    void humidityRangeTest() {

        // 어떤 메시지든 상관없이 트리거 역할만 함
        this.humSensor.process(new Message(new HashMap<>(Map.of())));

        Message resultMsg = this.connection.poll();

        double humidity = (double) resultMsg.get("humidity");

        assertTrue(humidity >= 30.0 && humidity <= 90.0);
    }

    @Test
    @DisplayName("필수 키 포함")
    void requireKeyTest() {
        this.humSensor.process(new Message(new HashMap<>(Map.of())));

        Message result = this.connection.poll();

        assertNotNull(result);

        assertTrue(result.hasKey("sensorId"));
        assertTrue(result.hasKey("humidity"));
        assertTrue(result.hasKey("unit"));
        assertTrue(result.hasKey("timestamp"));
    }

    @Test
    @DisplayName("sensorId 일치")
    void correctSensorIdTest() {
        this.humSensor.process(new Message(new HashMap<>(Map.of())));

        Message result = this.connection.poll();

        assertEquals("humSensor", result.get("sensorId"));
    }

    @Test
    @DisplayName("트리거마다 생성")
    void createEachTriggerTest() {
        // 3번의 process 호출 (trigger 입력 포트로 메시지 들어오는 상황)
        this.humSensor.process(new Message(Map.of()));
        this.humSensor.process(new Message(Map.of()));
        this.humSensor.process(new Message(Map.of()));

        assertEquals(3, this.connection.getBufferSize());

        // poll을 통해 3개가 정상적으로 생성되어 쌓였는지 확인
        assertNotNull(this.connection.poll());
        assertNotNull(this.connection.poll());
        assertNotNull(this.connection.poll());
    }
}
