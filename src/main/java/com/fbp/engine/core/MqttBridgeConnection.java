package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import com.fbp.engine.metrics.collector.MetricsCollector;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

@Slf4j
public class MqttBridgeConnection implements Connection {

    public enum Mode {
        BOTH,           // 기존 동작 - 발행 + 구독 (단일 엔진 내 MQTT 브릿지)
        PUBLISH_ONLY,   // 엔진 경계 발행 측 (cross-engine publisher)
        SUBSCRIBE_ONLY  // 엔진 경계 구독 측 (cross-engine subscriber)
    }

    @Getter
    private final String id;
    private final String topic;
    private final MqttClientPool pool;
    private final MessageSerializer serializer;
    private final BlockingQueue<Message> internalQueue;
    private final Mode mode;

    @Getter
    @Setter
    private InputPort target;

    private MetricsCollector metricsCollector;
    private String flowId;

    public MqttBridgeConnection(String id, String topic, MqttClientPool pool, MessageSerializer serializer, int bufferCapacity) throws Exception {
        this(id, topic, pool, serializer, bufferCapacity, Mode.BOTH);
    }

    public MqttBridgeConnection(String id, String topic, MqttClientPool pool, MessageSerializer serializer, int bufferCapacity, Mode mode) throws Exception {
        this.id = id;
        this.topic = topic;
        this.pool = pool;
        this.serializer = serializer;
        this.internalQueue = new LinkedBlockingQueue<>(bufferCapacity);
        this.mode = mode;

        if (mode != Mode.PUBLISH_ONLY) {
            this.subscribe("구독");
        }
    }

    public void setMetricsCollector(MetricsCollector metricsCollector, String flowId) {
        this.metricsCollector = metricsCollector;
        this.flowId = flowId;
    }

    @Override
    public void deliver(Message message) {
        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        if (this.mode == Mode.SUBSCRIBE_ONLY) {
            return; // 구독 전용 연결 - 발행 불필요
        }

        MqttClient pubClient = null;
        try {
            pubClient = this.pool.borrowPublisher();

            // cross-engine publisher: 수신 측 RTT 계산을 위해 발행 시각 stamp
            Message outMessage = (this.mode == Mode.PUBLISH_ONLY)
                    ? message.withEntry("_fbp_publish_ts", System.currentTimeMillis())
                    : message;

            byte[] payload = this.serializer.serialize(outMessage);

            MqttMessage mqttMessage = new MqttMessage(payload);
            mqttMessage.setQos(this.pool.getQos());

            pubClient.publish(this.topic, mqttMessage);

            // 메트릭 수집
            if(Objects.nonNull(this.metricsCollector)) {
                long bytes = outMessage.toString().getBytes().length;
                this.metricsCollector.recordWireDeliver(this.flowId, this.id, bytes);
                if (this.mode == Mode.PUBLISH_ONLY) {
                    this.metricsCollector.recordCrossEnginePublish(this.flowId, this.id);
                }
            }

            log.debug("[MqttBridgeConnection] 메시지 발행: topic = {}", this.topic);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("pub 클라이언트 대여 중 인터럽트", e);
        } catch (Exception e) {
            throw new RuntimeException("메시지 발행 실패: " + e.getMessage(), e);
        } finally {
            if(Objects.nonNull(pubClient)) {
                this.pool.returnPublisher(pubClient);
            }
        }
    }

    @Override
    public Message poll() {

        try {
            return this.internalQueue.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    @Override
    public int getBufferSize() {
        return this.internalQueue.size();
    }

    @Override
    public void close() {

        MqttClient subClient = null;

        try {
            subClient = this.pool.borrowSubscriber();
            subClient.unsubscribe(this.topic);

            log.info("[MqttBridgeConnection] 구독 해지: topic = {}", this.topic);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

        } catch (Exception e) {
            log.warn("[MqttBridgeConnection] 구독 해지 실패: {}", e.getMessage());

        } finally {
            if(Objects.nonNull(subClient)) {
                this.pool.returnSubscriber(subClient);
            }
        }

        // 내부 큐 정리
        this.internalQueue.clear();
        log.debug("[MqttBridgeConnection] 내부 큐 정리 완료: id = {}", this.id);
    }

    @Override
    public void resubscribe() throws Exception {
        this.subscribe("재구독");
    }

    private void subscribe(String text) throws Exception {

        MqttClient subClient = null;

        try {
            subClient = this.pool.borrowSubscriber();
            subClient.subscribe(
                    new MqttSubscription[]{new MqttSubscription(this.topic, this.pool.getQos())},
                    new IMqttMessageListener[]{
                            (t, mqttMessage) -> {
                                try {
                                    Message message = this.serializer.deserialize(mqttMessage.getPayload());

                                    // cross-engine subscriber: RTT 계산
                                    if (this.mode == Mode.SUBSCRIBE_ONLY
                                            && message.hasKey("_fbp_publish_ts")
                                            && Objects.nonNull(this.metricsCollector)) {
                                        long publishTs = ((Number) message.get("_fbp_publish_ts")).longValue();
                                        long latencyMs = System.currentTimeMillis() - publishTs;
                                        this.metricsCollector.recordCrossEngineReceive(this.flowId, this.id, latencyMs);
                                    }

                                    this.internalQueue.offer(message);
                                    log.debug("[MqttBridgeConnection] 메시지 수신: topic = {}", t);
                                } catch (Exception e) {
                                    log.error("[MqttBridgeConnection] 메시지 역직렬화 실패: {}", e.getMessage());
                                }
                            }
                    }
            );

            log.info("[MqttBridgeConnection] {} 완료: topic = {}", text, this.topic);

        } catch (InterruptedException e) {
            // pool.borrowSubscriber()가 InterruptedException을 던지면 subClient가 널이라 finally에서 반납이 스킵되는 건 맞지만
            // 인터럽트 상태가 복원되지 않으므로
            Thread.currentThread().interrupt(); // 인터럽트 상태 복원
            throw e;
        } finally {
            if(Objects.nonNull(subClient)) {
                this.pool.returnSubscriber(subClient);
            }
        }
    }
}