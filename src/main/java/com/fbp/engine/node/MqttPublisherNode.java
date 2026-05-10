package com.fbp.engine.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.core.ProtocolNode;
import com.fbp.engine.message.Message;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
public class MqttPublisherNode extends ProtocolNode {

    private MqttClient client;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final String brokerUrl;
    private final String clientId;
    private final String topic; // 기본 발행 토픽
    private final int qos;
    private final boolean retained;

    // 에러 카운트 관리
    private final AtomicInteger errorCount = new AtomicInteger(0);

    public MqttPublisherNode(String id, Map<String, Object> config) {
        super(id, config);

        // 추출
        this.brokerUrl = (String) config.get("brokerUrl");
        this.clientId = (String) config.get("clientId");
        this.topic = (String) config.get("topic");
        this.qos = (int) config.getOrDefault("qos", 1);
        this.retained = (boolean) config.getOrDefault("retained", false);

        addInputPort("in");
    }

    // MqttClient 생성 → 연결 → 연결 상태 로그 출력
    @Override
    public void connect() throws Exception {
        try {
            // 생성
            this.client = new MqttClient(this.brokerUrl, this.clientId, new MemoryPersistence());

            MqttConnectionOptions options = new MqttConnectionOptions();
            options.setCleanStart(true);
            options.setAutomaticReconnect(true);

            // 연결
            this.client.connect(options);

            // 연결 상태 로그 출력
            log.info("[{}] MQTT Publisher 연결 성공: {}", getId(), this.brokerUrl);
        } catch (Exception e) {
            log.error("[{}] MQTT 연결 실패: {}", getId(), e.getMessage());
            this.errorCount.incrementAndGet();
            throw e; // 연결 실패는 중요한 오류니까 던짐
        }
    }

    // ① FBP Message 페이로드를 JSON 문자열로 변환
    // ② 발행 토픽 결정: 메시지에 "topic" 키가 있으면 그 값 사용, 없으면 config의 기본 토픽 사용
    // ③ MqttMessage 생성(QoS, retained 설정)
    // ④ client.publish(topic, mqttMessage)
    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            this.errorCount.incrementAndGet();
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        try {
            super.onProcess(message);

            Map<String, Object> payload = message.getPayload();

            // ① FBP Message 페이로드를 JSON 문자열로 변환
            String jsonContent = this.objectMapper.writeValueAsString(payload);

            // ② 발행 토픽 결정: 메시지에 "topic" 키가 있으면 그 값 사용, 없으면 config의 기본 토픽 사용
            // -> 요구사항 충돌로 인해 config 토픽 우선 사용하고, 없으면 메시지의 topic 키 사용하는 걸로 변경함
            String targetTopic = Objects.nonNull(this.topic) && !this.topic.isBlank()
                    ? this.topic
                    : (String) payload.get("topic");

            if (Objects.isNull(targetTopic) || targetTopic.isBlank()) {
                log.error("[{}] 발행할 토픽이 지정되지 않았습니다.", getId());
                this.errorCount.incrementAndGet();
                return;
            }

            // ③ MqttMessage 생성(QoS, retained 설정)
            MqttMessage mqttMessage = new MqttMessage(jsonContent.getBytes());
            mqttMessage.setQos(this.qos);
            mqttMessage.setRetained(this.retained);

            // ④ client.publish(topic, mqttMessage)
            this.client.publish(targetTopic, mqttMessage);
            log.debug("[{}] 메시지 발행 성공 -> 토픽: {}", getId(), targetTopic);
        } catch (Exception e) {
            // 에러 처리 - 발행 실패 시 로그 출력, 예외를 삼키지 않고 에러 카운트 관리
            log.error("[{}] 메시지 발행 중 에러 발생: {}", getId(), e.getMessage());

            this.errorCount.incrementAndGet();

            throw new RuntimeException(String.format("[%s] MQTT 발행 실패: ", getId()), e);
        }
    }

    // disconnect() - client.disconnect() → client.close()
    @Override
    public void disconnect() throws Exception {
        // 예외 터지면 삼키지 말고 그대로 ProtocolNode로 올리기

        if (Objects.nonNull(this.client)) {
            this.client.disconnect();
            this.client.close();
            log.info("[{}] MQTT Publisher 연결 해제 완료", getId());
        }
    }
}
