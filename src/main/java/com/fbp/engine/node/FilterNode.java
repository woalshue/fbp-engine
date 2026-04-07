package com.fbp.engine.node;

import com.fbp.engine.core.*;
import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Objects;

public class FilterNode implements Node {

    private final String id;
    private final String key;
    private final double threshold;

    @Getter
    private final InputPort inputPort;

    @Getter
    private final OutputPort outputPort;

    public FilterNode(String id, String key, double threshold) {
        this.id = id;
        this.key = key;
        this.threshold = threshold;

        this.inputPort = new DefaultInputPort("in", this);
        this.outputPort = new DefaultOutputPort("out");
    }

    @Override
    public String getId() {
        return this.id;
    }

    @Override
    public void process(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        // 키 존재 여부 확인
        if(!message.hasKey(this.key)) {
            return; // 키가 없으면 무시
        }

        // 제네릭 get 써서 값 가져옴
        Object value = message.get(this.key);

        // 데이터가 Number 타입(Double, Integer 등)일 것을 가정해서 doubleValue()로 비교
        if(value instanceof Number numberValue) {
            double currentVal = numberValue.doubleValue();

            // threshold 이상인 경우에만 OutputPort로 전달
            if(currentVal >= threshold) {
                this.outputPort.send(message);
            }
        }
    }
}
