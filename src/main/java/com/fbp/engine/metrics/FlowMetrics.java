package com.fbp.engine.metrics;

import lombok.Getter;

import java.util.List;

// 플로우 전체 메트릭 집계
@Getter
public class FlowMetrics {

    private final String flowId;
    private final List<NodeMetrics.Snapshot> nodeMetrics;

    public FlowMetrics(String flowId, List<NodeMetrics.Snapshot> nodeMetrics) {
        this.flowId = flowId;
        this.nodeMetrics = List.copyOf(nodeMetrics);
    }

    public long getTotalProcessed() {
        return this.nodeMetrics.stream() // List를 스트림으로 변환
                .mapToLong(NodeMetrics.Snapshot::processed) // 각 스냅샷에서 processed 값(long) 추출
                .sum(); // 모든 값 합산
    }

    public long getTotalErrors() {
        return this.nodeMetrics.stream()
                .mapToLong(NodeMetrics.Snapshot::errors)
                .sum();
    }
}
