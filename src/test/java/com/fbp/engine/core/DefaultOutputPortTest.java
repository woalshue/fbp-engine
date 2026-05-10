package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DefaultOutputPortTest {

    private DefaultOutputPort defaultOutputPort;
    private Message message;

    @BeforeEach
    void setUp() {
        this.defaultOutputPort = new DefaultOutputPort("test-out");
        this.message = new Message(new HashMap<>(Map.of("value", 100)));
    }

    @Test
    @DisplayName("단일 Connection 전달")
    void singleConnectionSendTest() {

        // send() 하면 연결된 Connection에 메시지가 전달됨
        LocalConnection connection = new LocalConnection("test-conn");
        this.defaultOutputPort.connect(connection);

        this.defaultOutputPort.send(this.message);

        // connection의 target은 설정 안 했으니 널이므로 버퍼에 메시지가 1개 쌓여야 함
        assertEquals(1, connection.getBufferSize());
    }

    @Test
    @DisplayName("다중 Connection 전달 (1:N)")
    void multiConnectionSendTest() {

        // 2개의 Connection을 연결하고 send()하면 양쪽 모두 메시지를 수신
        LocalConnection conn1 = new LocalConnection("test-conn1");
        LocalConnection conn2 = new LocalConnection("test-conn2");

        this.defaultOutputPort.connect(conn1);
        this.defaultOutputPort.connect(conn2);

        this.defaultOutputPort.send(this.message);

        assertEquals(1, conn1.getBufferSize());
        assertEquals(1, conn2.getBufferSize());
    }

    @Test
    @DisplayName("Connection 미연결 시")
    void noConnectTest() {

        // connect()하지 않고 send()해도 예외가 발생하지 않음
        assertDoesNotThrow(() -> this.defaultOutputPort.send(this.message));
    }
}
