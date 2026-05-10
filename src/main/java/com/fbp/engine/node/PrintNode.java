package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.DefaultInputPort;
import com.fbp.engine.core.InputPort;
import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Objects;

public class PrintNode extends AbstractNode {

    public PrintNode(String id) {
        // 부모 생성자에게 전달
        super(id);

        // 부모 메서드로 포트 생성 (this 전달 로직도 부모 안에 있음)
        addInputPort("in");
    }

    @Override
    protected void onProcess(Message message) {
        // 부모의 getId 호출해서 출력
        System.out.printf("[%s] %s%n", super.getId(), message.getPayload());
    }
}
