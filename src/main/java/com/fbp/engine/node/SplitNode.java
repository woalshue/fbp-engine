package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.Objects;

// FilterNode 와 차이 : FilterNode는 조건 미달 시 메시지를 버리지만, SplitNode는 "mismatch" 포트로 분기하여 전달
public class SplitNode extends AbstractNode {

    private final String key; // 비교 대상 필드명
    private final double threshold; // 분기 기준 임계값

    public SplitNode(String id, String key, double threshold) {
        super(id);
        this.key = key;
        this.threshold = threshold;

        addInputPort("in");
        addOutputPort("match");
        addOutputPort("mismatch");
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        // 키 존재 여부 확인
        if (!message.hasKey(this.key)) {
            return; // 키가 없으면 무시
        }

        Object value = message.get(this.key);

        if(Objects.nonNull(value) && value instanceof Number numberValue) {

            double currentVal = numberValue.doubleValue();

            // threshold 이상이면
            if(currentVal >= this.threshold) {
                send("match", message);
            } else {
                send("mismatch", message);
            }
        }
    }
}
