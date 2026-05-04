package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

// 메시지 기반 동적 라우팅
@Slf4j
public class DynamicRouterNode extends AbstractNode {

    private static final String DEFAULT_PORT = "default";

    // 런타임 규칙 변경 지원을 위해 CopyOnWriteArrayList 사용
    private final CopyOnWriteArrayList<RoutingRule> rules = new CopyOnWriteArrayList<>();

    public DynamicRouterNode(String id) {
        super(id);

        addInputPort("in");
        addOutputPort(DEFAULT_PORT);
    }

    // 규칙 추가 (런타임에도 가능)
    public DynamicRouterNode addRule(RoutingRule rule) {
        this.rules.add(rule);

        // 해당 포트가 없으면 동적으로 추가
        if(Objects.isNull(getOutputPort(rule.getTargetPort()))) {
            addOutputPort(rule.getTargetPort());
        }

        return this;
    }

    // 규칙 제거 (런타임에도 가능)
    public DynamicRouterNode removeRule(RoutingRule rule) {
        this.rules.remove(rule);
        return this;
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        // 규칙이 없으면 default 포트로
        if(this.rules.isEmpty()) {
            log.debug("[{}] 규칙 없음 -> default 포트", getId());
            send(DEFAULT_PORT, message);
            return;
        }

        // 첫 번째 매칭 규칙의 포트로 전달
        for(RoutingRule rule : this.rules) {

            if(rule.matches(message)) {
                log.debug("[{}] 규칙 매핑 -> {}", getId(), rule.getTargetPort());
                send(rule.getTargetPort(), message);
                return;
            }
        }

        // 매칭 규칙 없으면 default 포트로
        log.debug("[{}] 매칭 규칙 없음 -> default 포트", getId());
        send(DEFAULT_PORT, message);
    }
}