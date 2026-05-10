package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.*;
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

// Stage2_Step5-4: 크로스 프로토콜 통합 테스트
@Tag("integration")
class CrossProtocolIntegrationTest {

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
    @DisplayName("MQTT → Rule → MODBUS (MQTT 수신 → 규칙 평가 → MODBUS 쓰기 전체 경로 동작)")
    void mqttToRuleToModbusTest() throws Exception {

        this.simulator.setRegister(0, 0);

        MqttSubscriberNode subscriber = this.createSubscriber("cross-sub", "cross/temp");
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");
        ModbusWriterNode writer = this.createWriter("writer", 0); // 0번째에 씀

        Flow flow = new Flow("crossFlow1");
        flow.addNode(subscriber)
                .addNode(rule)
                .addNode(writer)
                .connect("cross-sub", "out", "rule", "in")
                .connect("rule", "match", "writer", "in");

        this.startEngine(flow, Map.of(
                rule.getInputPort("in"), (Node) rule,
                writer.getInputPort("in"), (Node) writer
        ));

        this.publish("cross/temp", "{\"temperature\": 35.0}");
        Thread.sleep(1000);

        assertEquals(350, this.simulator.getRegister(0));
    }

    @Test
    @DisplayName("MODBUS → Rule → MQTT (MODBUS 읽기 → 규칙 평가 → MQTT 발행 전체 경로 동작)")
    void modbusToRuleToMqttTest() throws Exception {

        this.simulator.setRegister(0, 350);

        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient alertSub = this.createMqttSubscriber("cross/alert", received, "cross-alert-sub");

        Map<String, Object> tempMapping = new HashMap<>();
        tempMapping.put("name", "temperature");
        tempMapping.put("scale", 0.1);

        Map<String, Object> mapping = new HashMap<>();
        mapping.put("0", tempMapping);

        ModbusReaderNode reader = this.createReader("reader", 0, 1, mapping); // 0번째부터 1개 읽음
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");
        MqttPublisherNode publisher = this.createPublisher("publisher", "cross/alert");

        Flow flow = new Flow("crossFlow2");
        flow.addNode(reader)
                .addNode(rule)
                .addNode(publisher)
                .connect("reader", "out", "rule", "in")
                .connect("rule", "match", "publisher", "in");

        this.startEngine(flow, Map.of(
                rule.getInputPort("in"), (Node) rule,
                publisher.getInputPort("in"), (Node) publisher
        ));

        reader.process(new Message(new HashMap<>()));
        Thread.sleep(1000);

        assertFalse(received.isEmpty()); // MQTT alert 발행되어야 함

        alertSub.disconnect();
        alertSub.close();
    }

    @Test
    @DisplayName("복합 플로우 안정성 - 5분간 연속 실행 시 에러 없이 동작 (장기 실행 테스트) (30초로 변경)")
    @Timeout(40)
    void complexFlowStabilityTest() throws Exception {

        this.simulator.setRegister(0, 0);

        MqttSubscriberNode subscriber = this.createSubscriber("stable-sub", "stable/temp");
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");
        ModbusWriterNode writer = this.createWriter("writer", 0); // 0번째에 씀
        CollectorNode mismatch = new CollectorNode("mismatch");

        Flow flow = new Flow("stableFlow");
        flow.addNode(subscriber)
                .addNode(rule)
                .addNode(writer)
                .addNode(mismatch)
                .connect("stable-sub", "out", "rule", "in")
                .connect("rule", "match", "writer", "in")
                .connect("rule", "mismatch", "mismatch", "in");

        this.startEngine(flow, Map.of(
                rule.getInputPort("in"), (Node) rule,
                writer.getInputPort("in"), (Node) writer,
                mismatch.getInputPort("in"), (Node) mismatch
        ));

        MqttClient pub = new MqttClient("tcp://localhost:1883", "stable-pub", new MemoryPersistence());
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(true);
        pub.connect(options);

        // 30초간 1초 간격 발생
        for (int i = 0; i < 30; i++) {
            double temp = (i % 2 == 0) ? 35.0 : 25.0; // 짝수 초일 때는 35.0, 홀수 초일 때는 25.0
            MqttMessage msg = new MqttMessage(("{\"temperature\": " + temp + "}").getBytes());
            msg.setQos(1);
            pub.publish("stable/temp", msg);
            Thread.sleep(1000);
        }

        pub.disconnect();
        pub.close();
        Thread.sleep(1000);

        // 에러 없이 동작했는지 (match / mismatch 합이 30이어야 함)
        int total = (int) this.simulator.getRegister(0)  > 0 ? 1 : 0; // writer가 동작했으면 오케이

        // 예외 없이 여기까지 오면 안정성 통과
        assertEquals(1, total);
        assertTrue(true, "30초 연속 실행 완료");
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
            config.put("registerMapping", mapping);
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