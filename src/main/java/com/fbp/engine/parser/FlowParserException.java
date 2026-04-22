package com.fbp.engine.parser;

// 파싱 실패 시 예외
public class FlowParserException extends RuntimeException {

    public FlowParserException(String message) {
        super(message);
    }

    public FlowParserException(String message, Throwable cause) {
        super(message, cause);
    }
}
