package com.fbp.engine.node;

import com.fbp.engine.core.ProtocolNode;
import com.fbp.engine.message.Message;
import com.fbp.engine.protocol.ModbusException;
import com.fbp.engine.protocol.ModbusTcpClient;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class ModbusWriterNode extends ProtocolNode {

    private ModbusTcpClient client;

    private final String host;
    private final int port;
    private final int slaveId;
    private final int registerAddress;
    private final String valueField; // FBP Message 에서 값을 읽을 키
    private final double scale;

    public ModbusWriterNode(String id, Map<String, Object> config) {
        super(id, config);

        this.host = (String) config.get("host");
        this.port = (int) config.getOrDefault("port", 502); // 기본 502
        this.slaveId = (int) config.get("slaveId");
        this.registerAddress = (int) config.get("registerAddress");
        this.valueField = (String) config.get("valueField");
        this.scale = ((Number) config.getOrDefault("scale", 1.0)).doubleValue();

        addInputPort("in");
        addOutputPort("result"); // 쓰기 결과 전달 (선택)
    }

    @Override
    public void connect() throws Exception {

        this.client = new ModbusTcpClient(this.host, this.port);
        this.client.connect();
        log.info("[{}] ModbusTcpClient 연결 성공 : {}:{}", getId(), this.host, this.port);
    }

    // ① 메시지에서 valueField 키의 값을 꺼냄
    // ② scale을 곱하여 정수로 변환
    // ③ client.writeSingleRegister(slaveId, registerAddress, 값)
    // ④ 성공 시 "result" 포트로 결과 메시지 전달
    // ⑤ 예외 발생 시 에러 로그
    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        try {
            // ① 메시지에서 valueField 키의 값을 꺼냄
            Object rawValue = message.get(this.valueField);

            if(Objects.isNull(rawValue)) {
                log.error("[{}] 메시지에 '{}' 키가 없습니다.", getId(), this.valueField);
                return;
            }

            if(!(rawValue instanceof Number)) {
                log.error("[{}] '{}' 키의 값이 Number 타입이 아닙니다: {}", getId(), this.valueField, rawValue.getClass().getSimpleName());
                return;
            }

            // ② scale을 곱하여 정수로 변환
            double doubleValue = ((Number) rawValue).doubleValue();
            int registerValue = (int) Math.round(doubleValue * this.scale);

            log.debug("[{}] 변환: {} * {} = {} -> 레지스터 값: {}",
                    getId(), doubleValue, this.scale, doubleValue * this.scale, registerValue);

            // ③ client.writeSingleRegister(slaveId, registerAddress, 값)
            this.client.writeSingleRegister(this.slaveId, this.registerAddress, registerValue);

            // ④ 성공 시 "result" 포트로 결과 메시지 전달
            Map<String, Object> resultPayload = new HashMap<>();
            resultPayload.put("nodeId", getId());
            resultPayload.put("slaveId", this.slaveId);
            resultPayload.put("registerAddress", this.registerAddress);
            resultPayload.put("writtenValue", registerValue);
            resultPayload.put("originalValue", doubleValue);
            resultPayload.put("timestamp", System.currentTimeMillis());

            send("result", new Message(resultPayload));
            log.debug("[{}] 레지스터 쓰기 성공 : address = {}, value = {}", getId(), this.registerAddress, registerValue);
        } catch (ModbusException e) {

            // ⑤ 예외 발생 시 에러 로그
            log.error("[{}] MODBUS 에러 : {}", getId(), e.getMessage());

        } catch (Exception e) {

            // ⑤ 예외 발생 시 에러 로그
            log.error("[{}] 레지스터 쓰기 중 오류 : ({}) {}",
                    getId(), e.getClass().getSimpleName(), Objects.nonNull(e.getMessage()) ? e.getMessage() : "");
        }
    }

    @Override
    public void disconnect() throws Exception {

        if(Objects.nonNull(this.client)) {
            this.client.disconnect();
            log.info("[{}] ModbusTcpClient 연결 해제", getId());
        }
    }
}

// step 3-7 ModbusWriterNode 구현까지 함.
// step 3-8 플로우 구성부터 하면 됨