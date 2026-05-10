package com.fbp.engine.node;

import com.fbp.engine.core.RuleExpression;
import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Objects;
import java.util.function.Predicate;

// 라우팅 조건 정의 (필드, 연산자, 값 -> 포트명)
public class RoutingRule {

    private final RuleExpression condition;
    private final Predicate<Message> predicate;

    @Getter
    private final String targetPort;

    // 문자열 조건식 기반 생성자
    public RoutingRule(String field, String operator, Object value, String targetPort) {
        this.condition = RuleExpression.parse(field + " " + operator + " " + value);
        this.predicate = null;
        this.targetPort = targetPort;
    }

    // Predicate 기반 생성자
    public RoutingRule(Predicate<Message> predicate, String targetPort) {
        this.condition = null;
        this.predicate = predicate;
        this.targetPort = targetPort;
    }

    public boolean matches(Message message) {
        if(Objects.nonNull(this.predicate)) {
            return this.predicate.test(message);
        }

        if(Objects.nonNull(this.condition)) {
            return this.condition.evaluate(message);
        }

        return false;
    }
}