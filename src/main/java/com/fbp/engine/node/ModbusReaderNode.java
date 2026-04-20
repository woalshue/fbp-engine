package com.fbp.engine.node;

import com.fbp.engine.core.ProtocolNode;
import com.fbp.engine.message.Message;
import com.fbp.engine.protocol.ModbusException;
import com.fbp.engine.protocol.ModbusTcpClient;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

// FBP 엔진에서 외부 장비(센서)에서 데이터를 가져오는 역할
@Slf4j
public class ModbusReaderNode extends ProtocolNode {

    private ModbusTcpClient client; // 실제 Modbus 통신 담당

    private final String host; // 대상 장비 IP
    private final int port; // 대상 장비 포트
    private final int slaveId; // Modbus Slave ID (Unit ID)
    private final int startAddress; // 읽기 시작할 레지스터 주소
    private final int count; // 읽을 레지스터 개수
    private final Map<String, Object> registerMapping; // 원시 데이터를 의미있는 이름으로 변환 위해 (선택)

    public ModbusReaderNode(String id, Map<String, Object> config) {
        super(id, config);

        this.host = (String) config.get("host");
        this.port = (int) config.getOrDefault("port", 502); // 기본 502
        this.slaveId = (int) config.get("slaveId");
        this.startAddress = (int) config.get("startAddress");
        this.count = (int) config.get("count");
        this.registerMapping = (Map<String, Object>) config.getOrDefault("registerMapping", null); // 선택

        addInputPort("trigger"); // 읽기 동작 시작하게 할 신호 입구
        addOutputPort("out"); // 성공한 데이터가 나갈 출구
        addOutputPort("error"); // 실패 시 에러 정보가 나갈 출구
    }

    @Override
    public void connect() throws Exception {
        this.client = new ModbusTcpClient(this.host, this.port); // 클라 객체 생성
        client.connect(); // 소켓 연결 시도
        log.info("[{}] ModbusTcpClient 연결 성공 : {}:{}", getId(), this.host, this.port);
    }

    // ① trigger 수신 시 client.readHoldingRegisters(slaveId, startAddress, count) 호출
    // ② int[] 결과를 FBP Message로 변환 (registerMapping이 있으면 매핑 적용)
    // ③ send("out", message)
    // ④ ModbusException 또는 IOException 발생 시 에러 메시지를 send("error", errorMsg)
    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        try {
            // ① trigger 수신 시 client.readHoldingRegisters(slaveId, startAddress, count) 호출
            // 실제 장비로부터 Holding Registers(FC 03) 데이터를 읽어옴
            int[] rawValues = this.client.readHoldingRegisters(this.slaveId, this.startAddress, this.count);

            // ② int[] 결과를 FBP Message로 변환 (registerMapping이 있으면 매핑 적용)
            Map<String, Object> payload = new HashMap<>();

            // registerMapping이 있으면 매핑 적용
            if (Objects.nonNull(this.registerMapping)) {

                for (Map.Entry<String, Object> entry : this.registerMapping.entrySet()) {

                    int address = Integer.parseInt(entry.getKey()); // 매핑 맵의 키 (주소)
                    int index = address - this.startAddress; // 배열 내에서 위치 계산

                    // 만약 매핑된 주소가 읽어온 범위 밖이라면 건너뜀
                    if (index < 0 || index >= rawValues.length) {

                        log.warn("[{}] registerMapping 주소 범위 초과 : address = {}", getId(), address);
                        continue;
                    }

                    Map<String, Object> mappingInfo = (Map<String, Object>) entry.getValue();
                    String name = (String) mappingInfo.get("name"); // temperature, humidity 등

                    // scale이 있으면 적용. 없으면 원시값 그대로
                    if (mappingInfo.containsKey("scale")) {

                        // scale 처리 (예: 255라는 값을 0.1 곱해서 25.5도로 변환)
                        double scale = ((Number) mappingInfo.get("scale")).doubleValue();
                        payload.put(name, rawValues[index] * scale);
                    } else {
                        payload.put(name, rawValues[index]); // scale 없으면 그대로 원시값 그대로 저장 (255)
                    }
                }
            } else {

                // registerMapping 매핑 설정 없으면 주소를 키로 원시값 저장
                Map<String, Object> registers = new HashMap<>();
                for (int i = 0; i < rawValues.length; i++) {

                    registers.put(String.valueOf(this.startAddress + i), rawValues[i]);
                }
                payload.put("slaveId", this.slaveId);
                payload.put("registers", registers);
                payload.put("timestamp", System.currentTimeMillis());
            }

            // ③ send("out", message) (성공 시)
            send("out", new Message(payload));
            log.debug("[{}] 레지스터 읽기 성공 -> {}개", getId(), rawValues.length);
        } catch (ModbusException e) {

            // ④ ModbusException 발생 시 에러 메시지를 send("error", errorMsg) (예: 잘못된 주소 요청)
            log.error("[{}] MODBUS 에러 : {}", getId(), e.getMessage());
            send("error", this.buildErrorMessage(e.getMessage(), "ModbusException"));

        } catch (IOException e) {

            // ④ IOException 발생 시 에러 메시지를 send("error", errorMsg) (예: 네트웍 끊김 등 물리적 통신 에러)
            log.error("[{}] IO 에러 : {}", getId(), e.getMessage());
            send("error", this.buildErrorMessage(e.getMessage(), "IOException"));

        } catch (Exception e) {
            log.error("[{}] 예상치 못한 에러 : {}", getId(), e.getMessage());
            send("error", this.buildErrorMessage(e.getMessage(), e.getClass().getSimpleName()));
        }
    }

    @Override
    public void disconnect() throws Exception {

        if (Objects.nonNull(this.client)) {
            this.client.disconnect(); // 소켓 및 스트림 닫기
            log.info("[{}] ModbusTcpClient 연결 해제", getId());
        }
    }

    // 에러 메시지 만들어주는 놈 -> 에러 발생 시 단순히 문자열만 보내는 게 아니라, 어떤 노드에서 어떤 종류의 에러 났는지
    private Message buildErrorMessage(String errorMessage, String errorType) {

        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("nodeId", getId()); // 에러가 발생한 노드 아이디
        errorPayload.put("errorType", errorType);
        errorPayload.put("errorMessage", Objects.nonNull(errorMessage) ? errorMessage : "unknown");
        errorPayload.put("timestamp", System.currentTimeMillis());

        return new Message(errorPayload);
    }
}