package com.fbp.engine.core;

import com.fbp.engine.message.Message;

import java.util.Objects;

public class RuleExpression {

    private final String field; // 메시지 페이로드 키
    private final String operator; // 연산자
    private final Object value; // 비교 값 (Double 또는 String)

    public RuleExpression(String field, String operator, Object value) {
        this.field = field;
        this.operator = operator;
        this.value = value;
    }

    // 정적 메서드 (문자열 조건식을 파싱)
    public static RuleExpression parse(String expression) {

        // 파싱 전략:
        // 조건식을 공백 기준으로 분리: ["temperature", ">", "30.0"]
        // 첫 번째 토큰 → 메시지 페이로드 키
        // 두 번째 토큰 → 연산자
        // 세 번째 토큰 → 비교 값 (숫자 또는 문자열)

        if (Objects.isNull(expression) || expression.isBlank()) {
            throw new IllegalArgumentException("조건식이 null이거나 비어있습니다");
        }

        String[] parts = expression.trim().split("\\s+");

        if (parts.length != 3) {
            throw new IllegalArgumentException(String.format("조건식 형식이 올바르지 않습니다 : %s", expression));
        }

        String field = parts[0];
        String operator = parts[1];
        String rawValue = parts[2]; // 일단 String으로 받고

        if(!isValidOperator(operator)) {
            throw new IllegalArgumentException(String.format("지원하지 않는 연산자입니다 : %s", operator));
        }

        Object value;

        // 숫자면 Double, 아니면 String
        try {
            value = Double.parseDouble(rawValue); // String을 Double로 -> rawValue가 숫자면 예외 안 터지고 Double로 캐스팅 될 것임
        } catch (NumberFormatException e) {
            value = rawValue; // 예외 발생하면 그냥 String 그대로
        }

        return new RuleExpression(field, operator, value);
    }

    // 메시지에 대해 조건을 평가하여 결과 리턴
    // 지원할 연산자: >, >=, <, <=, ==, !=
    public boolean evaluate(Message message) {

        Object fieldValue = message.get(this.field);

        if (Objects.isNull(fieldValue)) {
            return false;
        }

        // 비교값이 숫자일 때
        if (this.value instanceof Double threshold) {

            // threshold는 RuleExpression의 필드 값인 '임계값'이 되는 값

            if (!(fieldValue instanceof Number)) { // 메시지에서 꺼낸 값이 숫자가 아니면 false 리턴
                return false;
            }

            double current = ((Number) fieldValue).doubleValue();

            return switch (this.operator) {
                case ">" -> current > threshold;
                case ">=" -> current >= threshold;
                case "<" -> current < threshold;
                case "<=" -> current <= threshold;
                case "==" -> current == threshold;
                case "!=" -> current != threshold;
                default -> false;
            };
        }

        // 비교값이 String일 때
        if (this.value instanceof String strValue) {

            if (!(fieldValue instanceof String)) {
                return false;
            }

            String current = fieldValue.toString();

            return switch (this.operator) {
                case "==" -> current.equals(strValue);
                case "!=" -> !current.equals(strValue);
                default -> false;
            };
        }

        return false;
    }

    // 헬퍼
    private static boolean isValidOperator(String operator) {
        return switch (operator) {
            case ">", ">=", "<", "<=", "==", "!=" -> true;
            default -> false;
        };
    }
}