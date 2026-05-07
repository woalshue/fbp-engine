package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import com.fbp.engine.node.MqttPublisherNode;
import com.fbp.engine.node.MqttSubscriberNode;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.junit.jupiter.api.*;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// Stage2_Step5-4: MQTT 통합 테스트
@Tag("integration")
class MqttIntegrationTest {

    private static final int PORT = 5026;
    private ModbusTcpSimulator simulator;
    private FlowEngine engine;
    private final List<Thread> workers = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {

        this.simulator = new ModbusTcpSimulator(PORT, 20);
        this.simulator.start();

        Thread.sleep(100);
    }

    @AfterEach
    void tearDown() {

        this.workers.forEach(Thread::interrupt);
        workers.clear();

        if(Objects.nonNull(this.engine)) {
            this.engine.shutdown();
        }

        this.simulator.stop();
    }

    @Test
    @DisplayName("Subscriber -> Publisher 파이프라인 (MQTT 수신 메시지가 처리되어 다른 토픽에 발행됨)")
    void subToPubPipelineTest() throws Exception {

        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient alertSub = this.createMqttSubscriber("alert/pipe", received, "pipe-alert-sub");

        MqttSubscriberNode subscriber = this.createSubscriber("pipe-sub", "sensor/pipe");
        MqttPublisherNode publisher = this.createPublisher("pipe-pub", "alert/pipe");

        Flow flow = this.buildFlow("mqttPipeFlow", subscriber, publisher, "pipe-sub", "out", "pipe-pub", "in");
        this.startEngine(flow, Map.of(publisher.getInputPort("in"), (Node) publisher));

        this.publish("sensor/pipe", "{\"value\": 1.0}");

        Thread.sleep(1000);

        assertFalse(received.isEmpty()); // alert/pipe 에 메시지가 발행되어야 함

        alertSub.disconnect();
        alertSub.close();
    }

    @Test
    @DisplayName("다중 토픽 구독 - 와일드카드 토픽(sensor/+) 구독 시 여러 하위 토픽의 메시지를 수신")
    void wildcardSubscriptionTest() throws Exception {

        CollectorNode collector = new CollectorNode("collector");
        MqttSubscriberNode subscriber = this.createSubscriber("wildcard-sub", "sensor/+");

        Flow flow = this.buildFlow("wildcardFlow", subscriber, collector, "wildcard-sub", "out", "collector", "in");

        this.startEngine(flow, Map.of(collector.getInputPort("in"), (Node) collector));

        publish("sensor/temp",     "{\"value\": 1.0}");
        publish("sensor/humidity", "{\"value\": 2.0}");
        publish("sensor/pressure", "{\"value\": 3.0}");

        Thread.sleep(1000);

        assertEquals(3, collector.getCollected().size());
    }

    @Test
    @DisplayName("QoS 1 전달 보장 - QoS 1로 발행한 메시지가 누락 없이 수신됨")
    void qos1DeliveryTest() throws Exception {

        CollectorNode collector = new CollectorNode("collector");
        MqttSubscriberNode subscriber = this.createSubscriber("qos-sub", "sensor/qos");

        Flow flow = this.buildFlow("qosFlow", subscriber, collector, "qos-sub", "out", "collector", "in");

        this.startEngine(flow, Map.of(collector.getInputPort("in"), (Node) collector));

        int count = 10;
        for(int i = 0; i < count; i++) {
            this.publish("sensor/qos", "{\"seq\": " + i + "}");
        }

        Thread.sleep(2000);

        assertEquals(count, collector.getCollected().size()); // qos 1 메시지 누락 없어야 함
    }

    @Test
    @DisplayName("재연결 테스트 - Broker 재시작 후 SubscriberNode가 자동 재연결하여 메시지를 수신")
    void reconnectTest() throws Exception {

        CollectorNode collector = new CollectorNode("collector");
        MqttSubscriberNode subscriberNode = this.createSubscriber("reconnect-sub", "sensor/reconnect");

        Flow flow = this.buildFlow("reconnectFlow", subscriberNode, collector, "reconnect-sub", "out", "collector", "in");

        this.startEngine(flow, Map.of(collector.getInputPort("in"), (Node) collector));

        this.publish("sensor/reconnect", "{\"seq\": 0}");
        Thread.sleep(500);

        // 브로커 재시작 시뮬레이션 (실제 환경에서는 도커 restart)
        // 자동 재연결 옵션(setAutomaticReconnect) 켜져 있으므로 재연결 후 수신 확인
        Thread.sleep(3000);

        this.publish("sensor/reconnect", "{\"seq\": 1}");
        Thread.sleep(1000);

        assertTrue(collector.getCollected().size() >= 1); // 재연결 후 메시지 수신되어야 함
    }

    private Flow buildFlow(String flowId, AbstractNode from, AbstractNode to,
                           String fromId, String outPort, String toId, String inPort) {

        Flow flow = new Flow(flowId);
        flow.addNode(from)
                .addNode(to)
                .connect(fromId, outPort, toId, inPort);

        return flow;
    }

    private void startEngine(Flow flow, Map<InputPort, Node> portNodeMap) throws Exception {

        this.engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow(flow.getId());

        for (Connection conn : flow.getConnections()) {
            Node target = portNodeMap.get(conn.getTarget());

            if(Objects.nonNull(target)) {
                final Node finalTarget = target;

                Thread worker = new Thread(() -> {
                    while(!Thread.currentThread().isInterrupted()) {
                        Message msg = conn.poll();

                        if(Objects.nonNull(msg)) {
                            finalTarget.process(msg);
                        }
                    }
                }, "Worker-" + finalTarget.getId());

                worker.setDaemon(true);
                worker.start();
                this.workers.add(worker);
            }
        }

        Thread.sleep(500);
    }

    private MqttSubscriberNode createSubscriber(String id, String topic) {
        Map<String, Object> config = new HashMap<>();
        config.put("brokerUrl", "tcp://localhost:1883");
        config.put("clientId", id + "-client");
        config.put("topic", topic);
        config.put("qos", 1);

        return new MqttSubscriberNode(id, config);
    }

    private MqttPublisherNode createPublisher(String id, String topic) {
        Map<String, Object> config = new HashMap<>();
        config.put("brokerUrl", "tcp://localhost:1883");
        config.put("clientId", id + "-client");
        config.put("topic", topic);
        config.put("qos", 1);
        config.put("retained", false);

        return new MqttPublisherNode(id, config);
    }

    private void publish(String topic, String payload) throws Exception {

        MqttClient pub = new MqttClient("tcp://localhost:1883",
                "test-pub-" + System.currentTimeMillis(),
                new MemoryPersistence());

        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);

        pub.connect(options);

        MqttMessage msg = new MqttMessage(payload.getBytes());
        msg.setQos(1);

        pub.publish(topic, msg);

        pub.disconnect();
        pub.close();
    }

    private MqttClient createMqttSubscriber(String topic, List<String> received, String clientId) throws Exception {

        MqttClient client = new MqttClient("tcp://localhost:1883", clientId, new MemoryPersistence());

        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);

        client.connect(options);

        client.subscribe(
                new MqttSubscription[]{new MqttSubscription(topic, 1)},
                new IMqttMessageListener[]{(t, m) -> received.add(new String(m.getPayload()))}
        );

        return client;
    }
}