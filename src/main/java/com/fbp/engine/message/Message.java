package com.fbp.engine.message;

import lombok.Getter;
import lombok.ToString;

import java.util.*;

@Getter
@ToString
public class Message {

    private final UUID id; // UUID
    private final Map<String, Object> payload;
    private final long timestamp;

    public Message(Map<String, Object> payload) {

        this.id = UUID.randomUUID(); // ID 자동 생성
        this.timestamp = System.currentTimeMillis(); // 타임스탬프 자동 기록

        // 페이로드 불변 복사
        if(Objects.isNull(payload)) {
            this.payload = Collections.emptyMap();
        } else {
            this.payload = Map.copyOf(payload);
        }
    }

    // 페이로드에서 키로 값을 꺼냄
    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        if(Objects.isNull(key) || key.isBlank()) {
            throw new IllegalArgumentException();
        }

        return (T) this.payload.get(key);
    }

//    @Override
//    public String toString() {
//        return "Message{" +
//                "id=" + id +
//                ", payload=" + payload +
//                ", timestamp=" + timestamp +
//                '}';
//    }

    // 기존 페이로드에 항목을 추가한 새 Message 리턴 (원본 불변)
    public Message withEntry(String key, Object value) {

        if(Objects.isNull(key) || key.isBlank() || Objects.isNull(value)) {
            throw new IllegalArgumentException();
        }

        // 기존 페이로드 복사하여 새로운 가변 맵 생성
        Map<String, Object> newPayload = new HashMap<>(this.payload);

        newPayload.put(key, value); // 새로운 항목 추가

        // 새 데이터 담은 새로운 Message 객체 생성해서 리턴
        // 생성자에서 다시 불변맵 처리 되어 불변성 유지됨
        return new Message(newPayload);
    }

    // 키 존재 여부 확인
    public boolean hasKey(String key) {

        if(Objects.isNull(key) || key.isBlank()) {
            throw new IllegalArgumentException();
        }

        return this.payload.containsKey(key);
    }

    // 특정 키를 제거한 새 Message 리턴
    public Message withoutKey(String key) {

        if(Objects.isNull(key) || key.isBlank()) {
            throw new IllegalArgumentException();
        }

        // 기존 페이로드 복사
        Map<String, Object> newPayload = new HashMap<>(this.payload);

        // 특정 키 제거
        newPayload.remove(key);

        // 새로운 Message 객체 리턴
        return new Message(newPayload);
    }
}
