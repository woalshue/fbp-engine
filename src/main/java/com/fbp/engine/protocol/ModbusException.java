package com.fbp.engine.protocol;

import lombok.Getter;

import java.util.Objects;

public class ModbusException extends Exception {

    private final int functionCode;

    @Getter
    private final int exceptionCode;

    private final String customMessage;

    // 정적 상수 정의 (MODBUS 표준 Exception Codes)
    public static final int ILLEGAL_FUNCTION = 0x01;
    public static final int ILLEGAL_DATA_ADDRESS = 0x02;
    public static final int ILLEGAL_DATA_VALUE = 0x03;
    public static final int SLAVE_DEVICE_FAILURE = 0x04;

    public ModbusException(String message) {
        super(message);
        this.customMessage = message;
        this.functionCode = -1; // getMessage 분기 위해
        this.exceptionCode = -1; // getMessage 분기 위해
    }

    public ModbusException(int functionCode, int exceptionCode) {
        this.functionCode = functionCode;
        this.exceptionCode = exceptionCode;
        this.customMessage = null; // getMessage 분기 위해
    }

    @Override
    public String getMessage() {

        // 문자열 생성으로 만들어진 경우
        if(Objects.nonNull(this.customMessage)) {
            return this.customMessage;
        }

        String description = switch (this.exceptionCode) {
            case ILLEGAL_FUNCTION -> "지원하지 않는 Function Code";
            case ILLEGAL_DATA_ADDRESS -> "존재하지 않는 레지스터 주소";
            case ILLEGAL_DATA_VALUE -> "값이 허용 범위를 벗어남";
            case SLAVE_DEVICE_FAILURE -> "장비 내부 오류";
            default -> "알 수 없는 오류";
        };

        return String.format("MODBUS 에러 — FC: 0x%02X, Exception: 0x%02X (%s)",
                this.functionCode, this.exceptionCode, description);
    }
}