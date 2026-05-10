package com.fbp.engine.plugin;

import com.fbp.engine.node.PrintNode;

import java.util.List;

public class TestNodeProvider implements NodeProvider {

    @Override
    public List<NodeDescriptor> getNodeDescriptors() {
        return List.of(
                new NodeDescriptor(
                        "TestPrintNode",
                        "테스트 출력 노드",
                        PrintNode.class,
                        config -> new PrintNode("test-print")
                )
        );
    }
}