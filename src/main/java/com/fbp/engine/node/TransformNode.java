package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.function.Function;

@Slf4j
public class TransformNode extends AbstractNode {

    private final Function<Message, Message> transformer;

    public TransformNode(String id, Function<Message, Message> transformer) {
        super(id);

        this.transformer = transformer;

        addInputPort("in");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {

        try {
            if (Objects.isNull(message)) {
                throw new IllegalArgumentException();
            }

            // 주입받은 람다식(message)을 통해 메시지 변환 수행
            Message result = this.transformer.apply(message);

            if (Objects.nonNull(result)) {
                send("out", result);
            }

            // 널이면 무시 (메시지 필터링 효과)
        } catch (Exception e) {
            log.error("[{}] Error during message transformation", getId(), e);
        }
    }
}
