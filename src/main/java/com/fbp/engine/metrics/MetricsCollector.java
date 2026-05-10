package com.fbp.engine.metrics;

import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

// 노드/플로우 매트릭 수집 및 조회
public class MetricsCollector {

    // 메트릭 저장은 인메모리(ConcurrentHashMap)
    private final ConcurrentHashMap<String, NodeMetrics> metricsMap = new ConcurrentHashMap<>();

    // 처리 결과 기록
    public void recordProcessing(String nodeId, long elapsedNanos, boolean success) {
        this.metricsMap.computeIfAbsent(nodeId, NodeMetrics::new)
                .increment(elapsedNanos, success);

        // computeIfAbsent 없이 쓰면
//        NodeMetrics metrics = metricsMap.get(nodeId);
//        if (Objects.isNull(metrics)) {
//            metrics = new NodeMetrics(nodeId); // nodeId를 생성자에 넘김
//            metricsMap.put(nodeId, metrics);
//        }
//        metrics.increment(elapsedNanos, success);
    }

    // 노드 매트릭 조회
    public NodeMetrics.Snapshot getNodeMetrics(String nodeId) {
        NodeMetrics metrics = this.metricsMap.get(nodeId);

        if (Objects.isNull(metrics)) {
            return null;
        }

        return metrics.snapshot();
    }

    // 전체 노드 매트릭 조회
    public Collection<NodeMetrics.Snapshot> getAllMetrics() {
        return this.metricsMap.values().stream()
                .map(NodeMetrics::snapshot)
                .toList();
    }

    // 특정 노드 메트릭 리셋
    public void reset(String nodeId) {
        NodeMetrics metrics = this.metricsMap.get(nodeId);

        if (Objects.nonNull(metrics)) {
            metrics.reset();
        }
    }

    // 전체 노드 메트릭 리셋
    public void resetAll() {
        this.metricsMap.values().forEach(NodeMetrics::reset);
    }

    public boolean isRegistered(String nodeId) {
        return this.metricsMap.containsKey(nodeId);
    }
}