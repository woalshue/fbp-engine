package com.fbp.engine.metrics.collector;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.List;
import java.util.Map;

// 도메인 메트릭 추출 정의
@Getter
public class DomainMetricDefinition {

    private final String name; // 메트릭 이름 (예: "temperature")
    private final String sourceNodeId; // 추출할 노드 아이디
    private final String sourcePort; // 추출할 포트 이름
    private final String field; // 페이로드에서 추출할 필드명
    private final Map<String, String> tags; // 태그 정의
    private final List<String> windows; // 시간 윈도우["1m", "1h", "1d"]

    @JsonCreator
    public DomainMetricDefinition(
            @JsonProperty("name") String name,
            @JsonProperty("sourceNode") String sourceNodeId,
            @JsonProperty("sourcePort") String sourcePort,
            @JsonProperty("field") String field,
            @JsonProperty("tags") Map<String, String> tags,
            @JsonProperty("windows") List<String> windows) {

        this.name = name;
        this.sourceNodeId = sourceNodeId;
        this.sourcePort = sourcePort;
        this.field = field;
        this.tags = tags;
        this.windows = windows;
    }
}