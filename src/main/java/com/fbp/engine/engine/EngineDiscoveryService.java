package com.fbp.engine.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;

import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;

/**
 * MQTT retained 메시지 기반 엔진 발견 서비스.
 * - 시작 시 fbp/_engines/announce/{engineId}에 자기 정보를 retained publish
 * - 다른 엔진의 announce 구독
 * - 주기적 heartbeat publish / 수신으로 ONLINE/OFFLINE 감지
 */
@Slf4j
public class EngineDiscoveryService {

    private static final String ANNOUNCE_TOPIC_PREFIX = "fbp/_engines/announce/";
    private static final String HEARTBEAT_TOPIC_PREFIX = "fbp/_engines/heartbeat/";
    private static final long OFFLINE_THRESHOLD_MS = 45_000; // 45초 이상 heartbeat 없으면 OFFLINE

    private final String engineId;
    private final String host;
    private final int port;
    private final String brokerUrl;
    private final ObjectMapper mapper = new ObjectMapper();

    // 알려진 엔진: engineId → (EngineInfo, lastHeartbeatMs)
    private final Map<String, EngineInfo> knownEngines = new ConcurrentHashMap<>();
    private final Map<String, Long> lastHeartbeat = new ConcurrentHashMap<>();

    private MqttClient pubClient;
    private MqttClient subClient;
    private ScheduledExecutorService scheduler;

    public EngineDiscoveryService(String engineId, int port, String brokerUrl) {
        this.engineId = engineId;
        this.host = resolveHost();
        this.port = port;
        this.brokerUrl = brokerUrl;
    }

    public void start() throws Exception {
        String pubId = "fbp-discovery-pub-" + engineId;
        String subId = "fbp-discovery-sub-" + engineId;

        this.pubClient = createClient(pubId, true);
        this.subClient = createClient(subId, true);

        // 다른 엔진의 announce 및 heartbeat 구독
        this.subClient.subscribe(
                new MqttSubscription[]{
                        new MqttSubscription(ANNOUNCE_TOPIC_PREFIX + "+", 1),
                        new MqttSubscription(HEARTBEAT_TOPIC_PREFIX + "+", 1)
                },
                new IMqttMessageListener[]{
                        this::handleAnnounce,
                        this::handleHeartbeat
                }
        );

        // 자기 자신 announce (retained, QoS 1)
        this.publishAnnounce();

        // heartbeat 스케줄러 (10초 주기)
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "EngineDiscovery-" + engineId);
            t.setDaemon(true);
            return t;
        });
        this.scheduler.scheduleAtFixedRate(this::publishHeartbeat, 10, 10, TimeUnit.SECONDS);

        log.info("[EngineDiscovery] 시작 완료 - engineId={}, broker={}", engineId, brokerUrl);
    }

    public void stop() {
        if (this.scheduler != null) {
            this.scheduler.shutdown();
        }

        // OFFLINE 상태를 retained로 발행
        try {
            if (this.pubClient != null && this.pubClient.isConnected()) {
                Map<String, Object> payload = Map.of(
                        "engine_id", this.engineId,
                        "host", this.host,
                        "port", this.port,
                        "started_at", this.knownEngines.get(this.engineId).getStartedAt(),
                        "status", "OFFLINE"
                );
                byte[] bytes = this.mapper.writeValueAsBytes(payload);
                MqttMessage msg = new MqttMessage(bytes);
                msg.setRetained(true);
                msg.setQos(1);
                this.pubClient.publish(ANNOUNCE_TOPIC_PREFIX + this.engineId, msg);
            }
        } catch (Exception e) {
            log.warn("[EngineDiscovery] OFFLINE 발행 실패: {}", e.getMessage());
        }

        disconnectQuietly(this.pubClient);
        disconnectQuietly(this.subClient);
        log.info("[EngineDiscovery] 종료 완료");
    }

    public List<EngineInfo> listEngines() {
        List<EngineInfo> result = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (Map.Entry<String, EngineInfo> entry : knownEngines.entrySet()) {
            String eid = entry.getKey();
            EngineInfo info = entry.getValue();

            if (eid.equals(this.engineId)) {
                result.add(info.withStatus("SELF"));
            } else if ("OFFLINE".equals(info.getStatus())) {
                result.add(info.withStatus("OFFLINE"));
            } else {
                Long last = lastHeartbeat.get(eid);
                boolean online = last != null && (now - last) < OFFLINE_THRESHOLD_MS;
                result.add(info.withStatus(online ? "ONLINE" : "OFFLINE"));
            }
        }

        return result;
    }

    private void publishAnnounce() {
        try {
            Map<String, Object> payload = Map.of(
                    "engine_id", this.engineId,
                    "host", this.host,
                    "port", this.port,
                    "started_at", System.currentTimeMillis()
            );
            byte[] bytes = this.mapper.writeValueAsBytes(payload);

            MqttMessage msg = new MqttMessage(bytes);
            msg.setRetained(true);
            msg.setQos(1);
            this.pubClient.publish(ANNOUNCE_TOPIC_PREFIX + this.engineId, msg);

            // 자기 자신도 known에 등록
            EngineInfo self = new EngineInfo(
                    this.engineId, this.host, this.port, System.currentTimeMillis());
            this.knownEngines.put(this.engineId, self);
            this.lastHeartbeat.put(this.engineId, System.currentTimeMillis());

            log.info("[EngineDiscovery] Announce 발행 완료");
        } catch (Exception e) {
            log.error("[EngineDiscovery] Announce 발행 실패: {}", e.getMessage());
        }
    }

    private void publishHeartbeat() {
        try {
            Map<String, Object> payload = Map.of(
                    "engine_id", this.engineId,
                    "ts", System.currentTimeMillis()
            );
            byte[] bytes = this.mapper.writeValueAsBytes(payload);

            MqttMessage msg = new MqttMessage(bytes);
            msg.setQos(1);
            this.pubClient.publish(HEARTBEAT_TOPIC_PREFIX + this.engineId, msg);
            this.lastHeartbeat.put(this.engineId, System.currentTimeMillis());
        } catch (Exception e) {
            log.warn("[EngineDiscovery] Heartbeat 발행 실패: {}", e.getMessage());
        }
    }

    private void handleAnnounce(String topic, MqttMessage message) {
        if (message.getPayload() == null || message.getPayload().length == 0) {
            // 빈 retained → stale entry 제거
            String eid = topic.substring(ANNOUNCE_TOPIC_PREFIX.length());
            if (!eid.equals(this.engineId)) {
                this.knownEngines.remove(eid);
                this.lastHeartbeat.remove(eid);
                log.info("[EngineDiscovery] 엔진 제거 (announce cleared): {}", eid);
            }
            return;
        }

        try {
            EngineInfo info = this.mapper.readValue(message.getPayload(), EngineInfo.class);
            if (!info.getEngineId().equals(this.engineId)) {
                if ("OFFLINE".equals(info.getStatus())) {
                    // OFFLINE 상태 → knownEngines에 OFFLINE으로 업데이트, heartbeat 제거
                    this.knownEngines.put(info.getEngineId(), info.withStatus("OFFLINE"));
                    this.lastHeartbeat.remove(info.getEngineId());
                    log.info("[EngineDiscovery] 엔진 OFFLINE: {}", info.getEngineId());
                } else {
                    this.knownEngines.put(info.getEngineId(), info);
                    this.lastHeartbeat.put(info.getEngineId(), System.currentTimeMillis());
                    log.info("[EngineDiscovery] 엔진 발견: engineId={}, host={}:{}",
                            info.getEngineId(), info.getHost(), info.getPort());
                }
            }
        } catch (Exception e) {
            log.warn("[EngineDiscovery] Announce 파싱 실패: {}", e.getMessage());
        }
    }

    private void handleHeartbeat(String topic, MqttMessage message) {
        try {
            String eid = topic.substring(HEARTBEAT_TOPIC_PREFIX.length());
            if (!eid.equals(this.engineId)) {
                this.lastHeartbeat.put(eid, System.currentTimeMillis());
                log.debug("[EngineDiscovery] Heartbeat 수신: engineId={}", eid);
            }
        } catch (Exception e) {
            log.warn("[EngineDiscovery] Heartbeat 처리 실패: {}", e.getMessage());
        }
    }

    private MqttClient createClient(String clientId, boolean cleanStart) throws Exception {
        MqttClient client = new MqttClient(this.brokerUrl, clientId, new MemoryPersistence());
        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(cleanStart);
        opts.setAutomaticReconnect(true);
        client.connect(opts);
        return client;
    }

    private void disconnectQuietly(MqttClient client) {
        if (client != null) {
            try {
                if (client.isConnected()) client.disconnect();
                client.close();
            } catch (Exception ignored) {
            }
        }
    }

    private String resolveHost() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "localhost";
        }
    }
}