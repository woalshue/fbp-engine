package com.fbp.engine.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

// HTTP 응답 유틸리티 (상태코드, 제이슨 직렬화)
// Object -> 제이슨 문자열 -> byte[] -> HTTP 응답 헤더 설정 -> 바이트 전송
public class ApiResponse {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    // 제이슨 응답 전송
    // HttpExchange는 HTTP 요청/응답을 담는 객체. 요청 정보도 있고, 응답을 쓸 수도 있는 통로도 있음
    public static void send(HttpExchange exchange, int statusCode, Object body) throws IOException {
        // body 객체(Map, DTO 등)를 제이슨 문자열로 변환
        String json = objectMapper.writeValueAsString(body);

        // UTF-8 바이트 배열로 변환 (HTTP는 바이트를 전송하기 때문)
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        // 응답 헤더에 Content-Type: application/json 을 설정함. 클라이언트가 응답을 제이슨으로 해석하도록 알려주는 것
        exchange.getResponseHeaders().set("Content-Type", "application/json");

        // HTTP 상태 코드와 응답 본문의 바이트 크기를 전송 (이 줄을 먼저 호출해야 이후에 본문을 쓸 수 있음)
        exchange.sendResponseHeaders(statusCode, bytes.length);

        // 응답 본문 스트림을 열어서 바이트를 씀
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    // 에러 응답 전송
    public static void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        send(exchange, statusCode, Map.of("message", message));
    }
}