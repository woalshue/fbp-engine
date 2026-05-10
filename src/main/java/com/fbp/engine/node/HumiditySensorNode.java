package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;

// trigger 포트로 메시지 받을 때마다 습도 데이터 1건 생성
public class HumiditySensorNode extends AbstractNode {

    // 습도 생성 범위
    private final double min;
    private final double max;

    public HumiditySensorNode(String id, double min, double max) {
        super(id);
        this.min = min;
        this.max = max;

        addInputPort("trigger");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {

        // "trigger" 포트로 메시지를 받았을 때만 동작 (메시지 내용과 상관없이 트리거)
        // onProcess가 호출되었다는 것 자체가 input 포트로 메시지가 들어왔음을 의미
        // 만약 입력포트가 여러 개라면 확인 필요하겠지만, 현재는 trigger 입력 포트 하나 뿐이므로 입력이 들어온 즉시 데이터 생성을 시작

        // 랜덤 습도 생성
        double rawRandomHum = this.min + Math.random() * (this.max - this.min);
        double humidity = Math.round(rawRandomHum * 10.0) / 10.0; // 소수점 1자리로 반올림

        // 페이로드
        Map<String, Object> payload = new HashMap<>();
        payload.put("sensorId", getId());
        payload.put("humidity", humidity);
        payload.put("unit", "%");
        payload.put("timestamp", System.currentTimeMillis());

        Message msg = new Message(payload);
        send("out", msg);
    }
}