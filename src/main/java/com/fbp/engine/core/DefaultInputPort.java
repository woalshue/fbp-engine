package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Objects;

public class DefaultInputPort implements InputPort {

    private final String name;

    @Getter
    private final Node owner;

    // 생성 시 포트 이름과 소속 노드(owner) 받음
    public DefaultInputPort(String name, Node owner) {
        this.name = name;
        this.owner = owner;
    }

    @Override
    public String getName() {
        return this.name;
    }

    // Connection으로부터 메시지를 받으면 노드(owner)의 process() 호출
    // owner.process(message) 호출
    @Override
    public void receive(Message message) {

        // 메시지를 노드에게 전달하여 실제 로직을 수행하게 함
        if(Objects.nonNull(this.owner) && Objects.nonNull(message)) {

            // 메시지에 현재 포트의 이름을 달아줌
            Message taggedMessage = message.withSourcePort(this.name);

            // 포트 이름이 붙어 있는 메시지를 노드의 process로 전달
            this.owner.process(taggedMessage);
        }
    }
}
