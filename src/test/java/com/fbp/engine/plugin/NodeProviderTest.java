package com.fbp.engine.plugin;

import com.fbp.engine.node.PrintNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NodeProviderTest {

    @Test
    @DisplayName("getNodeDescriptors - 구현체가 올바른 NodeDescriptor 목록 리턴")
    void getNodeDescriptorsTest() {

        NodeProvider provider = this.createProvider();
        List<NodeDescriptor> descriptors = provider.getNodeDescriptors();

        assertFalse(descriptors.isEmpty());
        assertEquals("PrintNode", descriptors.getFirst().typeName());
    }

    @Test
    @DisplayName("빈 목록 - 노드를 제공하지 않는 Provider -> 빈 리스트 리턴")
    void emptyDescriptorsTest() {

        NodeProvider provider = List::of; // () -> List.of(); 와 동일
        List<NodeDescriptor> descriptors = provider.getNodeDescriptors();

        assertTrue(descriptors.isEmpty());
    }

    @Test
    @DisplayName("descriptor 정합성 - 리턴된 descriptor의 typeName, factory가 널이 아님")
    void descriptorIntegrityTest() {
        NodeProvider provider = this.createProvider();

        for (NodeDescriptor descriptor : provider.getNodeDescriptors()) {
            assertNotNull(descriptor.typeName());
            assertNotNull(descriptor.factory());
        }
    }

    private NodeProvider createProvider() {

        return () -> List.of(
                new NodeDescriptor(
                        "PrintNode",
                        "출력 노드",
                        PrintNode.class,
                        config -> new PrintNode("print")
                )
        );
    }
}