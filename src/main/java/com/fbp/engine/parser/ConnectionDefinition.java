package com.fbp.engine.parser;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

import java.util.Objects;

// 연결 정의 (from node:port, to node:port)
@Getter
@JsonIgnoreProperties(ignoreUnknown = true)
public class ConnectionDefinition {

    private final String sourceNodeId;
    private final String sourcePort;
    private final String targetNodeId;
    private final String targetPort;
    private final String transport; // 연결 별 transport override ("local", "mqtt", null이면 플로우 기본값 사용)

    // 기본 생성자 (transport 없음 - 플로우 기본값 사용)
    public ConnectionDefinition(String from, String to) {
        this(from, to, null);
    }

    public ConnectionDefinition(String from, String to, String transport) {

        String[] source = this.parseEndPoint(from);
        String[] target = this.parseEndPoint(to);

        this.sourceNodeId = source[0];
        this.sourcePort = source[1];
        this.targetNodeId = target[0];
        this.targetPort = target[1];
        this.transport = transport;
    }

    // 역직렬화용 - InfluxDB에서 읽을 때 sourceNodeId/sourcePort 형식으로 저장됨
    @JsonCreator
    public ConnectionDefinition(
            @JsonProperty("sourceNodeId") String sourceNodeId,
            @JsonProperty("sourcePort") String sourcePort,
            @JsonProperty("targetNodeId") String targetNodeId,
            @JsonProperty("targetPort") String targetPort,
            @JsonProperty("transport") String transport) {

        this.sourceNodeId = sourceNodeId;
        this.sourcePort = sourcePort;
        this.targetNodeId = targetNodeId;
        this.targetPort = targetPort;
        this.transport = transport;
    }

    // lastIndexOf(':')로 마지막 콜론 기준 분리 -> 포트 이름에 : 이 포함되어도 문제 없도록 함
    private String[] parseEndPoint(String endpoint) {

        int lastColon = endpoint.lastIndexOf(':'); // 마지막 : 의 인덱스

        if (lastColon == -1 || lastColon == endpoint.length() - 1) { // -1이거나, 마지막 인덱스(전체길이-1) 이면
            throw new FlowParserException(String.format("잘못된 연결 형식입니다: %s", endpoint));
        }

        // 예시: sensor:out
        return new String[]{
                endpoint.substring(0, lastColon),
                endpoint.substring(lastColon + 1)
        };
    }

    // 연결 별 transport가 있으면 해당 값 사용, 없으면 플로우 기본값 사용
    public boolean isLocal() {
        return "local".equals(this.transport);
    }

    public boolean isMqtt() {
        return "mqtt".equals(this.transport);
    }
}