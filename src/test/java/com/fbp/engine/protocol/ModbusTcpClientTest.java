package com.fbp.engine.protocol;

import org.junit.jupiter.api.*;

import java.io.*;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModbusTcpClientTest {

    // 유닛 테스트 필드
    private ModbusTcpClient client;
    private Socket mockSocket;
    private ByteArrayOutputStream capturedOutput; // 클라가 보내는 바이트 캡쳐
    private DataInputStream fakeInput; // 클라에게 줄 가짜 응답

    // 통합 테스트 필드
    private ModbusTcpSimulator simulator;

    @BeforeEach
    void setUp() throws Exception {

        // 유닛 테스트 셋업
        this.client = new ModbusTcpClient("localhost", 5020);

        this.mockSocket = mock(Socket.class);
        this.capturedOutput = new ByteArrayOutputStream();

        when(this.mockSocket.isConnected()).thenReturn(true);
        when(this.mockSocket.isClosed()).thenReturn(false);
        when(this.mockSocket.getOutputStream()).thenReturn(this.capturedOutput);

        // 통합 테스트 셋업
        this.simulator = new ModbusTcpSimulator(5021, 20); // 20개 레지스터
        this.simulator.start();
        Thread.sleep(100); // 시뮬레이터 시작 대기
    }

    @AfterEach
    void tearDown() {

        this.simulator.stop();
    }

    // ============================ 단위 테스트 ======================================

    @Test
    @DisplayName("FC 03 요청 프레임 조립")
    void fc03RequestFrameTest() throws Exception {

        // readHoldingRegisters()가 생성하는 바이트 배열이 MODBUS 사양과 일치 (unitId, startAddress, quantity가 올바른 위치에 올바른 값)

        // FC03 정상 응답 조립 (unitId = 1, quantity = 3 -> byteCount = 6, 레지스터 3개)
        ByteArrayOutputStream responseBytes = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(responseBytes);

        dos.writeShort(1);    // Transaction ID
        dos.writeShort(0);    // Protocol ID
        dos.writeShort(9);    // Length = unitId(1) + FC(1) + byteCount(1) + data(6)
        dos.writeByte(1);     // Unit ID
        dos.writeByte(0x03);  // FC
        dos.writeByte(6);     // Byte Count
        dos.writeShort(250);  // Register 0
        dos.writeShort(600);  // Register 1
        dos.writeShort(1);    // Register 2

        this.fakeInput = new DataInputStream(new ByteArrayInputStream(responseBytes.toByteArray()));
        when(this.mockSocket.getInputStream()).thenReturn(this.fakeInput);

        this.injectMockSocket(this.client, this.mockSocket);

        this.client.readHoldingRegisters(1, 0, 3);

        // 전송된 프레임 검증
        byte[] frame = this.capturedOutput.toByteArray();
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(frame));

        assertEquals(1, dis.readUnsignedShort(), "Transaction ID = 1");
        assertEquals(0, dis.readUnsignedShort(), "Protocol ID = 0x0000");
        assertEquals(6, dis.readUnsignedShort(), "Length = 6");
        assertEquals(1, dis.readUnsignedByte(), "Unit ID = 1");
        assertEquals(0x03, dis.readUnsignedByte(), "FC = 0x03");
        assertEquals(0, dis.readUnsignedShort(), "Start Address = 0");
        assertEquals(3, dis.readUnsignedShort(), "Quantity = 3");
    }

    @Test
    @DisplayName("FC 06 요청 프레임 조립")
    void fc06RequestFrameTest() throws Exception {

        // writeSingleRegister()가 생성하는 바이트 배열이 MODBUS 사양과 일치

        // FC06 에코백 응답 조립
        ByteArrayOutputStream responseBytes = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(responseBytes);

        dos.writeShort(1);    // Transaction ID
        dos.writeShort(0);    // Protocol ID
        dos.writeShort(6);    // Length
        dos.writeByte(1);     // Unit ID
        dos.writeByte(0x06);  // FC
        dos.writeShort(2);    // Echo Address
        dos.writeShort(100);  // Echo Value

        this.fakeInput = new DataInputStream(new ByteArrayInputStream(responseBytes.toByteArray()));
        when(this.mockSocket.getInputStream()).thenReturn(this.fakeInput);

        this.injectMockSocket(this.client, this.mockSocket);

        this.client.writeSingleRegister(1, 2, 100);

        // 전송된 프레임 검증
        byte[] frame = capturedOutput.toByteArray();
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(frame));

        assertEquals(1, dis.readUnsignedShort(), "Transaction ID = 1");
        assertEquals(0, dis.readUnsignedShort(), "Protocol ID = 0x0000");
        assertEquals(6, dis.readUnsignedShort(), "Length = 6");
        assertEquals(1, dis.readUnsignedByte(), "Unit ID = 1");
        assertEquals(0x06, dis.readUnsignedByte(), "FC = 0x06");
        assertEquals(2, dis.readUnsignedShort(), "Register Address = 2");
        assertEquals(100, dis.readUnsignedShort(), "Value = 100");
    }

    @Test
    @DisplayName("MBAP 헤더 구조")
    void mbapHeaderStructureTest() throws Exception {

        // Transaction ID, Protocol ID(0x0000), Length, Unit ID가 올바르게 조립됨

        // FC03 응답
        ByteArrayOutputStream responseBytes = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(responseBytes);
        dos.writeShort(1);
        dos.writeShort(0);
        dos.writeShort(5); // Length = unitId(1) + FC(1) + byteCount(1) + data(2)
        dos.writeByte(1);
        dos.writeByte(0x03);
        dos.writeByte(2); // Byte Count = 1개 레지스터
        dos.writeShort(250);

        fakeInput = new DataInputStream(new ByteArrayInputStream(responseBytes.toByteArray()));
        when(mockSocket.getInputStream()).thenReturn(fakeInput);

        injectMockSocket(client, mockSocket);

        client.readHoldingRegisters(1, 0, 1);

        byte[] frame = capturedOutput.toByteArray();
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(frame));

        dis.readUnsignedShort(); // Transaction ID (값은 4번 테스트에서 검증함)
        assertEquals(0, dis.readUnsignedShort(), "Protocol ID는 항상 0x0000");
        assertEquals(6, dis.readUnsignedShort(), "Length = unitId(1) + PDU(5)");
        assertEquals(1, dis.readUnsignedByte(), "Unit ID = 1");
    }

    @Test
    @DisplayName("Transaction ID 증가")
    void transactionIdIncreaseTest() throws Exception {

        // 연속 요청 시 Transaction ID가 1씩 증가

        // 두 번의 FC03 응답
        ByteArrayOutputStream responseBytes = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(responseBytes);

        // 첫 번째 응답 (transactionId=1)
        dos.writeShort(1);
        dos.writeShort(0);
        dos.writeShort(5);
        dos.writeByte(1);
        dos.writeByte(0x03);
        dos.writeByte(2);
        dos.writeShort(100);

        // 두 번째 응답 (transactionId=2)
        dos.writeShort(2);
        dos.writeShort(0);
        dos.writeShort(5);
        dos.writeByte(1);
        dos.writeByte(0x03);
        dos.writeByte(2);
        dos.writeShort(200);

        fakeInput = new DataInputStream(new ByteArrayInputStream(responseBytes.toByteArray()));
        when(mockSocket.getInputStream()).thenReturn(fakeInput);

        injectMockSocket(client, mockSocket);

        client.readHoldingRegisters(1, 0, 1);
        client.readHoldingRegisters(1, 0, 1);

        byte[] frame = capturedOutput.toByteArray();
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(frame));

        // 첫 번째 요청 프레임
        assertEquals(1, dis.readUnsignedShort(), "첫 번째 Transaction ID = 1");
        dis.skipBytes(10); // Protocol ID + Length + UnitID + FC + startAddr + quantity

        // 두 번째 요청 프레임
        assertEquals(2, dis.readUnsignedShort(), "두 번째 Transaction ID = 2");
    }

    @Test
    @DisplayName("초기 상태 - 생성 직후 isConnected가 false")
    void initStateTest() {

        assertFalse(this.client.isConnected());
    }

    // 리플렉션으로 MockSocket 주입
    private void injectMockSocket(ModbusTcpClient client, Socket socket) throws Exception {
        var socketField = ModbusTcpClient.class.getDeclaredField("socket");
        var outField = ModbusTcpClient.class.getDeclaredField("out");
        var inField = ModbusTcpClient.class.getDeclaredField("in");

        socketField.setAccessible(true);
        outField.setAccessible(true);
        inField.setAccessible(true);

        socketField.set(client, mockSocket);
        outField.set(client, new DataOutputStream(this.capturedOutput));
        inField.set(client, new DataInputStream(this.mockSocket.getInputStream()));
    }

    // ============================ 통합 테스트 ======================================

    @Test
    @Tag("integration")
    @DisplayName("연결 / 해제")
    void connectionLifecycleTest() throws Exception {

        // connect() 후 isConnected() true, disconnect() 후 false

        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);

        assertFalse(integClient.isConnected());

        integClient.connect();
        assertTrue(integClient.isConnected());

        integClient.disconnect();
        assertFalse(integClient.isConnected());
    }

    @Test
    @Tag("integration")
    @DisplayName("Holding Register 읽기")
    void readHoldingRegisterTest() throws Exception {

        // 시뮬레이터에 설정한 값과 readHoldingRegisters() 반환값이 일치
        this.simulator.setRegister(0, 250);

        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        int[] result = integClient.readHoldingRegisters(1, 0, 1);

        assertEquals(1, result.length);
        assertEquals(250, result[0]);

        integClient.disconnect();
    }

    @Test
    @Tag("integration")
    @DisplayName("다수 레지스터 읽기")
    void readMultipleRegistersTest() throws Exception {

        // 5개 레지스터를 한 번에 읽어 배열 크기와 값이 모두 일치
        this.simulator.setRegister(0, 100);
        this.simulator.setRegister(1, 200);
        this.simulator.setRegister(2, 300);
        this.simulator.setRegister(3, 400);
        this.simulator.setRegister(4, 500);

        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        int[] result = integClient.readHoldingRegisters(1, 0, 5);

        assertEquals(5, result.length);
        assertEquals(100, result[0]);
        assertEquals(200, result[1]);
        assertEquals(300, result[2]);
        assertEquals(400, result[3]);
        assertEquals(500, result[4]);

        integClient.disconnect();
    }

    @Test
    @Tag("integration")
    @DisplayName("Single Register 쓰기")
    void writeSingleRegisterTest() throws Exception {

        // writeSingleRegister() 후 시뮬레이터의 getRegister()로 값 변경 확인

        this.simulator.setRegister(5, 0);

        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        integClient.writeSingleRegister(1, 5, 999);

        assertEquals(999, this.simulator.getRegister(5));

        integClient.disconnect();
    }

    @Test
    @Tag("integration")
    @DisplayName("쓰기 후 읽기")
    void readAfterWriteTest() throws Exception {

        // 쓰기 → 읽기 순서로 값이 일관되게 반영됨
        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        integClient.writeSingleRegister(1, 3, 777);
        int[] result = integClient.readHoldingRegisters(1, 3, 1);

        assertEquals(777, result[0]);

        integClient.disconnect();
    }

    @Test
    @Tag("integration")
    @DisplayName("에러 응답 처리")
    void errorResponseProcessTest() throws Exception {

        // 존재하지 않는 주소를 읽으면 ModbusException 발생, exceptionCode가 ILLEGAL_DATA_ADDRESS
        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        // 시뮬레이터 레지스터는 100개 (0 ~ 99), 200번 주소는 범위 초과
        ModbusException e = assertThrows(ModbusException.class,
                () -> integClient.readHoldingRegisters(1, 200, 1));

        assertEquals(ModbusException.ILLEGAL_DATA_ADDRESS, e.getExceptionCode());

        integClient.disconnect();
    }

    @Test
    @Tag("integration")
    @DisplayName("소켓 타임아웃")
    void socketTimeoutTest() throws Exception {

        // 시뮬레이터를 중지한 상태에서 요청 시 SocketTimeoutException 또는 IOException 발생
        ModbusTcpClient integClient = new ModbusTcpClient("localhost", 5021);
        integClient.connect();

        this.simulator.stop(); // 시뮬 중지
        Thread.sleep(100);

        assertThrows(IOException.class,
                () -> integClient.readHoldingRegisters(1, 0, 1));
    }
}