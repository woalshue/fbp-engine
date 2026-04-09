package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class CollectorNode extends AbstractNode {

    private final List<Message> collected; // 수신한 메시지를 순서대로 저장하는 리스트

    public CollectorNode(String id) {
        super(id);
        this.collected = new ArrayList<>();

        addInputPort("in");
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        // 수신한 메시지를 리스트에 순서대로 저장
        // 통합 테스트 시 여러 스레드에서 접근할 수 있으므로 메서드 레벨에 동기화
        synchronized (this.collected) {
            this.collected.add(message);
        }
    }

    // 수신된 메시지 리스트 리턴
    // 불변 리스트로 반환
    public List<Message> getCollected() {
        synchronized (this.collected) {
            return Collections.unmodifiableList(new ArrayList<>(this.collected));
        }
    }
}
