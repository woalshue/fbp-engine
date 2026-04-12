package com.fbp.engine.protocol;

import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.util.Objects;

@Slf4j
public class ModbusTcpClient {

    private static final int PROTOCOL_ID = 0x0000;
    private static final int FC_READ_HOLDING_REGISTERS = 0x03;
    private static final int FC_WRITE_SINGLE_REGISTER = 0x06;
    private static final int TIMEOUT_MS = 3000;

    private Socket socket;
    private DataOutputStream out;
    private DataInputStream in;
    private int transactionId = 0; // 0부터 시작

    private final String host;
    private final int port;

    // 생성자 - 연결 대상 호스트와 포트를 저장 (생성자에서 연결 X)
    public ModbusTcpClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void connect() throws Exception {

        this.socket = new Socket(this.host, this.port); // TCP 연결
        this.socket.setSoTimeout(TIMEOUT_MS); // 3초 타임아웃
        this.out = new DataOutputStream(this.socket.getOutputStream());
        this.in = new DataInputStream(this.socket.getInputStream());
        log.info("[ModbusTcpClient] 연결 성공: {}:{}", this.host, this.port);
    }

    public void disconnect() throws Exception {

        if(Objects.nonNull(this.in)) {
            this.in.close();
        }

        if(Objects.nonNull(this.out)) {
            this.out.close();
        }

        if(Objects.nonNull(this.socket)) {
            this.socket.close();
        }

        log.info("[ModbusTcpClient] 연결 해제 완료");
    }

    public boolean isConnected() {
        return Objects.nonNull(this.socket) && this.socket.isConnected() && !this.socket.isClosed();
    }

    public int[] readHoldingRegisters(int unitId, int startAddress, int quantity) throws Exception {

        int currentTransactionId = ++this.transactionId;

        // ① FC 03 요청 프레임 조립 (MBAP 헤더 + PDU)
        // PDU = FC(1) + startAddress(2) + quantity(2) = 5바이트
        // Length 필드 = unitId(1) + PDU(5) = 6바이트
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        // MBAP 헤더
        dos.write(this.buildMbapHeader(currentTransactionId, 6, unitId));

        // PDU
        dos.writeByte(FC_READ_HOLDING_REGISTERS); // 0x03
        dos.writeShort(startAddress);
        dos.writeShort(quantity);

        // ② 소켓으로 전송
        byte[] frame = baos.toByteArray();
        this.out.write(frame);
        this.out.flush();
        log.debug("[ModbusTcpClient] FC03 요청 전송 : unitId = {}, startAddress = {}, quantiy = {}", unitId, startAddress, quantity);

        // ③ 응답 프레임 수신 및 파싱
        MbapHeader responseHeader = this.readMbapHeader();

        // Transaction ID 검증
        if(responseHeader.transactionId() != currentTransactionId) {
            throw new ModbusException(String.format("Transaction ID 불일치: 요청 = %d, 응답 = %d", currentTransactionId, responseHeader.transactionId()));
        }

        int responseFunctionCode = this.in.readUnsignedByte();

        // ④ 에러 응답이면 ModbusException 발생
        if((responseFunctionCode & 0x80) != 0) {
            int exceptionCode = this.in.readUnsignedByte();
            throw new ModbusException(responseFunctionCode, exceptionCode);
        }

        int byteCount = this.in.readUnsignedByte();
        int registerCount = byteCount / 2;

        // ⑤ int[] 배열로 레지스터 값 반환
        int[] registers = new int[registerCount];
        for(int i = 0; i < registerCount; i++) {
            registers[i] = this.in.readUnsignedShort();
        }

        log.debug("[ModbusTcpClient] FC03 응답 수신: {}개 레지스터", registerCount);
        return registers;
    }

    // ① FC 06 요청 프레임 조립
    // ② 소켓으로 전송
    // ③ 응답 프레임 수신
    // ④ 에코백 검증 (주소, 값 일치 확인)
    // ⑤ 불일치 시 ModbusException 발생
    public void writeSingleRegister(int unitId, int address, int value) throws Exception {

        int currentTransactionId = ++this.transactionId;

        // ① FC 06 요청 프레임 조립
        // PDU = FC(1) + address(2) + value(2) = 5바이트
        // Length 필드 = unitId(1) + PDU(5) = 6
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        // MBAP 헤더
        dos.write(this.buildMbapHeader(currentTransactionId, 6, unitId));

        // PDU
        dos.writeByte(FC_WRITE_SINGLE_REGISTER); // 0x06
        dos.writeShort(address);
        dos.writeShort(value);

        // ② 소켓으로 전송
        byte[] frame = baos.toByteArray();
        this.out.write(frame);
        this.out.flush();
        log.debug("[ModbusTcpClient] FC06 요청 전송 : unitId = {}, address = {}, value = {}", unitId, address, value);

        // ③ 응답 프레임 수신
        MbapHeader responseHeader = this.readMbapHeader();

        // TransactionId 검증
        if(responseHeader.transactionId() != currentTransactionId) {
            throw new ModbusException(String.format("Transaction ID 불일치: 요청 = %d, 응답 = %d", currentTransactionId, responseHeader.transactionId()));
        }

        int responseFunctionCode = this.in.readUnsignedByte();

        // 에러 응답 확인
        if((responseFunctionCode & 0x80) != 0) {
            int exceptionCode = this.in.readUnsignedByte();
            throw new ModbusException(responseFunctionCode, exceptionCode);
        }

        // ④ 에코백 검증 (주소, 값 일치 확인)
        int echoAddress = this.in.readUnsignedShort();
        int echoValue = this.in.readUnsignedShort();

        // ⑤ 불일치 시 ModbusException 발생
        if(echoAddress != address || echoValue != value) {
            throw new ModbusException(String.format("에코백 불일치: 요청(address = %d, value = %d), 응답(address = %d, value = %d", address, value, echoAddress, echoValue));
        }

        log.debug("[ModbusTcpClient] FC06 쓰기 성공 : address = {}, value = {}", address, value);
    }

    // 내부 메서드 - MBAP 헤더 7바이트 생성
    private byte[] buildMbapHeader(int transactionId, int length, int unitId) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        dos.writeShort(transactionId); // Transaction ID (2바이트)
        dos.writeShort(PROTOCOL_ID); // Protocol ID (2바이트) - 항상 0x0000
        dos.writeShort(length); // Lenght (2바이트) - Unit ID + PDU 길이
        dos.writeByte(unitId); // Unit ID (1바이트)

        return baos.toByteArray();
    }

    // 내부 메서드 - 응답에서 MBAP 헤더 7바이트를 읽어 파싱
    private MbapHeader readMbapHeader() throws Exception {
        int transactionId = this.in.readUnsignedShort(); // Transaction ID
        int protocolId = this.in.readUnsignedShort(); // Protocol ID
        int length = this.in.readUnsignedShort(); // Length
        int unitId = this.in.readUnsignedByte(); // Unit ID

        log.debug("[ModbusTcpClient] MBAP 헤더 수신: transactionId = {}, protocolId = {}, length = {}, unitId = {}", transactionId, protocolId, length, unitId);

        return new MbapHeader(transactionId, protocolId, length, unitId);
    }

    // MBAP 헤더 파싱 결과를 담는 레코드
    private record MbapHeader(int transactionId, int protocolId, int length, int unitId) {

    }
}