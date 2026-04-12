package com.fbp.engine;

import com.fbp.engine.protocol.ModbusException;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.Objects;


/**
 * Modbus TCP 클라이언트.
 *
 * <p>Modbus TCP 프로토콜을 사용하여 슬레이브 장치(PLC, 센서 등)와 통신한다.
 * Holding Register 읽기(FC 03)와 쓰기(FC 06)를 지원한다.</p>
 * <pre>
 * FC 03 - Read Holding Register - 장치에서 값읗 읽을 때 사용
 * FC 06 - Write Single Register - 장치에 값을 쓸 때 사용
 * </pre>
 * <p>Modbus TCP 프레임 구조:</p>
 * <pre>
 * [MBAP 헤더 7바이트] + [PDU]
 *
 * MBAP 헤더:
 * 바이트 0-1: Transaction ID - 요청/응답 쌍 식별 (매 요청마다 1 증가)
 * 바이트 2-3: Protocol ID    - 항상 0x0000 (Modbus 표준)
 * 바이트 4-5: Length         - 이후 바이트 수 (Unit ID + PDU)
 * 바이트 6:   UnitID         - 장치 ID (슬레이브 주소)
 *
 * PDU (FC 03 요청):
 * 바이트 7:     Function Code = 0x03
 * 바이트 8-9:   Start Address
 * 바이트 10-11: Quantity
 *
 * PDU (FC 03 응답):
 * 바이트 0:  Function Code = 0x03
 * 바이트 1:  Byte Count (quantity * 2)
 * 바이트 2~: 레지스터 값들 (2바이트 씩, 빅엔디안)
 * ※ 빅에디안: 상위 바이트를 먼저 저장하는 방식
 * </pre>
 *
 * <p>바이트 연산의 원리:</p>
 * <pre>
 * 16bit 정수 -> 2바이트 쪼개기:
 *   300 = 0000 0001 0010 1100
 *   상위 바이트: 300 >> 8 = 0000 0001 = 1
 *   하위 바이트: 300 & 0xFF = 0010 1100 = 44
 *
 *   2바이트 -> 16bit 정수로 합치기:
 *      (1 & 0xFF) << 8 = 0000 0001 0000 0000
 *      (44 & 0xFF)     = 0000 0000 0010 1100
 *      OR 연산          = 0000 0001 0010 1100 = 300
 *
 * & 0xFF 이유:
 *   Java byte는 -128 ~ 127 (signed)
 *   네트워크 바이트는 0 ~ 255  (unsigned)
 *   & 0xFF로 부호 확장을 막고 0 ~ 255 범위로 만듬
 * </pre>
 *
 * <p>사용 에시:</p>
 * <pre>
 * ModbusTcpClient client = new ModbusTcpClient("localhost", 502);
 * client.connect();
 *
 * // 레지스터 읽기
 * int[] values = client.readHoldingRegisters(1, 0, 10);
 *
 * // 레지스터 쓰기
 * client.writeSigleRegister(1, 0, 100);
 *
 * client.disConnect();
 * </pre>
 */
public class ModbusTcpClientChangHee {

    private Socket socket;
    private DataOutputStream out;
    private DataInputStream in;
    private int transactionId = 0;   // 매 요청마다 1 증가, 요청/응답 쌍 식별용
    private final String host;
    private final int port;

    /**
     * Modbus TCP 클라이언트를 생성한다. 생성 시 연결하지 않는다.
     *
     * @param host 연결할 호스트 주소
     * @param port 연결할 포트 (Modbus 표준: 502)
     * @throws IllegalArgumentException host가 null 또는 빈 문자열인 경우
     */
    public ModbusTcpClientChangHee(String host, int port) {
        if (Objects.isNull(host) || host.isBlank()) {
            throw new IllegalArgumentException("host cannot be null or blank");
        }
        this.host = host;
        this.port = port;
    }

    /**
     * 서버에 TCP 연결한다.
     *
     * <ul>
     *     <li>소켓 생성 및 연결</li>
     *     <li>3초 타임아웃 설정(응답이 없을 시 IOException 발생)</li>
     *     <li>DataOutputStream/DataInputStream 초기화</li>
     * </ul>
     *
     * @throws IOException 연결 실패 시
     */
    public void connect() throws IOException {
        socket = new Socket(host, port);
        socket.setSoTimeout(3000);
        out = new DataOutputStream(socket.getOutputStream());
        in = new DataInputStream(socket.getInputStream());
    }

    /**
     * 연결을 해제한다. 소켓과 스트립을 닫는다.
     *
     * @throws IOException 닫기 실패
     */
    public void disConnect() throws IOException {
        if (Objects.nonNull(socket)) {
            socket.close();
        }
        if (Objects.nonNull(out)) {
            out.close();
        }
        if (Objects.nonNull(in)) {
            in.close();
        }
    }

    /**
     * 현재 연결 상태를 반환한다.
     *
     * @return 소켓이 null이 아니고, 연결됐으며, 닫히지 않았으면 true
     */
    public boolean inConnected() {
        return socket != null
                && socket.isConnected()
                && !socket.isClosed();
    }

    /**
     * Modbus FC 03 - Holding Register를 읽어 int 배열로 반환한다.
     *
     * <pre>
     * 요청 프레임 (12바이트):
     * [MBAP 7바이트][FC=0x03][StartAddr 2바이트][Quantity 2바이트]
     *
     * 응답 프레임:
     * [MBAP 7바이트][FC=0x03][ByteCount][레지스터값 * quantity]
     * </pre>
     *
     * <p>MBAP = Modbus Application Protocol Header</p>
     *
     * @param unitId       통신 대상 장치 ID
     * @param startAddress 읽기 시작 레지스터 주소
     * @param quantity     읽을 레지스터 개수
     * @return 레지스터 값 배열 (int[quantity])
     * @throws IOException     소켓 통신 실패 시
     * @throws ModbusException 에러 응답 또는 Transaction ID 불일치 시
     */
    public int[] readHoldingRegisters(int unitId, int startAddress, int quantity) throws IOException, ModbusException {
        int txId = transactionId++;

        byte[] mbapHeader = builderMbapHeader(txId, 6, unitId);
        byte[] request = new byte[12];

        // mbapHeader-복사할 원본 데이터, 0-원본 시작 인덱스, request-복사할 대상 배열, 0-대상 시작인덱스, 7-복사할 길이
        System.arraycopy(mbapHeader, 0, request, 0, 7);
        request[7] = 0x03;
        request[8] = (byte) (startAddress >> 8);
        request[9] = (byte) (startAddress & 0xFF);
        request[10] = (byte) (quantity >> 8);
        request[11] = (byte) (quantity & 0xFF);

        out.write(request);  // request 배열 12바이트를 소켓 버퍼에 씀
        out.flush();         // 버퍼에 쌓인 데이터를 실제로 네트워크로 전송

        int[] responseHeader = readMbapHeader();
        int responseTxId = responseHeader[0];
        int length = responseHeader[2];

        if (responseTxId != txId) {
            throw new ModbusException(0x03, ModbusException.ILLEGAL_DATA_ADDRESS);
        }

        byte[] pdu = new byte[length - 1];
        in.readFully(pdu);

        if ((pdu[0] & 0x80) != 0) {
            int fc = pdu[0] & 0x7F; // 에러면 원래 FC 복원
            int exCode = pdu[1] & 0xFF; // 에러 코드: 0x02 = Illegal Data Address
            throw new ModbusException(fc, exCode);
        }

        int[] registers = new int[quantity];
        for (int i = 0; i < quantity; i++) {
            registers[i] = ((pdu[2 + i * 2] & 0xFF) << 8) | (pdu[3 + i * 2] & 0xFF);
        }
        return registers;
    }

    /**
     * Modbus FC 06 - 단일 Holding Register에 값을 쓴다.
     *
     * <pre>
     * 요청 프레임 (12바이트):
     * [MBAP 7바이트][FC=0x06][Address 2바이트][Value 2바이트]
     *
     * 응답 프레임 (에코백):
     * 요청과 동일한 프레임 반환 -> 주소, 값 일치 여부 검증
     * </pre>
     *
     * @param unit    통신 대상 장치 ID
     * @param address 쓸 레지스터 주소
     * @param value   쓸 값
     * @throws IOException     socket 통신 실패 시
     * @throws ModbusException 에코백 불일치 또는 Transaction ID 불일치 시
     */
    public void writeSingleRegister(int unit, int address, int value) throws IOException, ModbusException {
        int txId = transactionId++;

        byte[] mbapHeader = builderMbapHeader(txId, 6, unit);
        byte[] request = new byte[12];
        System.arraycopy(mbapHeader, 0, request, 0, 7);
        request[7] = 0x06;
        request[8] = (byte) (address >> 8);
        request[9] = (byte) (address & 0xFF);
        request[10] = (byte) (value >> 8);
        request[11] = (byte) (value & 0xFF);

        out.write(request);
        out.flush();

        int[] responseHeader = readMbapHeader();  // 소켓 스트림은 커서가 있음, 이미 7바이트를  읽었기 때문에 다음에 PDU를 읽을 때 그 다음 부터 읽음
        int responseTxId = responseHeader[0];

        int length = responseHeader[2];
        if (responseTxId != txId) {
            throw new ModbusException(0x03, ModbusException.ILLEGAL_DATA_VALUE);
        }

        byte[] pdu = new byte[length - 1];
        in.readFully(pdu);

        int responseAddress = ((pdu[1] & 0xFF) << 8) | (pdu[2] & 0xFF);
        int responseValue = ((pdu[3] & 0xFF) << 8) | (pdu[4] & 0xFF);

        if (responseAddress != address || responseValue != value) {
            throw new ModbusException(0x06, ModbusException.ILLEGAL_DATA_VALUE);
        }
    }

    /**
     * Modbus TCP MBAP 헤더 7바이트를 생성한다
     *
     * <pre>
     * [txId 상위][txId 하위][0x00][0x00][length 상위][length 하위][unitId]
     * </pre>
     *
     * @param transactionId 요청/응답 쌍을 식별하는 트랜잭션 ID (2바이트)
     * @param length        이후 전송될 바이트 수 (Unit ID + PDU)
     * @param unitId        통신 대상 장치 ID (슬레이브 주소)
     * @return : MBAP 헤더 7바이트 배열
     */
    private byte[] builderMbapHeader(int transactionId, int length, int unitId) {
        byte[] header = new byte[7];
        header[0] = (byte) (transactionId >> 8);
        header[1] = (byte) (transactionId & 0xFF);
        header[2] = 0x00;
        header[3] = 0x00;
        header[4] = (byte) (length >> 8);
        header[5] = (byte) (length & 0xFF);
        header[6] = (byte) unitId;
        return header;
    }

    /**
     * 소켓으로부터 Modbus TCP MBAP 헤더 7바이트를 읽어 파싱한다
     * <pre>
     * 반환 배열:
     * [0] transactionId
     * [1] protocolId
     * [2] length
     * [3] unitId
     * </pre>
     *
     * @return int[] [transactionId, protocolId, length, unitId]
     * @throws IOException socket 읽기 실패 시
     */
    private int[] readMbapHeader() throws IOException {
        byte[] header = new byte[7];
        in.readFully(header);  // socket에서 7바이트를 읽어서 header 배열에 담음
        int txId = ((header[0] & 0xFF)) << 8 | (header[1] & 0xFF);
        int protocolId = ((header[2] & 0xFF) << 8) | (header[3] & 0xFF);
        int length = ((header[4] & 0xFF) << 8) | (header[5] & 0xFF);
        int unitId = header[6] & 0xFF;
        return new int[]{txId, protocolId, length, unitId};
    }
}
