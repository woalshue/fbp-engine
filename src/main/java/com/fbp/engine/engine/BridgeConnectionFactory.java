package com.fbp.engine.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.TransportDefinition;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class BridgeConnectionFactory {

    private final MessageSerializer serializer;
    private final int bufferCapacity;
    private final MetricsCollector metricsCollector;

    // 플로우 별 풀 캐시 - 플로우 당 풀 하나만 생성해서 공유
    private final Map<String, MqttClientPool> poolCache = new ConcurrentHashMap<>(); // flowId, pool

    // cross-engine subscriber 전용 풀 (persistent session, cleanStart=false)
    private final Map<String, MqttClientPool> crossEngineSubPoolCache = new ConcurrentHashMap<>();

    public BridgeConnectionFactory(MessageSerializer serializer, int bufferCapacity) {
        this(serializer, bufferCapacity, null);
    }

    public BridgeConnectionFactory(MessageSerializer serializer, int bufferCapacity, MetricsCollector metricsCollector) {
        this.serializer = serializer;
        this.bufferCapacity = bufferCapacity;
        this.metricsCollector = metricsCollector;
    }

    public Connection create(ConnectionDefinition connDef, FlowDefinition flowDef) {

        String connId = connDef.getSourceNodeId() + "." + connDef.getSourcePort()
                + "_to_"
                + connDef.getTargetNodeId() + "." + connDef.getTargetPort();

        // 연결 별 transport 결정 (연결 별 override 우선, 없으면 플로우 기본값)
        boolean useMqtt;

        if (connDef.isMqtt()) {
            // 연결 별 명시적으로 mqtt
            useMqtt = true;
        } else if (connDef.isLocal()) {
            // 연결 별 명시적으로 local
            useMqtt = false;
        } else {
            // 연결 별 transport 없으면 플로우 기본값 사용
            useMqtt = flowDef.isMqttTransport();
        }

        if (!useMqtt) {
            log.debug("[BridgeConnectionFactory] LocalConnection 생성: {}", connId);
            return new LocalConnection(connId, this.bufferCapacity);
        }

        // transport.type == "mqtt" 이면 MqttBridgeConnection
        MqttClientPool pool = getOrCreatePool(flowDef);

        try {
            // 토픽 네이밍: fbp/{flow-id}/{sourceNodeId}.{sourcePort}_to_{targetNodeId}.{targetPort}
            String topic = String.format("fbp/%s/%s", flowDef.getId(), connId);

            log.info("[BridgeConnectionFactory] MqttBridgeConnection 생성: topic = {}", topic);

            return new MqttBridgeConnection(connId, topic, pool, this.serializer, this.bufferCapacity);
        } catch (Exception e) {
            throw new RuntimeException("MqttBridgeConnection 생성 실패: " + e.getMessage(), e);
        }
    }

    // cross-engine publisher 연결: 소스 노드가 이 엔진, 타겟 노드는 다른 엔진
    public Connection createCrossEnginePublisher(ConnectionDefinition connDef, FlowDefinition flowDef) {
        String connId = buildConnId(connDef);
        String topic = buildCrossEngineTopic(flowDef.getId(), connDef);
        MqttClientPool pool = getOrCreatePool(flowDef);
        try {
            MqttBridgeConnection conn = new MqttBridgeConnection(connId, topic, pool,
                    this.serializer, this.bufferCapacity, MqttBridgeConnection.Mode.PUBLISH_ONLY);
            if (Objects.nonNull(this.metricsCollector)) {
                conn.setMetricsCollector(this.metricsCollector, flowDef.getId());
            }
            log.info("[BridgeConnectionFactory] CrossEngine Publisher 생성: topic={}", topic);
            return conn;
        } catch (Exception e) {
            throw new RuntimeException("CrossEngine Publisher 생성 실패: " + e.getMessage(), e);
        }
    }

    // cross-engine subscriber 연결: 타겟 노드가 이 엔진, 소스 노드는 다른 엔진 (persistent session)
    public Connection createCrossEngineSubscriber(ConnectionDefinition connDef, FlowDefinition flowDef) {
        String connId = buildConnId(connDef);
        String topic = buildCrossEngineTopic(flowDef.getId(), connDef);
        String stablePrefix = "fbp-ce-" + flowDef.getId() + "-" + connDef.getSourceNodeId();
        MqttClientPool pool = this.crossEngineSubPoolCache.computeIfAbsent(
                flowDef.getId() + ":" + connId, key -> {
                    TransportDefinition transport = flowDef.getTransport();
                    try {
                        return new MqttClientPool(transport.getBroker(), stablePrefix,
                                1, transport.getQos(), false);
                    } catch (Exception e) {
                        throw new RuntimeException("CrossEngine SubPool 생성 실패: " + e.getMessage(), e);
                    }
                }
        );
        try {
            MqttBridgeConnection conn = new MqttBridgeConnection(connId, topic, pool,
                    this.serializer, this.bufferCapacity, MqttBridgeConnection.Mode.SUBSCRIBE_ONLY);
            if (Objects.nonNull(this.metricsCollector)) {
                conn.setMetricsCollector(this.metricsCollector, flowDef.getId());
            }
            log.info("[BridgeConnectionFactory] CrossEngine Subscriber 생성: topic={}", topic);
            return conn;
        } catch (Exception e) {
            throw new RuntimeException("CrossEngine Subscriber 생성 실패: " + e.getMessage(), e);
        }
    }

    private String buildConnId(ConnectionDefinition connDef) {
        return connDef.getSourceNodeId() + "." + connDef.getSourcePort()
                + "_to_"
                + connDef.getTargetNodeId() + "." + connDef.getTargetPort();
    }

    // cross-engine 토픽: fbp/{flowId}/{srcNode}.{srcPort}-{tgtNode}.{tgtPort}
    private String buildCrossEngineTopic(String flowId, ConnectionDefinition connDef) {
        return String.format("fbp/%s/%s.%s-%s.%s",
                flowId,
                connDef.getSourceNodeId(), connDef.getSourcePort(),
                connDef.getTargetNodeId(), connDef.getTargetPort());
    }

    private MqttClientPool getOrCreatePool(FlowDefinition flowDef) {
        return this.poolCache.computeIfAbsent(flowDef.getId(), id -> {
            TransportDefinition transport = flowDef.getTransport();
            try {
                return new MqttClientPool(
                        transport.getBroker(),
                        "fbp-" + id,
                        5,
                        transport.getQos()
                );
            } catch (Exception e) {
                throw new RuntimeException("MqttClientPool 생성 실패: " + e.getMessage(), e);
            }
        });
    }

    // 플로우 제거 시 풀도 정리
    public void removePool(String flowId) {
        MqttClientPool pool = this.poolCache.remove(flowId);
        if (Objects.nonNull(pool)) {
            pool.shutdown();
            log.info("[BridgeConnectionFactory] 플로우 '{}' 풀 정리 완료", flowId);
        }

        // cross-engine subscriber 풀도 정리
        this.crossEngineSubPoolCache.entrySet().removeIf(entry -> {
            if (entry.getKey().startsWith(flowId + ":")) {
                entry.getValue().shutdown();
                return true;
            }
            return false;
        });
    }

    public void shutdown() {
        this.poolCache.values().forEach(MqttClientPool::shutdown);
        this.poolCache.clear();
        this.crossEngineSubPoolCache.values().forEach(MqttClientPool::shutdown);
        this.crossEngineSubPoolCache.clear();
        log.info("[BridgeConnectionFactory] 전체 풀 정리 완료");
    }
}