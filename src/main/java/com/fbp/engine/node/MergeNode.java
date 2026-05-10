package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class MergeNode extends AbstractNode {

    // 각 입력에서 대기중인 메시지
    private Message pending1;
    private Message pending2;

    public MergeNode(String id) {
        super(id);

        addInputPort("in-1");
        addInputPort("in-2");
        addOutputPort("out");
    }

    @Override
    protected synchronized void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        // 포트 판별 (InputPort의 receive 메서드에서 넣어준 이름 확인)
        String source = message.getSourcePort();

        // 해당 필드에 이름 저장
        if("in-1".equals(source)) {
            this.pending1 = message;
        } else if("in-2".equals(source)) {
            this.pending2 = message;
        }

        // 양쪽 다 존재하면 병합하고 전송
        // 두 입력의 도착 시점이 다를 수 있음 -> 한 쪽만 도착하면 나머지를 기다려야 하며, 스레드 안정성도 고려 -> synchronized
        if(Objects.nonNull(this.pending1) && Objects.nonNull(this.pending2)) {
            Map<String, Object> mergedPayload = new HashMap<>();
            mergedPayload.putAll(this.pending1.getPayload());
            mergedPayload.putAll(this.pending2.getPayload());

            Message mergedMessage = new Message(mergedPayload);

            send("out", mergedMessage);

            // 초기화
            this.pending1 = null;
            this.pending2 = null;
        }
    }
}