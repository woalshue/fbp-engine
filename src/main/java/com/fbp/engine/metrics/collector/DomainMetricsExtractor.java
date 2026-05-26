package com.fbp.engine.metrics.collector;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

// 도메인 메트릭 추출 - 정의된 노드/포트의 메시지에서 필드값 추출 (페이로드 필드 추출)
@Slf4j
public class DomainMetricsExtractor {

    // flowId -> List<DomainMetricDefinition>
    private final Map<String, List<DomainMetricDefinition>> definitions = new ConcurrentHashMap<>();
    private final MetricsQueue queue;

    public DomainMetricsExtractor(MetricsQueue queue) {
        this.queue = queue;
    }

    // 플로우 도메인 메트릭 정의 등록
    public void register(String flowId, List<DomainMetricDefinition> defs) {
        this.definitions.put(flowId, defs);
        log.info("[DomainMetricsExtractor] 등록: flowId = {}, 정의 수 = {}", flowId, defs.size());
    }

    // 프르로우 도메인 메트릭 정의 제거
    public void unregister(String flowId) {
        this.definitions.remove(flowId);
    }

    // 메시지 처리 시 호출 - 정의에 매칭되면 이벤트 발행
    public void extract(String flowId, String nodeId, String portName, Message message) {
        List<DomainMetricDefinition> defs = this.definitions.get(flowId);

        if (Objects.isNull(defs)) {
            return;
        }

        for (DomainMetricDefinition def : defs) {
            if (!def.getSourceNodeId().equals(nodeId)) {
                continue;
            }

            if (!def.getSourcePort().equals(portName)) {
                continue;
            }

            // 페이로드에서 필드 추출
            Object rawValue = message.get(def.getField());

            if (Objects.isNull(rawValue)) {
                continue;
            }

            double value;
            try {
                value = ((Number) rawValue).doubleValue();
            } catch (ClassCastException e) {
                log.warn("[DomainMetricsExtractor] 필드 타입 오류: field = {}, value = {}", def.getField(), rawValue);
                continue;
            }

            // 모든 태그 해석
            Map<String, String> resolvedTags = this.resolveTags(def.getTags(), message);

            // 태그에서 동적 태그 추출
            String location = resolvedTags.getOrDefault("location", "");

            // 이벤트 발행
            MetricsEvent event = MetricsEvent.builder(MetricsEvent.Type.DOMAIN_VALUE)
                    .flowId(flowId)
                    .nodeId(nodeId)
                    .portName(def.getName() + (location.isBlank() ? "" : ":" + location))
                    .domainValue(value)
                    .build();
            this.queue.offer(event);

            // DOMAIN_VALUE 이벤트와 함께 SENSOR_RAW 이벤트도 발행
            MetricsEvent rawEvent = MetricsEvent.builder(MetricsEvent.Type.SENSOR_RAW)
                    .flowId(flowId)
                    .nodeId(nodeId)
                    .sensorName(def.getName())
                    .location(location)
                    .domainValue(value)
                    .build();
            this.queue.offer(rawEvent);
        }
    }

    // 태그 전체 해석
    private Map<String, String> resolveTags(Map<String, String> tags, Message message) {
        if(Objects.isNull(tags)) {
            return Map.of();
        }

        Map<String, String> resolved = new HashMap<>();

        for (Map.Entry<String, String> entry : tags.entrySet()) {
            String tagValue = entry.getValue();

            if(tagValue.startsWith("field:")) {
                String fieldName = tagValue.substring(6);
                Object val = message.get(fieldName);
                resolved.put(entry.getKey(), Objects.nonNull(val) ? val.toString() : "");
            } else {
                resolved.put(entry.getKey(), tagValue);
            }
        }

        return resolved;
    }
}