package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class MqttSubscriberNodeTest {

    private MqttSubscriberNode subscriber;
    private Map<String, Object> config;

    @BeforeEach
    void setUp() {
        config = new HashMap<>();
        config.put("brokerUrl", "tcp://localhost:1883");
        config.put("clientId", "test-subscriber");
        config.put("topic", "mqtt/topic");
        config.put("qos", 1);

        subscriber = new MqttSubscriberNode("sub-node", config);
    }

    // ========================= 단위 테스트 ================================

    @Test
    @DisplayName("포트 구성")
    void portConfigurationTest() {
        assertNotNull(this.subscriber.getOutputPort("out"));
    }

    @Test
    @DisplayName("초기 상태")
    void initStateTest() {
        assertFalse(this.subscriber.isConnected());
    }

    @Test
    @DisplayName("config 조회")
    void viewConfigTest() {
        assertEquals("tcp://localhost:1883", this.subscriber.getConfig("brokerUrl"));
    }

    @Test
    @DisplayName("JSON -> Message 변환")
    void jsonToMessageConvertTest() {
        // JSON 문자열을 수동으로 변환하는 내부 메서드가 올바른 Map을 반환 (리플렉션 또는 protected 메서드 테스트)

        String json = "{\"temperature\": 35.5, \"unit\": \"celsius\"}";

        Map<String, Object> result = this.subscriber.parsePayload(json);

        assertEquals(35.5, result.get("temperature"));
        assertEquals("celsius", result.get("unit"));
        assertFalse(result.containsKey("rawPayload"));
    }

    @Test
    @DisplayName("JSON 파싱 실패 처리")
    void jsonParsingFailTest() {
        // 잘못된 JSON이 들어왔을 때 "rawPayload" 키로 원본 문자열이 전달됨
        String invalidJson = "not_A_Json";

        Map<String, Object> result = this.subscriber.parsePayload(invalidJson);

        assertTrue(result.containsKey("rawPayload"));
        assertEquals("not_A_Json", result.get("rawPayload"));
    }

    // ========================= 통합 테스트 ================================

    @Test
    @Tag("integration")
    @DisplayName("Broker 연결 성공")
    void brokerConnectSuccessTest() {
        // initialize() 후 isConnected()가 true
        this.subscriber.initialize();

        assertTrue(this.subscriber.isConnected());

        this.subscriber.shutdown();
    }

    @Test
    @DisplayName("메시지 수신")
    void messageReceiveTest() throws Exception {
        // Broker에 publish 후 CollectorNode에서 메시지가 수신됨
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("testFlow1");
        flow.addNode(this.subscriber)
                .addNode(collector)
                .connect("sub-node", "out", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow1");

        Thread worker = createWorker(
                (LocalConnection) flow.getConnections().getFirst(),
                collector,
                "Worker-Collector"
        );

        worker.start();

        publishMessage("mqtt/topic","{\"temperature\": 25.0}"); // 외부에서 메시지 발행

        Thread.sleep(1000);

        List<Message> results = collector.getCollected();

        assertFalse(results.isEmpty()); // 메시지가 최소 1개 수신돼야함

        worker.interrupt();
        engine.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("토픽 정보 포함")
    void includeTopicInformationTest() throws Exception {
        // 수신한 FBP Message에 "topic" 키가 포함됨
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("testFlow2");
        flow.addNode(subscriber)
                .addNode(collector)
                .connect("sub-node", "out", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow2");

        Thread worker = createWorker(
                (LocalConnection) flow.getConnections().getFirst(),
                collector,
                "Worker-Collector"
        );

        worker.start();

        publishMessage("mqtt/topic", "{\"temperature\": 25.0}");

        Thread.sleep(1000);

        List<Message> results = collector.getCollected();
        assertFalse(results.isEmpty());
        assertTrue(results.getFirst().hasKey("topic"));
        assertEquals("mqtt/topic", results.getFirst().get("topic"));
    }

    @Test
    @Tag("integration")
    @DisplayName("shutdown 후 연결 해제")
    void shutdownDisconnectTest() {
        // shutdown() 후 isConnected()가 false
        this.subscriber.initialize();

        assertTrue(this.subscriber.isConnected());

        this.subscriber.shutdown();

        assertFalse(this.subscriber.isConnected());
    }

    // 헬퍼 메서드
    private void publishMessage(String topic, String payload) throws Exception {
        MqttClient publisher = new MqttClient(
                "tcp://localhost:1883",
                "test-publisher",
                new org.eclipse.paho.mqttv5.client.persist.MemoryPersistence()
        );
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);
        publisher.connect(options);

        MqttMessage msg = new MqttMessage(payload.getBytes());
        msg.setQos(1);
        publisher.publish(topic, msg);

        publisher.disconnect();
        publisher.close();
    }

    // 헬퍼 메서드
    private Thread createWorker(LocalConnection conn, CollectorNode node, String name) {
        return new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                Message msg = conn.poll();
                if (Objects.nonNull(msg)) {
                    node.process(msg);
                }
            }
        }, name);
    }
}