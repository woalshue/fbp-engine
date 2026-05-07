package com.fbp.engine.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public class JsonMessageSerializer implements MessageSerializer {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public byte[] serialize(Message message) {

        try {
            return this.objectMapper.writeValueAsBytes(message.getPayload());
        } catch (Exception e) {
            throw new SerializationException("메시지 직렬화 실패", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Message deserialize(byte[] bytes) {
        try {
            Map<String, Object> payload = this.objectMapper.readValue(bytes, Map.class);
            return new Message(payload);
        } catch (Exception e) {
            throw new SerializationException("메시지 역직렬화 실패", e);
        }
    }
}