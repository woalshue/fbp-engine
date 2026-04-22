package com.fbp.engine.registry;

import com.fbp.engine.node.FilterNode;
import com.fbp.engine.node.PrintNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class NodeFactoryTest {

    private NodeRegistry registry;

    @BeforeEach
    void setUp() {
        this.registry = new NodeRegistry();
    }

    @Test
    @DisplayName("정상 생성 - config를 받아 올바른 노드 인스턴스 리턴")
    void normalCreateTest() {

        NodeFactory factory = config -> new PrintNode((String) config.get("id"));

        Map<String, Object> config = new HashMap<>();
        config.put("id", "print");

        assertNotNull(factory.create(config));
    }

    @Test
    @DisplayName("잘못된 config - 필수 설정이 누락된 config 전달 시 예외")
    void invalidConfigTest() {

        NodeFactory factory = config -> {
            String key = (String) config.get("key");

            if(Objects.isNull(key)) {
                throw new NodeRegistryException("key가 누락됐습니다.");
            }

            return new FilterNode("filter", key, 30.0);
        };

        assertThrows(NodeRegistryException.class, () -> {
            factory.create(new HashMap<>());
        });
    }

    @Test
    @DisplayName("람다 구현 - 함수형 인터페이스로 람다 기반 팩토리 등록 가능")
    void lambdaTest() {

        NodeFactory factory = config -> new PrintNode("print");

        this.registry.register("PrintNode", factory);

        assertNotNull(this.registry.create("PrintNode", new HashMap<>()));
    }
}