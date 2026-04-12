package com.fbp.engine.node;

import com.fbp.engine.message.Message;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.junit.jupiter.api.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class MqttPublisherNodeTest {

    private MqttPublisherNode publisher;
    private Map<String, Object> config;

    @BeforeEach
    void setUp() {
        this.config = new HashMap<>();
        config.put("brokerUrl", "tcp://localhost:1883");
        config.put("clientId", "test-publisher");
        config.put("topic", "alert/temp");
        config.put("qos", 1);
        config.put("retained", false);

        this.publisher = new MqttPublisherNode("pub-node", this.config);
    }

    @AfterEach
    void tearDown() {
        this.publisher.shutdown();
    }

    // ==================== 단위 테스트 ====================

    @Test
    @DisplayName("포트 구성")
    void portConfigurationTest() {
        // getInputPort("in")이 null이 아님
        assertNotNull(this.publisher.getInputPort("in"));
    }

    @Test
    @DisplayName("초기 상태")
    void initStateTest() {
        // 생성 직후 isConnected()가 false
        assertFalse(this.publisher.isConnected());
    }

    @Test
    @DisplayName("config 기본 토픽 조회")
    void configDefaultTopicViewTest() {
        // getConfig("topic")가 설정 값과 일치
        assertEquals("alert/temp", this.publisher.getConfig("topic"));
    }

    // ==================== 통합 테스트 ====================

    @Test
    @Tag("integration")
    @DisplayName("Broker 연결 성공")
    void brokerConnectSuccessTest() {
        // initialize() 후 isConnected()가 true
        this.publisher.initialize();
        assertTrue(this.publisher.isConnected());
    }

    @Test
    @Tag("integration")
    @DisplayName("메시지 발행")
    void messagePublishTest() throws Exception {
        // FBP Message를 process()로 보내면 Broker에서 수신됨 (별도 subscriber로 확인)
        this.publisher.initialize();

        // 수신 확인용 별도 subscriber
        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient subscriber = createSubscriber("alert/temp", received);

        Message message = new Message(new HashMap<>(Map.of("temperature", 35.0)));
        this.publisher.process(message);

        Thread.sleep(1000);

        // Broker에서 메시지가 수신돼야함
        assertFalse(received.isEmpty());

        subscriber.disconnect();
        subscriber.close();
    }

    @Test
    @Tag("integration")
    @DisplayName("동적 토픽")
    void dynamicTopicTest() throws Exception {
        // 메시지에 "topic" 키가 있으면 해당 토픽으로 발행됨

        // 현재 MqttPublisherNode의 onProcess()는 자신의 config 토픽 우선인 로직이라서, 자신의 config에 topic이 있으면 메시지의 topic 키를 무시함
        // 그래서 config에 topic이 없는 별도의 publisher로 테스트했음
        // 구현 요구사항에 모순이 있어서 그렇게 구현함

        // config에 topic이 없는 publisher 별도 생성
        Map<String, Object> noTopicConfig = new HashMap<>();
        noTopicConfig.put("brokerUrl", "tcp://localhost:1883");
        noTopicConfig.put("clientId", "test-publisher-no-topic");
        noTopicConfig.put("qos", 1);
        noTopicConfig.put("retained", false);

        MqttPublisherNode noTopicPublisher = new MqttPublisherNode("pub-no-topic", noTopicConfig);
        noTopicPublisher.initialize();

        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient subscriber = createSubscriber("dynamic/topic", received);

        // 메시지에 topic 키 포함
        Message message = new Message(new HashMap<>(Map.of(
                "temperature", 35.0,
                "topic", "dynamic/topic"
        )));
        noTopicPublisher.process(message);

        Thread.sleep(1000);

        // dynamic/topic 으로 메시지가 수신돼야함
        assertFalse(received.isEmpty());

        subscriber.disconnect();
        subscriber.close();
        noTopicPublisher.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("shutdown 후 연결 해제")
    void connectReleaseAfterShutdownTest() {
        // shutdown() 후 isConnected()가 false
        this.publisher.initialize();
        assertTrue(this.publisher.isConnected());

        this.publisher.shutdown();
        assertFalse(this.publisher.isConnected());
    }

    // 헬퍼 메서드
    private MqttClient createSubscriber(String topic, List<String> received) throws Exception {
        MqttClient subscriber = new MqttClient(
                "tcp://localhost:1883",
                "test-subscriber-" + topic.replace("/", "-"),
                new MemoryPersistence()
        );

        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);
        subscriber.connect(options);

        MqttSubscription subscription = new MqttSubscription(topic, 1);
        IMqttMessageListener listener = (receivedTopic, msg) ->
                received.add(new String(msg.getPayload()));

        subscriber.subscribe(new MqttSubscription[]{subscription}, new IMqttMessageListener[]{listener});

        return subscriber;
    }
}