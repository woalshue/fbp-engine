package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class TemperatureSensorNode extends AbstractNode {

    // 온도 생성 범위
    private final double min;
    private final double max;

    public TemperatureSensorNode(String id, double min, double max) {
        super(id);
        this.min = min;
        this.max = max;

        addInputPort("trigger");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        // 트리거 방식 - 외부에서 "trigger" 포트로 메시지를 받을 때마다 센서 데이터를 1건 생성. TimerNode와 연결하여 주기적 생성 가능
        // TimerNode의 출력을 TemperatureSensorNode의 "trigger"로 꽂아주면 됨
        // onProcess가 호출되었다는 것 자체가 input 포트로 메시지가 들어왔음을 의미
        // 만약 입력포트가 여러 개라면 확인 필요하겠지만, 현재는 trigger 입력 포트 하나 뿐이므로 입력이 들어온 즉시 데이터 생성을 시작

        double rawRandomTemp = this.min + Math.random() * (this.max - this.min); // 랜덤 온도 생성
        double temperature = Math.round(rawRandomTemp * 10) / 10.0; // 소수점 1자리로 반올림

        // 페이로드
        Map<String, Object> payload = new HashMap<>();
        payload.put("sensorId", this.getId());
        payload.put("temperature", temperature);
        payload.put("unit", "°C");
        payload.put("timestamp", System.currentTimeMillis());

        Message msg = new Message(payload);
        send("out", msg);
    }
}
