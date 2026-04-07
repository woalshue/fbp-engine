package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

// PrintNode는 출력만 하고 끝 / LogNode는 출력 후 메시지를 그대로 전달하므로 체인 중간에 삽입 가능
public class LogNode extends AbstractNode {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    public LogNode(String id) {
        super(id);

        addInputPort("in");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {
        String now = LocalTime.now().format(FORMATTER);

        System.out.printf("[%s] [%s] %s%n", now, getId(), message.getPayload());

        send("out", message);
    }
}