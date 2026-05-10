package com.fbp.engine.parser;

import lombok.Getter;

import java.util.Map;
import java.util.Objects;

// 노드 정의 (id, type, config)
@Getter
public class NodeDefinition {

    private final String id;
    private final String type;
    private final Map<String, Object> config;

    public NodeDefinition(String id, String type, Map<String, Object> config) {
        this.id = id;
        this.type = type;
        this.config = Objects.isNull(config) ? Map.of() : Map.copyOf(config);
    }
}
