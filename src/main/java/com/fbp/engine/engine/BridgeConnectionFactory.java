package com.fbp.engine.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.TransportDefinition;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@RequiredArgsConstructor
public class BridgeConnectionFactory {

    private final MessageSerializer serializer;
    private final int bufferCapacity;

    // 플로우 별 풀 캐시 - 플로우 당 플 하나만 생성해서 공유
    private final Map<String, MqttClientPool> poolCache = new ConcurrentHashMap<>(); // flowId, pool

    public Connection create(ConnectionDefinition connDef, FlowDefinition flowDef) {

        String connId = connDef.getSourceNodeId() + "." + connDef.getSourcePort()
                + "_to_"
                + connDef.getTargetNodeId() + "." + connDef.getTargetPort();

        // 연결 별 transport 결정 (연결 별 override 우선, 없으면 플로우 기본값)
        boolean useMqtt;

        if(connDef.isMqtt()) {
            // 연결 별 명시적으로 mqtt
            useMqtt = true;
        } else if(connDef.isLocal()) {
            // 연결 별 명시적으로 local
            useMqtt = false;
        } else {
            // 연결 별 transport 없으면 플로우 기본값 사용
            useMqtt = flowDef.isMqttTransport();
        }

        if(!useMqtt) {
            log.debug("[BridgeConnectionFactory] LocalConnection 생성: {}", connId);
            return new LocalConnection(connId, this.bufferCapacity);
        }

        // transport.type == "mqtt" 이면 MqttBridgeConnection
        TransportDefinition transport = flowDef.getTransport();

        // 플로우 당 풀 하나만 생성해서 공유
        MqttClientPool pool = this.poolCache.computeIfAbsent(flowDef.getId(), id -> {
            try {
                return new MqttClientPool(
                        transport.getBroker(),
                        "fbp-" + id,
                        5, // 풀 사이즈
                        transport.getQos()
                );
            } catch (Exception e) {
                throw new RuntimeException("MqttClientPool 생성 실패: " + e.getMessage());
            }
        });

        try {
            // 토픽 네이밍: fbp/{flow-id}/{sourceNodeId}.{sourcePort_to_{targetNodeId}.{targetPort}
            // '->' 에서 '_to_' 로 변경
            String topic = String.format("fbp/%s/%s", flowDef.getId(), connId);

            log.info("[BridgeConnectionFactory] MqttBridgeConnection 생성: topic = {}", topic);

            return new MqttBridgeConnection(connId, topic, pool, this.serializer, this.bufferCapacity);
        } catch (Exception e) {
            throw new RuntimeException("MqttBridgeConnection 생성 실패: " + e.getMessage(), e);
        }
    }

    // 플로우 제거 시 풀도 정리
    public void removePool(String flowId) {
        MqttClientPool pool = this.poolCache.remove(flowId);

        if(Objects.nonNull(pool)) {
            pool.shutdown();
            log.info("[BridgeConnectionFactory] 플로우 '{}' 풀 정리 완료", flowId);
        }
    }

    public void shutdown() {
        this.poolCache.values().forEach(MqttClientPool::shutdown);
        this.poolCache.clear();
        log.info("[BridgeConnectionFactory] 전체 풀 정리 완료");
    }
}