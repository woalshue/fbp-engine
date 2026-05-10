package com.fbp.engine.practice.callback;

public interface MessageListener {

    // 외부 데이터(바이트 배열 혹은 문자열)가 도착했을 때 호출
    void onMessage(String source, byte[] payload);
}
