package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Slf4j
public class DeadLetterNode extends AbstractNode {

    private final List<Message> deadLetters = new ArrayList<>();

    public DeadLetterNode(String id) {
        super(id);

        addInputPort("in");
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        this.deadLetters.add(message);
        log.error("[{}] Dead Letter 수신: nodeId = {}, errorMessage = {}", getId(), message.get("nodeId"), message.get("errorMessage"));
    }

    public List<Message> getDeadLetters() {
        return Collections.unmodifiableList(this.deadLetters);
    }

    public int getDeadLetterCount() {
        return this.deadLetters.size();
    }
}
