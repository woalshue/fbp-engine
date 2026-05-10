package com.fbp.engine.protocol;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.*;

class ModbusTcpSimulatorTest {

    private static final int TEST_PORT = 5025;
    private ModbusTcpSimulator simulator;

    @BeforeEach
    void setUp() {
        // 테스트마다 10개 레지스터 시뮬 생성
        this.simulator = new ModbusTcpSimulator(TEST_PORT, 10);
    }

    @AfterEach
    void tearDown() {
        this.simulator.stop();
    }

    @Test
    @DisplayName("시작/종료")
    void startAndStopTest() throws Exception {

        // start() 후 포트가 열리고, stop() 후 닫힘
        this.simulator.start();

        // 포트 열려있는지 소켓 연결로 확인
        try (Socket socket = new Socket("localhost", TEST_PORT)) {
            assertTrue(socket.isConnected());
        }

        this.simulator.stop();

        // 포트 닫혔는지 확인
        assertThrows(IOException.class, () -> {
            new Socket("localhost", TEST_PORT);
        });
    }

    @Test
    @DisplayName("레지스터 초기값")
    void registerInitValueTest() {

        // setRegister() 후 getRegister()로 설정 값 확인
        this.simulator.setRegister(5, 1234);
        assertEquals(1234, this.simulator.getRegister(5));
    }

    @Test
    @DisplayName("FC 03 응답 / FC 06 응답")
    void fc03ResponseTest() throws Exception {

        // ModbusTcpClient로 읽기 요청 시 설정된 레지스터 값이 응답됨
        // ModbusTcpClient로 쓰기 요청 시 레지스터 값이 변경되고 에코백 응답
        this.simulator.start();

        ModbusTcpClient client = new ModbusTcpClient("localhost", TEST_PORT);
        client.connect();

        // FC 06 쓰기 검증
        client.writeSingleRegister(1, 0, 777); // 0번 주소에 777 쓰기
        assertEquals(777, this.simulator.getRegister(0));

        // FC 03 읽기 검증
        int[] result = client.readHoldingRegisters(1, 0, 1); // 0번 주소부터 1개 읽기
        assertEquals(777, result[0]);

        client.disconnect();
    }

    @Test
    @DisplayName("잘못된 주소 에러")
    void wrongAddressErrorTest() throws Exception {

        // 범위를 벗어난 주소 요청 시 Exception Code 0x02 에러 응답
        this.simulator.start();

        ModbusTcpClient client = new ModbusTcpClient("localhost", TEST_PORT);
        client.connect();

        // 시뮬 범위 (registerCount = 10개) 벗어나는 15번 주소 요청
        ModbusException e = assertThrows(ModbusException.class, () -> {
            client.readHoldingRegisters(1, 15, 1); // 15번 주소부터 1개 읽어라
        });

        assertEquals(0x02, e.getExceptionCode());

        client.disconnect();
    }

    @Test
    @DisplayName("다중 클라이언트")
    void multipleClientTest() throws Exception {

        // 2개 클라이언트가 동시 접속하여 독립적으로 요청/응답 가능
        this.simulator.start();
        this.simulator.setRegister(0, 100);

        ModbusTcpClient client1 = new ModbusTcpClient("localhost", TEST_PORT);
        ModbusTcpClient client2 = new ModbusTcpClient("localhost", TEST_PORT);

        client1.connect();
        client2.connect();

        int[] result1 = client1.readHoldingRegisters(1, 0, 1);
        int[] result2 = client2.readHoldingRegisters(1, 0, 1);

        assertEquals(100, result1[0]);
        assertEquals(100, result2[0]);

        client1.disconnect();
        client2.disconnect();
    }
}