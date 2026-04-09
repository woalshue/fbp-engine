package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.Objects;

// 종단 노드 - OutputPort 없음. 경고 출력만 수행
public class AlertNode extends AbstractNode {

    public AlertNode(String id) {
        super(id);

        addInputPort("in");
    }

//    @Override
//    protected void onProcess(Message message) {
//
//        if (Objects.isNull(message)) {
//            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
//        }
//
//        // 키가 없으면
//        if(!message.hasKey("sensorId") || !message.hasKey("temperature")) {
//            System.out.println("[경고] 알 수 없는 센서 데이터");
//            return;
//        }
//
//        Object sensorId = message.get("sensorId");
//        Object temperature = message.get("temperature");
//
//        if(Objects.nonNull(sensorId) && Objects.nonNull(temperature)) {
//            System.out.printf("[경고] 센서 {%s} 온도 {%s}°C — 임계값 초과!%n", sensorId, temperature);
//        }
//    }

    // 9-5에서, 온도 모니터링 플로우에 습도 모니터링 추가해야 하는데 기존 onProcess는 온도밖에 처리 못 했으므로 if분기로 리팩토링함
    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        // 공통 키가 없으면
        if(!message.hasKey("sensorId") || !message.hasKey("timestamp") || !message.hasKey("unit")) {
            System.out.println("[경고] 알 수 없는 센서 데이터");
            return;
        }

        Object sensorId = message.get("sensorId");
        Object timestamp = message.get("timestamp");
        Object unit = message.get("unit");

        Object value = null;
        String typeName = "";

        if(message.hasKey("temperature")) {
            value = message.get("temperature");
            typeName = "온도";
        } else if (message.hasKey("humidity")) {
            value = message.get("humidity");
            typeName = "습도";
        } else {
            System.out.println("[경고] 알 수 없는 센서 데이터");
            return;
        }

        if(Objects.nonNull(sensorId) && Objects.nonNull(timestamp) && Objects.nonNull(unit) && Objects.nonNull(value)) {
            System.out.printf("[경고] 센서 {%s} %s {%s}%s — 임계값 초과!%n", sensorId, typeName, value, unit);
        }
    }
}
