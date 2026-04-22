package com.fbp.engine.registry;

// 등록/조회/생성 실패 시 예외
public class NodeRegistryException extends RuntimeException {

    public NodeRegistryException(String message) {
        super(message);
    }

    public NodeRegistryException(String message, Throwable cause) {
        super(message, cause);
    }
}
