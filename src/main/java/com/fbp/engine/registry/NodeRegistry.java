package com.fbp.engine.registry;

import com.fbp.engine.core.Node;

import java.util.*;

// 타입명 -> Factory 매핑, 노드 인스턴스 생성
// 노드 타입 이름("ThresholdFilter", "MqttSubscriber" 등)으로 노드 인스턴스를 생성할 수 있는 중앙 등록소
// 이후 FlowParser가 JSON에서 "type": "ThresholdFilter"를 읽었을 때, 이 레지스트리를 통해 노드를 생성
public class NodeRegistry {

    private final Map<String, NodeFactory> registry = new HashMap<>();

    public void register(String typeName, NodeFactory factory) {

        if (Objects.isNull(typeName) || typeName.isBlank()) {
            throw new NodeRegistryException("타입명이 null이거나 비어있습니다.");
        }

        if (Objects.isNull(factory)) {
            throw new NodeRegistryException("factory가 null입니다.");
        }

        // 한 타입에 대해 여러 Factory 허용 안 하는 걸로 (중복 등록 시도 시 예외 던짐)
        // 덮어쓰기는 실수로 기존 Factory가 사라질 수 있어 위험
        if (this.registry.containsKey(typeName)) {
            throw new NodeRegistryException(String.format("이미 등록된 타입입니다: %s", typeName));
        }

        this.registry.put(typeName, factory);
    }

    public Node create(String typeName, Map<String, Object> config) {

        if (Objects.isNull(typeName) || typeName.isBlank()) {
            throw new NodeRegistryException("타입명이 null이거나 비어있습니다.");
        }

        NodeFactory factory = this.registry.get(typeName);

        if (Objects.isNull(factory)) {
            throw new NodeRegistryException(String.format("등록되지 않은 타입입니다: %s", typeName));
        }

        try {
            return factory.create(config);
        } catch (NodeRegistryException e) {
            throw e;
        } catch (Exception e) {
            throw new NodeRegistryException(String.format("노드 생성 중 오류 발생: %s", typeName), e);
        }
    }

    public Set<String> getRegisteredTypes() {
        return Collections.unmodifiableSet(this.registry.keySet()); // 원본 손상 없게 해서 리턴
    }

    public boolean isRegistered(String typeName) {

        if (Objects.isNull(typeName) || typeName.isBlank()) {
            return false;
        }

        return this.registry.containsKey(typeName);
    }
}
/*
NodeRegistry
 ├── register(String typeName, NodeFactory factory)
 ├── create(String typeName, Map<String, Object> config) → Node
 ├── getRegisteredTypes() → Set<String>
 └── isRegistered(String typeName) → boolean
 */