package com.fbp.engine.practice.echo;

import com.fbp.engine.message.Message;

import java.util.Map;

public class EchoProtocolNodeDemo {

    public static void main(String[] args) throws InterruptedException {

        Map<String, Object> config = Map.of(
                "host", "localhost",
                "port", 8888,
                "reconnectIntervalMs", 2000L, // 재연결 주기 2초
                "maxRetires", 5
        );

        EchoProtocolNode echoClient = new EchoProtocolNode("echoNode", config);

        echoClient.initialize(); // 내부적으로 connect() 호출해서 연결 시도

        Thread.sleep(500); // 연결될 시간 약간 주고

        if(echoClient.isConnected()) {
            echoClient.process(new Message(Map.of("payload", "Hello FBP Jaemin")));
            echoClient.process(new Message(Map.of("payload", "This is Test")));
        }

        Thread.sleep(1000); // 응답 받을 시간 주고

        System.out.println("[EchoProtocolNodeDemo] 종료 시도");
        echoClient.shutdown(); // 내부적으로 disconnect() 호출
    }
}
