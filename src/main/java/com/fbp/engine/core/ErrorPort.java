package com.fbp.engine.core;

// 에러 전용 출력 포트
public class ErrorPort extends DefaultOutputPort {

    public ErrorPort() {
        super("error");
    }
}