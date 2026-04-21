package com.fbp.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.ModbusReaderNode;
import com.fbp.engine.node.ModbusWriterNode;
import com.fbp.engine.node.MqttPublisherNode;
import com.fbp.engine.node.MqttSubscriberNode;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.eclipse.paho.mqttv5.common.packet.MqttPublish;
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

    public ModbusReaderNode createReader(String id, int startAddress, int count, Map<String, Object> mapping) {
        Map<String, Object> config = new HashMap<>();
        config.put("host", "localhost");
        config.put("port", PORT);
        config.put("slaveId", 1);
        config.put("startAddress", startAddress);
        config.put("count", count);

        if(Objects.nonNull(mapping)) {
            config.put("requestMapping", mapping);
        }

        return new ModbusReaderNode(id, config);
    }

    public ModbusWriterNode createWriter(String id, int registerAddress) {
        Map<String, Object> config = new HashMap<>();
        config.put("host", "localhost");
        config.put("port", PORT);
        config.put("slaveId", 1);
        config.put("registerAddress", registerAddress);
        config.put("valueField", "temperature");
        config.put("scale", 10.0);

        return new ModbusWriterNode(id, config);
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
/*
2	다중 토픽 구독	와일드카드 토픽(sensor/+) 구독 시 여러 하위 토픽의 메시지를 수신
3	QoS 1 전달 보장	QoS 1로 발행한 메시지가 누락 없이 수신됨
4	재연결 테스트	Broker 재시작 후 SubscriberNode가 자동 재연결하여 메시지를 수신
 */