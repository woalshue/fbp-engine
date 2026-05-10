package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.RuleExpression;
import com.fbp.engine.message.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

public class CompositeRuleNode extends AbstractNode {

    public enum Operator {
        AND, OR
    }

    private final List<Predicate<Message>> conditions = new ArrayList<>();
    private final Operator operator;

    public CompositeRuleNode(String id, Operator operator) {
        super(id);
        this.operator = operator;

        addInputPort("in");
        addOutputPort("match");
        addOutputPort("mismatch");
    }

    // Predicate 기반 조건 추가
    public CompositeRuleNode addCondition(Predicate<Message> condition) {
        this.conditions.add(condition);
        return this; // 메서드 체이닝
    }

    // 문자열 기반 조건 추가 (내부에서 RuleExpression으로 변환)
    public CompositeRuleNode addCondition(String field, String op, Object value) {
        // Object value 파라미터를 문자열 조건식으로 조립 한 다음에 파싱
        String expression = field + " " + op + " " + value;
        RuleExpression ruleExpression = RuleExpression.parse(expression);

        this.conditions.add(ruleExpression::evaluate); // message -> ruleExpression.evaluate(message)와 동일

        return this;
    }

    // AND: 모든 조건이 true여야 match
    // OR: 하나라도 true면 match
    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다");
        }

        if(this.conditions.isEmpty()) {
            send("mismatch", message);
            return;
        }

        boolean result = this.evaluate(message);

        if(result) {
            send("match", message);
        } else {
            send("mismatch", message);
        }
    }

    private boolean evaluate(Message message) {
        return switch (this.operator) {
            case AND -> this.conditions.stream()
                    .allMatch(condition -> condition.test(message));

            case OR -> this.conditions.stream()
                    .anyMatch(condition -> condition.test(message));
        };
    }
}