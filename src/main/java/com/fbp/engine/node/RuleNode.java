package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.RuleExpression;
import com.fbp.engine.message.Message;

import java.util.Objects;
import java.util.function.Predicate;

// 조건식을 평가하여 메시지의 경로를 결정하는 노드
// 입력 메시지 → [조건 평가] → 조건 만족: "match" 포트
//                         → 조건 불만족: "mismatch" 포트
public class RuleNode extends AbstractNode {

    private final Predicate<Message> condition;

    public RuleNode(String id, Predicate<Message> condition) {
        super(id);
        this.condition = condition;

        addInputPort("in");
        addOutputPort("match");
        addOutputPort("mismatch");
    }

    // 문자열 조건식 생성자 오버로딩
    public RuleNode(String id, String expression) {
        this(id, message -> RuleExpression.parse(expression).evaluate(message));
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        if (this.condition.test(message)) {
            send("match", message);
        } else {
            send("mismatch", message);
        }
    }
}