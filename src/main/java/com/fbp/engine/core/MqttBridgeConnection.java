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

    @Getter
    private final String id;
    private final String topic;
    private final MqttClientPool pool;
    private final MessageSerializer serializer;
    private final BlockingQueue<Message> internalQueue;

    @Getter
    @Setter
    private InputPort target;

    private MetricsCollector metricsCollector;
    private String flowId;

    public MqttBridgeConnection(String id, String topic, MqttClientPool pool, MessageSerializer serializer, int bufferCapacity) throws Exception {
        this.id = id;
        this.topic = topic;
        this.pool = pool;
        this.serializer = serializer;
        this.internalQueue = new LinkedBlockingQueue<>(bufferCapacity);

        // sub 클라이언트 대여 후 구독 설정
        this.subscribe("구독");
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

        MqttClient pubClient = null;
        try {
            pubClient = this.pool.borrowPublisher();
            byte[] payload = this.serializer.serialize(message);

            MqttMessage mqttMessage = new MqttMessage(payload);
            mqttMessage.setQos(this.pool.getQos());

            pubClient.publish(this.topic, mqttMessage);

            // 메트릭 수집
            if(Objects.nonNull(this.metricsCollector)) {
                long bytes = message.toString().getBytes().length;
                this.metricsCollector.recordWireDeliver(this.flowId, this.id, bytes);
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