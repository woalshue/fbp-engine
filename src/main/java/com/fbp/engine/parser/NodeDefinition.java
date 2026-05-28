package com.fbp.engine.parser;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.Map;
import java.util.Objects;

// 노드 정의 (id, type, config)
@Getter
public class NodeDefinition {

    private final String id;
    private final String type;
    private final Map<String, Object> config;
    private final String engine; // 분산 플로우에서 이 노드를 소유하는 엔진 ID (null = 단일 엔진)

    @JsonCreator
    public NodeDefinition(
            @JsonProperty("id") String id,
            @JsonProperty("type") String type,
            @JsonProperty("config") Map<String, Object> config,
            @JsonProperty("engine") String engine) {
        this.id = id;
        this.type = type;
        this.config = Objects.isNull(config) ? Map.of() : Map.copyOf(config);
        this.engine = engine;
    }

    public NodeDefinition(String id, String type, Map<String, Object> config) {
        this(id, type, config, null);
    }
}