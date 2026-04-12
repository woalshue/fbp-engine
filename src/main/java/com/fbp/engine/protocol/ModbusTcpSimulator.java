package com.fbp.engine.protocol;

import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Objects;

@Slf4j
public class ModbusTcpSimulator {

    private static final int PROTOCOL_ID = 0x0000;
    private static final int FC_READ_HOLDING_REGISTERS = 0x03;
    private static final int FC_WRITE_SINGLE_REGISTER = 0x06;
    private static final int ERROR_FLAG = 0x80;
    private static final int EXCEPTION_ILLEGAL_DATA_ADDRESS = 0x02;

    private ServerSocket serverSocket;
    private final int[] registers;
    private volatile boolean running = false;
    private final int port;

    // 생성자 - 수신 포트, 레지스터 개수
    public ModbusTcpSimulator(int port, int registerCount) {
        this.port = port;
        this.registers = new int[registerCount];
    }

    public void start() throws Exception {

        // 별도 스레드에서 serverSocket.accept()로 클라 연결 대기
        // 연결 시 handleClient() 호출
        this.serverSocket = new ServerSocket(this.port);
        this.running = true;

        Thread acceptThread = new Thread(() -> {
            log.info("[ModbusTcpSimulator] 시작 - 포트 : {}", this.port);

            while (this.running) {
                try {
                    Socket clientSocket = this.serverSocket.accept();
                    log.info("[ModbusTcpSimulator] 클라이언트 연결 : {}", clientSocket.getRemoteSocketAddress());

                    // 다중 클라이언트 - 각 클라이언트를 별도 스레드에서 처리하여 동시 접속 지원
                    Thread clientThread = new Thread(() -> handleClient(clientSocket), "Simulator-Client-" + clientSocket.getRemoteSocketAddress());
                    clientThread.setDaemon(true);
                    clientThread.start();
                } catch (Exception e) {
                    if (this.running) {
                        log.error("[ModbusTcpSimulator] 클라이언트 연결 수락 중 오류 : {}", e.getMessage());
                    }
                }
            }
        }, "Simulator-Accept");

        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public void stop() {

        this.running = false;

        try {
            if (Objects.nonNull(this.serverSocket) && !this.serverSocket.isClosed()) {
                this.serverSocket.close(); // 여기서 accept() 대기 중이던 스레드에 예외 발생함
            }
        } catch (IOException e) {
            // ServerSocket을 닫을 때 발생하는 예외는 running 상태가 false라면 자연스러운 것이므로 조용히 처리
            log.debug("시뮬레이터 서버 소켓 종료 중 예외 발생 (정상 종료 과정) : {}", e.getMessage());
        }

        log.info("[ModbusTcpSimulator] 종료");
    }

    // ① MBAP 헤더 수신
    // ② Function Code에 따라 분기
    // ③ FC 03: 요청된 주소/개수만큼 registers에서 읽어 응답 조립/전송
    // ④ FC 06: 요청된 주소에 값 기록, 에코백 응답 전송
    // ⑤ 잘못된 주소면 에러 응답(Exception Code 0x02) 전송
    private void handleClient(Socket clientSocket) {

        try (DataInputStream in = new DataInputStream(clientSocket.getInputStream());
             DataOutputStream out = new DataOutputStream(clientSocket.getOutputStream());
        ) {
            while (this.running && !clientSocket.isClosed()) {

                try {
                    // ① MBAP 헤더 수신
                    int transactionId = in.readUnsignedShort(); // Transaction ID
                    int protocolId = in.readUnsignedShort(); // Protocol ID
                    int length = in.readUnsignedShort(); // Length
                    int unitId = in.readUnsignedByte(); // Unit id

                    log.debug("[ModbusTcpSimulator] MBAP 수신 : transactionId = {}, protocolId = {}, length = {}, unitId = {}", transactionId, protocolId, length, unitId);

                    // ② Function Code에 따라 분기
                    int functionCode = in.readUnsignedByte();

                    if (functionCode == FC_READ_HOLDING_REGISTERS) { // 0x03
                        // ③ FC 03: 요청된 주소/개수만큼 registers에서 읽어 응답 조립/전송
                        handleReadHoldingRegisters(in, out, transactionId, unitId);

                    } else if (functionCode == FC_WRITE_SINGLE_REGISTER) { // 0x06
                        // ④ FC 06: 요청된 주소에 값 기록, 에코백 응답 전송
                        handleWriteSingleRegister(in, out, transactionId, unitId);

                    } else {
                        log.warn("[ModbusTcpSimulator] 지원하지 않는 FC : 0x{}", Integer.toHexString(functionCode));
                        sendErrorResponse(out, transactionId, unitId, functionCode, 0x01); // ILLEGAL_FUNCTION
                    }
                } catch (EOFException e) {
                    // 클라이언트가 disconnect()를 호출하여 스트림이 끝난 경우 -> in.readUnsignedShort()가 스트림 끝에서 던지는 신호를 정상종료로 받아들여서 루프를 탈출하게 함
                    log.info("[ModbusTcpSimulator] 클라이언트가 연결을 정상 종료했습니다 : {}", clientSocket.getRemoteSocketAddress().toString());
                    break;
                } catch (SocketTimeoutException e) {
                    // setSoTimeout 설정 시 읽기 대기 중 타임아웃 -> 연결은 살아있음 (시뮬레이터는 setSoTimeout 안 하므로 지금은 발생 안 하지만, 방어로직으로 일단 추가함)
                    log.debug("[ModbusTcpSimulator] 읽기 타임아웃 -> 재시도 : {}", clientSocket.getRemoteSocketAddress().toString());
                    // break 하지 않고 continue -> 연결은 유지
                } catch (SocketException e) {
                    // 소켓이 강제로 닫히거나 타임아웃 발생 시
                    log.info("[ModbusTcpSimulator] 클라이언트 소켓 상태 변경 : {}", e.getMessage());
                    break;
                }
            }
        } catch (Exception e) {
            // 예상치 못한 진짜 에러만 로깅
            if (this.running) {
                log.error("[ModbusTcpSimulator] 클라이언트 처리 중 오류 : ({}) : {}",
                        clientSocket.getRemoteSocketAddress().toString(),
                        (Objects.nonNull(e.getMessage()) ? e.getMessage() : e.getClass().getSimpleName()));
                // e.getMessage() 가 널일 때 클래스 이름을 대신 찍어줌
            }
        } finally {
            try {
                clientSocket.close();
            } catch (Exception e) {
                log.error("[ModbusTcpSimulator] 소켓 닫기 실패 : {}", e.getMessage());
            }
            log.info("[ModbusTcpSimulator] 클라이언트 연결 종료 : {}", clientSocket.getRemoteSocketAddress());
        }
    }

    // ③ FC 03: 요청된 주소/개수만큼 registers에서 읽어 응답 조립/전송
    private void handleReadHoldingRegisters(DataInputStream in, DataOutputStream out, int transactionId, int unitId) throws Exception {

        int startAddress = in.readUnsignedShort();
        int quantity = in.readUnsignedShort();

        log.debug("[ModbusTcpSimulator] FC03 요청 : startAddress = {}, quantity = {}", startAddress, quantity);

        // 잘못된 주소 확인 - ⑤ 잘못된 주소면 에러 응답(Exception Code 0x02) 전송
        if (startAddress < 0 || startAddress + quantity > this.registers.length) {
            log.warn("[ModbusTcpSimulator] FC03 잘못된 주소 : startAddress = {}, quantity = {}", startAddress, quantity);
            sendErrorResponse(out, transactionId, unitId, FC_READ_HOLDING_REGISTERS, EXCEPTION_ILLEGAL_DATA_ADDRESS); // 0x03, 0x02
            return;
        }

        // 응답 조립
        // PDU = FC(1) + byteCount(1) + data(quantity * 2)
        // Length = unitId(1) + PDU
        int byteCount = quantity * 2; // data
        int responseLength = 1 + 1 + 1 + byteCount; // Length = unitId(1) + FC(1) + byteCount(1) + data(byteCount)

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        // MBAP 헤더
        dos.writeShort(transactionId);
        dos.writeShort(PROTOCOL_ID); // 0x0000
        dos.writeShort(responseLength);
        dos.writeByte(unitId);

        // PDU
        dos.writeByte(FC_READ_HOLDING_REGISTERS); // 0x03
        dos.writeByte(byteCount);
        for (int i = 0; i < quantity; i++) {
            dos.writeShort(this.registers[startAddress + i]);
        }

        out.write(baos.toByteArray());
        out.flush();
        log.debug("[ModbusTcpSimulator] FC03 응답 전송 : {}개 레지스터", quantity);
    }

    // ④ FC 06: 요청된 주소에 값 기록(레지스터 쓰기), 에코백 응답 전송
    private void handleWriteSingleRegister(DataInputStream in, DataOutputStream out, int transactionId, int unitId) throws Exception {

        int address = in.readUnsignedShort();
        int value = in.readUnsignedShort();

        log.debug("[ModbusTcpSimulator] FC06 요청 : address = {}, value = {}", address, value);

        // 잘못된 주소 확인 - ⑤ 잘못된 주소면 에러 응답(Exception Code 0x02) 전송
        if (address < 0 || address >= this.registers.length) {
            log.warn("[ModbusTcpSimulator] FC06 잘못된 주소 : address = {}", address);
            sendErrorResponse(out, transactionId, unitId, FC_WRITE_SINGLE_REGISTER, EXCEPTION_ILLEGAL_DATA_ADDRESS); // 0x06, 0x02
            return;
        }

        // 레지스터에 값 기록
        this.registers[address] = value;
        log.debug("[ModbusTcpSimulator] 레지스터 기록 : address = {}, value = {}", address, value);

        // 에코백 응답 조립 (요청과 동일한 내용)
        // PDU = FC(1) + address(2) + value(2) = 5
        // Length = unitId(1) + PDU(5) = 6
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        // MBAP 헤더
        dos.writeShort(transactionId);
        dos.writeShort(PROTOCOL_ID); // 0x0000
        dos.writeShort(6); // Length
        dos.writeByte(unitId);

        // PDU (에코백)
        dos.writeByte(FC_WRITE_SINGLE_REGISTER); // 0x06
        dos.writeShort(address);
        dos.writeShort(value);

        out.write(baos.toByteArray());
        out.flush();
        log.debug("[ModbusTcpSimulator] FC06 에코백 응답 전송 : address = {}, value = {}", address, value);
    }

    // 에러 응답 전송
    private void sendErrorResponse(DataOutputStream out, int transactionId, int unitId, int functionCode, int exceptionCode) throws Exception {

        // PDU = 에러FC(1) + exceptionCode(1) = 2
        // Length = unitId(1) + PDU(2) = 3
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);

        dos.writeShort(transactionId);
        dos.writeShort(PROTOCOL_ID); // 0x0000
        dos.writeShort(3); // Length
        dos.writeByte(unitId);
        dos.writeByte(functionCode | ERROR_FLAG); // FC 최상위 비트 1로 설정 (ERROR_FLAG = 0x80)
        dos.writeByte(exceptionCode);

        out.write(baos.toByteArray());
        out.flush();

        log.debug("[ModbusTcpSimulator] 에러 응답 전송: FC=0x{}, ExceptionCode=0x{}",
                Integer.toHexString(functionCode | ERROR_FLAG), Integer.toHexString(exceptionCode));
    }

    // 외부에서 레지스터 값 설정
    public void setRegister(int address, int value) {
        this.registers[address] = value;
    }

    // 외부에서 레지스터 값 조회 (테스트 검증용)
    public int getRegister(int address) {
        return this.registers[address];
    }
}