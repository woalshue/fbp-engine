package com.fbp.engine.metrics.collector;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 요구사항에 이벤트 종류가 여러가지임
// 노드 입출력 count/bytes, 처리 시간
// 연결 deliver count, 큐 적체, 드랍
// 도메인 필드 추출값
// 이벤트 타입을 enum으로 정의하고, 필요한 필드를 담는 구조로.
@Getter
public class MetricsEvent { // 이벤트 데이터

    public enum Type {
        NODE_IN, // 노드 입력 메시지
        NODE_OUT, // 노드 출력 메시지
        NODE_PROCESS, // 노드 처리 시간
        NODE_ERROR, // 노드 에러
        WIRE_DELIVER, // 연결 전달
        WIRE_DROP, // 연결 드랍
        DOMAIN_VALUE, // 도메인 센서값
        SENSOR_RAW,
        RULE_HIT, // 룰 hit 카운트
        FLOW_EVENT
    }

    private final Type type;
    private final String flowId;
    private final String nodeId;
    private final String wireId;
    private final String portName;
    private final long count;
    private final long bytes;
    private final long elapsedNanos;
    private final double domainValue;
    private final long timestamp;
    private final String sensorName;
    private final String location;
    private final String eventType;
    private final String changeSummary;
    private final String revision;

    private MetricsEvent(Builder builder) {
        this.type = builder.type;
        this.flowId = builder.flowId;
        this.nodeId = builder.nodeId;
        this.wireId = builder.wireId;
        this.portName = builder.portName;
        this.count = builder.count;
        this.bytes = builder.bytes;
        this.elapsedNanos = builder.elapsedNanos;
        this.domainValue = builder.domainValue;
        this.timestamp = System.currentTimeMillis();
        this.sensorName = builder.sensorName;
        this.location = builder.location;
        this.eventType = builder.eventType;
        this.changeSummary = builder.changeSummary;
        this.revision = builder.revision;
    }

    public static Builder builder(Type type) {
        return new Builder(type);
    }

    @RequiredArgsConstructor
    public static class Builder {
        private final Type type;
        private String flowId;
        private String nodeId;
        private String wireId;
        private String portName;
        private long count;
        private long bytes;
        private long elapsedNanos;
        private double domainValue;
        private String sensorName;
        private String location;
        private String eventType;
        private String changeSummary;
        private String revision;

        public Builder flowId(String flowId) {
            this.flowId = flowId;
            return this;
        }

        public Builder nodeId(String nodeId) {
            this.nodeId = nodeId;
            return this;
        }

        public Builder wireId(String wireId) {
            this.wireId = wireId;
            return this;
        }

        public Builder portName(String portaName) {
            this.portName = portaName;
            return this;
        }

        public Builder count(long count) {
            this.count = count;
            return this;
        }

        public Builder bytes(long bytes) {
            this.bytes = bytes;
            return this;
        }

        public Builder elapsedNanos(long elapsedNanos) {
            this.elapsedNanos = elapsedNanos;
            return this;
        }

        public Builder domainValue(double domainValue) {
            this.domainValue = domainValue;
            return this;
        }

        public MetricsEvent build() {
            return new MetricsEvent(this);
        }

        public Builder sensorName(String sensorName) {
            this.sensorName = sensorName;
            return this;
        }

        public Builder location(String location) {
            this.location = location;
            return this;
        }

        public Builder eventType(String eventType) {
            this.eventType = eventType;
            return this;
        }

        public Builder changeSummary(String changeSummary) {
            this.changeSummary = changeSummary;
            return this;
        }

        public Builder revision(String revision) {
            this.revision = revision;
            return this;
        }
    }
}