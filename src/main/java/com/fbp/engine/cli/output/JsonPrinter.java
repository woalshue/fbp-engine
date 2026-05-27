package com.fbp.engine.cli.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.extern.slf4j.Slf4j;

// JSON 형식 출력
@Slf4j
public class JsonPrinter {

    // static: 메모리에 딱 하나만 올려놓고 공유해서 쓰겠다 (싱글톤)
    // SerializationFeature.INDENT_OUTPUT: 직렬화 특성 중, 출력을 들여쓰기 하는 옵션 (Pretty Printing)
    private static final ObjectMapper objectMapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    public static void print(Object object) {
        try {
            System.out.println(objectMapper.writeValueAsString(object));
        } catch (Exception e) {
            log.error("[JsonPrinter] JSON 변환 실패: {}", e.getMessage());
        }
    }

    public static void print(String json) {
        try {
            // 이미 제이슨 문자열이면 pretty print
            Object parsed = objectMapper.readValue(json, Object.class);
            System.out.println(objectMapper.writeValueAsString(parsed));
        } catch (Exception e) {
            // 제이슨 파싱 실패 시 그대로 출력
            System.out.println(json);
        }
    }
}