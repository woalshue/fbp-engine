package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.Objects;

// SplitNode는 범용(이상/미만), ThresholdFilterNode는 IoT 특화(초과/이하)이며 포트 이름이 도메인을 반영
public class ThresholdFilterNode extends AbstractNode {

    private final String fieldName; // 비교 대상 필드명
    private final double threshold; // 임계값

    public ThresholdFilterNode(String id, String fieldName, double threshold) {
        super(id);
        this.fieldName = fieldName;
        this.threshold = threshold;

        addInputPort("in");
        addOutputPort("alert"); // 초과 시 내보낼 곳
        addOutputPort("normal"); // 이하 시 내보낼 곳
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        // 키 존재 여부 확인 (없으면 무시)
        if(!message.hasKey(this.fieldName)) {
            return;
        }

        Object value = message.get(this.fieldName);

        if(Objects.nonNull(value) && value instanceof Number numberValue) {

            double currentVal = numberValue.doubleValue();

            // 초과
            if(currentVal > this.threshold) {
                send("alert", message);
            } else { // 이하
                send("normal", message);
            }
        }
    }
}