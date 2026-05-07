package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;

class TemperatureSensorNodeTest {

    private TemperatureSensorNode tempSensor;
    private LocalConnection mockConn;

    @BeforeEach
    void setup() {
        this.tempSensor = new TemperatureSensorNode("tempSensor", 20, 50);
        this.mockConn = mock(LocalConnection.class);

        this.tempSensor.getOutputPort("out").connect(this.mockConn);
    }

    @Test
    @DisplayName("온도 범위 확인")
    void rangeTest() {
        this.tempSensor.process(new Message(new HashMap<>(Map.of())));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(this.mockConn).deliver(captor.capture());

        double temp = captor.getValue().get("temperature");

        assertTrue(temp >= 20 && temp <= 50);
    }

    @Test
    @DisplayName("필수 키 포함")
    void requireKeyTest() {
        this.tempSensor.process(new Message(new HashMap<>(Map.of())));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(this.mockConn).deliver(captor.capture());

        Message receive = captor.getValue();

        assertNotNull(receive.get("sensorId"));
        assertNotNull(receive.get("temperature"));
        assertNotNull(receive.get("unit"));
        assertNotNull(receive.get("timestamp"));
    }

    @Test
    @DisplayName("sensorId 일치")
    void correctSensorIdTest() {

        this.tempSensor.process(new Message(new HashMap<>(Map.of())));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(this.mockConn).deliver(captor.capture());

        Message receive = captor.getValue();

        assertEquals("tempSensor", receive.get("sensorId"));
    }

    @Test
    @DisplayName("트리거마다 생성")
    void createEachTriggerTest() {

        Message triggerMsg = new Message(new HashMap<>(Map.of()));

        this.tempSensor.process(triggerMsg);
        this.tempSensor.process(triggerMsg);
        this.tempSensor.process(triggerMsg);

        verify(this.mockConn, times(3)).deliver(any(Message.class));
    }
}
