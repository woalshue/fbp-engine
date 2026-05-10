package com.fbp.engine.engine;

import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.NodeDefinition;
import lombok.Getter;

import java.util.*;
import java.util.stream.Collectors;

// 현재 FlowDefinition과 새 FlowDefinition을 비교해서 diff를 계산
public class FlowPatch {

    @Getter
    private final List<NodeDefinition> nodesToAdd = new ArrayList<>();

    @Getter
    private final List<String> nodesToRemove = new ArrayList<>();

    @Getter
    private final List<ConnectionDefinition> wiresToAdd = new ArrayList<>();

    @Getter
    private final List<String> wiresToRemove = new ArrayList<>();

    @Getter
    private final Map<String, Map<String, Object>> configsToUpdate = new LinkedHashMap<>();

    // 현재 FlowDefinition과 새 FlowDefinition을 비교해서 diff를 계산
    public static FlowPatch diff(FlowDefinition current, FlowDefinition next) {

        FlowPatch patch = new FlowPatch();

        // 현재 노드 맵
        Map<String, NodeDefinition> currentNodes = current.getNodes().stream()
                .collect(Collectors.toMap(NodeDefinition::getId, n -> n));

        // 새 노드 맵
        Map<String, NodeDefinition> nextNodes = next.getNodes().stream()
                .collect(Collectors.toMap(NodeDefinition::getId, n -> n));

        // 추가된 노드
        for(String nodeId : nextNodes.keySet()) {
            if(!currentNodes.containsKey(nodeId)) {
                patch.nodesToAdd.add(nextNodes.get(nodeId));
            }
        }

        // 제거된 노드
        for(String nodeId : currentNodes.keySet()) {
            if(!nextNodes.containsKey(nodeId)) {
                patch.nodesToRemove.add(nodeId);
            }
        }

        // 설정 변경된 노드
        for(String nodeId : nextNodes.keySet()) {
            if(currentNodes.containsKey(nodeId)) {
                Map<String, Object> currentConfig = currentNodes.get(nodeId).getConfig();
                Map<String, Object> nextConfig = nextNodes.get(nodeId).getConfig();

                if(!currentConfig.equals(nextConfig)) {
                    patch.configsToUpdate.put(nodeId, nextConfig);
                }
            }
        }

        // 현재 연결 셋 (from:to 형식)
        Set<String> currentWires = current.getConnections().stream()
                .map(FlowPatch::wireKey)
                .collect(Collectors.toSet());

        // 새 연결 셋
        Set<String> nextWires = next.getConnections().stream()
                .map(FlowPatch::wireKey)
                .collect(Collectors.toSet());

        // 추가된 연결
        for(ConnectionDefinition connDef : next.getConnections()) {
            if(!currentWires.contains(wireKey(connDef))) {
                patch.wiresToAdd.add(connDef);
            }
        }

        // 제거된 연결
        for(ConnectionDefinition connDef : current.getConnections()) {
            if(!nextWires.contains(wireKey(connDef))) {
                patch.wiresToRemove.add(wireKey(connDef));
            }
        }

        return patch;
    }

    public boolean isEmpty() {
        return this.nodesToAdd.isEmpty() && this.nodesToRemove.isEmpty()
                && this.wiresToAdd.isEmpty() && this.wiresToRemove.isEmpty()
                && this.configsToUpdate.isEmpty();
    }

    // 연결 식별자 생성
    public static String wireKey(ConnectionDefinition connDef) {
        return connDef.getSourceNodeId() + "." + connDef.getSourcePort()
                + "_to_"
                + connDef.getTargetNodeId() + "." + connDef.getTargetPort();
    }
}
