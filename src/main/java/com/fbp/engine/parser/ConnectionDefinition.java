package com.fbp.engine.parser;

import lombok.Getter;

import java.util.Objects;

// 연결 정의 (from node:port, to node:port)
@Getter
public class ConnectionDefinition {

    private final String sourceNodeId;
    private final String sourcePort;
    private final String targetNodeId;
    private final String targetPort;

    public ConnectionDefinition(String from, String to) {

        String[] source = this.parseEndPoint(from);
        String[] target = this.parseEndPoint(to);

        this.sourceNodeId = source[0];
        this.sourcePort = source[1];
        this.targetNodeId = target[0];
        this.targetPort = target[1];
    }

    // lastIndexOf(':')로 마지막 콜론 기준 분리 -> 포트 이름에 : 이 포함되어도 문제 없도록 함
    private String[] parseEndPoint(String endpoint) {

        int lastColon = endpoint.lastIndexOf(':'); // 마지막 : 의 인덱스

        if(lastColon == -1 || lastColon == endpoint.length() - 1) { // -1이거나, 마지막 인덱스(전체길이-1) 이면
            throw new FlowParserException(String.format("잘못된 연결 형식입니다: %s", endpoint));
        }

        // 예시: sensor:out
        return new String[] {
                endpoint.substring(0, lastColon),
                endpoint.substring(lastColon + 1)
        };
    }
}