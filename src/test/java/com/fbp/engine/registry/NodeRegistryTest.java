package com.fbp.engine.registry;

import com.fbp.engine.node.FilterNode;
import com.fbp.engine.node.PrintNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NodeRegistryTest {

    private NodeRegistry registry;

    @BeforeEach
    void setUp() {
        this.registry = new NodeRegistry();
    }

    @Test
    @DisplayName("register + create (팩토리 등록 후 create()로 노드 인스턴스 생성)")
    void registerAndCreateTest() {
        this.registry.register("PrintNode", config -> new PrintNode("print"));

        assertNotNull(this.registry.create("PrintNode", new HashMap<>()));
    }

    @Test
    @DisplayName("미등록 타입 create - 등록되지 않은 타입으로 create() 호출 시 NodeRegistryException")
    void unregisteredTypeCreateTest() {

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.create("NoRegisterType", new HashMap<>());
        });
    }

    @Test
    @DisplayName("중복 등록 처리 - 동일 타입명으로 두 번 등록 시 NodeRegistryException")
    void duplicateRegisterTest() {

        this.registry.register("PrintNode", config -> new PrintNode("print"));

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.register("PrintNode", config -> new PrintNode("print2"));
        });
    }

    @Test
    @DisplayName("getRegisteredTypes - 등록된 타입 목록이 정확히 반환됨")
    void getRegisteredTypesTest() {

        this.registry.register("PrintNode", config -> new PrintNode("print"));
        this.registry.register("FilterNode", config -> new FilterNode("filter", "temperature", 30.0));

        assertTrue(this.registry.getRegisteredTypes().contains("PrintNode"));
        assertTrue(this.registry.getRegisteredTypes().contains("FilterNode"));
        assertEquals(2, this.registry.getRegisteredTypes().size());
    }

    @Test
    @DisplayName("config 전달 - create 시 전달한 config가 노드에 올바르게 적용됨")
    void configToNodeTest() {

        this.registry.register("FilterNode", config -> {
            String key = (String) config.get("key");
            double threshold = (double) config.get("threshold");
            return new FilterNode("filter", key, threshold);
        });

        Map<String, Object> config = new HashMap<>();
        config.put("key", "temperature");
        config.put("threshold", 30.0);

        FilterNode filterNode = (FilterNode) this.registry.create("FilterNode", config);

        assertNotNull(filterNode);
    }

    @Test
    @DisplayName("isRegistered (등록된 타입 -> true, 미등록 -> false)")
    void isRegisteredTest() {

        this.registry.register("PrintNode", config -> new PrintNode("print"));

        assertTrue(this.registry.isRegistered("PrintNode"));
        assertFalse(this.registry.isRegistered("NoRegister"));
    }

    @Test
    @DisplayName("null/빈 타입명 - null 또는 빈 문자열로 등록/조회 시 적절한 예외")
    void nullOrBlankTypeNameTest() {

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.register(null, config -> new PrintNode("print"));
        });

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.register("", config -> new PrintNode("print"));
        });

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.create(null, new HashMap<>());
        });

        assertThrows(NodeRegistryException.class, () -> {
            this.registry.create("", new HashMap<>());
        });
    }
}