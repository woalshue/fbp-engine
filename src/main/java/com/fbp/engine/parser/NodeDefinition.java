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

    @JsonCreator
    public NodeDefinition(
            @JsonProperty("id") String id,
            @JsonProperty("type") String type,
            @JsonProperty("config") Map<String, Object> config) {
        this.id = id;
        this.type = type;
        this.config = Objects.isNull(config) ? Map.of() : Map.copyOf(config);
    }
}