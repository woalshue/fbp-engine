package com.fbp.engine.node;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fbp.engine.core.ProtocolNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttSubscription;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class MqttSubscriberNode extends ProtocolNode {

    private MqttClient client;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final String brokerUrl;
    private final String clientId;
    private final String topic;
    private final int qos;

    public MqttSubscriberNode(String id, Map<String, Object> config) {
        super(id, config);

        // 추출
        this.brokerUrl = (String) config.get("brokerUrl");
        this.clientId = (String) config.get("clientId");
        this.topic = (String) config.get("topic");
        this.qos = (int) config.getOrDefault("qos", 1);

        addOutputPort("out");
    }

    @Override
    public void connect() throws Exception {

        this.client = new MqttClient(this.brokerUrl, this.clientId, new MemoryPersistence());

        // 연결 옵션 설정
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);
        options.setAutomaticReconnect(true); // 자동 재연결 설정

        this.client.connect(options);
        log.info("[{}] MQTT Broker 연결 성공: {}", getId(), this.brokerUrl);

        // 구독 설정 / 콜백
        MqttSubscription subscription = new MqttSubscription(this.topic, this.qos);

        IMqttMessageListener listener = (receiveTopic, msg) -> {
            String payload = new String(msg.getPayload());
            Map<String, Object> messageData = this.parsePayload(payload); // 파싱 로직 메서드로 따로 추출함

            // "topic" 키에 수신 토픽 추가
            messageData.put("topic", receiveTopic);

            // "mqttTimestamp" 키에 수신 시각 추가
            messageData.put("mqttTimestamp", System.currentTimeMillis());

            // FBP Message를 생성하여 send("out", message)
            Message message = new Message(messageData);

            send("out", message);
        };

        this.client.subscribe(new MqttSubscription[]{subscription}, new IMqttMessageListener[]{listener});
        log.info("[{}] 토픽 구독 시작: {}", getId(), topic);
    }

    // disconnect() - client.disconnect() → client.close()
    @Override
    public void disconnect() throws Exception {
        // 예외 터지면 삼키지 말고 그대로 ProtocolNode로 올리기

        if (Objects.nonNull(this.client)) {
            this.client.disconnect();
            this.client.close();
            log.info("[{}] MQTT 연결 해제 완료", getId());
        }
    }

    // 헬퍼 메서드
    protected Map<String, Object> parsePayload(String payload) {
        Map<String, Object> messageData = new HashMap<>();

        try {
            // payload를 JSON 파싱하여 Map<String, Object>로 변환
            Map<String, Object> parsed = this.objectMapper.readValue(payload, Map.class);
            messageData.putAll(parsed);
        } catch (Exception e) {
            // 에러 처리 - JSON 파싱 실패 시 원본 payload를 "rawPayload" 키에 문자열로 넣어 전송
            log.error("[{}] JSON 파싱 실패 -> 원본 데이터 전송", getId());
            messageData.put("rawPayload", payload);
        }

        return messageData;
    }
}
