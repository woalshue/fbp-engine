package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
class RuleExpressionTest {

    @Test
    @DisplayName("파싱 - 숫자 비교")
    void parsingNumberCompareTest() {
        // "temperature > 30.0" 파싱 후 evaluate()가 올바른 결과 반환
        RuleExpression ruleExpression = RuleExpression.parse("temperature > 30.0");
        Message msgMatch = new Message(new HashMap<>(Map.of("temperature", 35.5)));
        Message msgMismatch = new Message(new HashMap<>(Map.of("temperature", 25.3)));

        assertTrue(ruleExpression.evaluate(msgMatch));
        assertFalse(ruleExpression.evaluate(msgMismatch));
    }

    @Test
    @DisplayName("파싱 - 문자열 비교")
    void parsingStringCompareTest() {
        // "status == ON" 파싱 후 evaluate()가 올바른 결과 반환
        RuleExpression ruleExpression = RuleExpression.parse("status == ON");
        Message msgMatch = new Message(new HashMap<>(Map.of("status", "ON")));
        Message msgMismatch = new Message(new HashMap<>(Map.of("status", "OFF")));

        assertTrue(ruleExpression.evaluate(msgMatch));
        assertFalse(ruleExpression.evaluate(msgMismatch));
    }

    @ParameterizedTest
    @CsvSource({
            "val > 10, 15, true",
            "val >= 10, 10, true",
            "val < 10, 5, true",
            "val <= 10, 10, true",
            "val == 10, 10, true",
            "val != 10, 5, true"
    })
    @DisplayName("모든 연산자 >, >=, <, <=, ==, != 각각에 대해 올바른 비교")
    void allOperatorsTest(String expression, double inputValue, boolean expected) {
        RuleExpression ruleExpression = RuleExpression.parse(expression);
        Message msg = new Message(new HashMap<>(Map.of("val", inputValue)));

        assertEquals(expected, ruleExpression.evaluate(msg));
        log.info("[{}] val = {} | 연산 결과가 [{}]여야 함", expression, inputValue, expected);
    }

    @Test
    @DisplayName("잘못된 표현식 - 파싱 불가한 문자열에 대해 적절한 예외 발생")
    void invalidExpressionTest() {
        // 형식이 안 맞는 경우
        assertThrows(IllegalArgumentException.class, () -> {
            RuleExpression.parse("temperature >");
        });

        assertThrows(IllegalArgumentException.class, () -> {
            RuleExpression.parse("temp > 30 error");
        });

        // 지원하지 않는 연산자
        assertThrows(IllegalArgumentException.class, () -> {
            RuleExpression.parse("temp IN 30");
        });

        // null 또는 빈 문자열
        assertThrows(IllegalArgumentException.class, () -> {
            RuleExpression.parse(null);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            RuleExpression.parse(" ");
        });
    }

    @Test
    @DisplayName("필드 없음 - 메시지에 해당 필드가 없을 때의 동작 확인")
    void noFieldInMessageTest() {
        RuleExpression ruleExpression = RuleExpression.parse("temperature > 30.0");
        Message msg = new Message(new HashMap<>(Map.of("humidity", "23.4"))); // temperature 필드 없음

        boolean result = ruleExpression.evaluate(msg);

        assertFalse(result); // 필드 없는 경우 evaluate는 false 리턴해야 함
    }
}