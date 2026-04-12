package com.fbp.engine.practice.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;

import java.util.Map;
import java.util.UUID;

// 과제 2-2: Paho 라이브러리를 직접 사용하여 MQTT Broker에 연결하고, 토픽을 구독/발행하는 독립 테스트 프로그램을 작성
// FBP 엔진과 무관하게 라이브러리 사용법만 익히는 것이 목적
@Slf4j
public class MqttDirectTest {

    public static void main(String[] args) {

        String broker = "tcp://localhost:1883";
        String clientId = "test-client-" + UUID.randomUUID().toString().substring(0, 8);
        String topic = "mqtt/test";

        ObjectMapper objectMapper = new ObjectMapper();
        MqttClient client = null;

        try {
            client = new MqttClient(broker, clientId, new MemoryPersistence());

            MqttConnectionOptions options = new MqttConnectionOptions();
            options.setCleanStart(true);
            options.setConnectionTimeout(30);

            log.info("브로커 연결 중: {}", broker);
            client.connect(options);
            log.info("연결 성공");

            MqttSubscription subscription = new MqttSubscription(topic, 1);

            MqttSubscription[] subs = new MqttSubscription[]{subscription};

            org.eclipse.paho.mqttv5.client.IMqttMessageListener[] listeners =
                    new org.eclipse.paho.mqttv5.client.IMqttMessageListener[]{
                            (receivedTopic, msg) -> {
                                String payload = new String(msg.getPayload());
                                log.info("[수신] 토픽: {}", receivedTopic);
                                log.info("[수신] 내용: {}", payload);

                                try {
                                    Map<String, Object> data = objectMapper.readValue(payload, Map.class);
                                    log.info("[수신] 파싱된 데이터: {}", data.get("message"));
                                } catch (Exception e) {
                                    log.error("JSON 파싱 에러: {}", e.getMessage());
                                }
                            }
                    };

            client.subscribe(subs, listeners);

            Map<String, Object> sendData = Map.of(
                    "sender", "Jaemin",
                    "message", "Hello MQTT",
                    "timestamp", System.currentTimeMillis()
            );

            String jsonContent = objectMapper.writeValueAsString(sendData);
            MqttMessage message = new MqttMessage(jsonContent.getBytes());
            message.setQos(1);

            log.info("메시지 발행 중: {}", jsonContent);
            client.publish(topic, message);

            Thread.sleep(2000);

            client.disconnect();
            log.info("종료 및 브로커 연결 해제 완료");

        } catch (Exception e) {
            log.error("MQTT 테스트 중 오류 발생: {}", e.getMessage());
            e.printStackTrace();
        } finally {
            try {
                if (client != null) {
                    client.close();
                }
            } catch (Exception e) {
                log.error("클라이언트 종료 중 오류: {}", e.getMessage());
            }
        }
    }
}
