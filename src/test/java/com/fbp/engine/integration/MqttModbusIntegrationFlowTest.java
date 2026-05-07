package com.fbp.engine.integration;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.*;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import lombok.extern.slf4j.Slf4j;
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

// Stage2_Step4-6
// MQTT↔MODBUS 통합 플로우
@Slf4j
@Tag("integration")
class MqttModbusIntegrationFlowTest {

    private static final int PORT = 5023;
    private ModbusTcpSimulator simulator;
    private FlowEngine engine;
    private List<Thread> workers;

    private MqttSubscriberNode subscriber;
    private RuleNode rule;
    private MqttPublisherNode publisher;
    private ModbusWriterNode writer;
    private CollectorNode matchCollector;
    private CollectorNode mismatchCollector;

    @BeforeEach
    void setUp() throws Exception {
        simulator = new ModbusTcpSimulator(PORT, 10);
        simulator.setRegister(0, 0);
        simulator.start();
        Thread.sleep(100);

        workers = new ArrayList<>();

        Map<String, Object> subConfig = new HashMap<>();
        subConfig.put("brokerUrl", "tcp://localhost:1883");
        subConfig.put("clientId", "integ-test-subscriber");
        subConfig.put("topic", "test/sensor/temp");
        subConfig.put("qos", 1);
        subscriber = new MqttSubscriberNode("sub-node", subConfig);

        rule = new RuleNode("rule-node", "temperature > 30.0");

        Map<String, Object> pubConfig = new HashMap<>();
        pubConfig.put("brokerUrl", "tcp://localhost:1883");
        pubConfig.put("clientId", "integ-test-publisher");
        pubConfig.put("topic", "test/alert/temp");
        pubConfig.put("qos", 1);
        pubConfig.put("retained", false);
        publisher = new MqttPublisherNode("pub-node", pubConfig);

        Map<String, Object> writerConfig = new HashMap<>();
        writerConfig.put("host", "localhost");
        writerConfig.put("port", PORT);
        writerConfig.put("slaveId", 1);
        writerConfig.put("registerAddress", 0);
        writerConfig.put("valueField", "temperature");
        writerConfig.put("scale", 10.0);
        writer = new ModbusWriterNode("writer-node", writerConfig);

        matchCollector = new CollectorNode("match-collector");
        mismatchCollector = new CollectorNode("mismatch-collector");
    }

    @AfterEach
    void tearDown() {
        this.workers.forEach(Thread::interrupt);
        this.engine.shutdown();
        this.simulator.stop();
    }

    @Test
    @DisplayName("MQTT 수신 → Rule 분기 (MQTT로 발행한 메시지가 RuleNode를 통해 올바르게 분기됨)")
    void mqttToRuleRoutingTest() throws Exception {

        Flow flow = new Flow("flow1");
        flow.addNode(this.subscriber)
                .addNode(this.rule)
                .addNode(this.matchCollector)
                .addNode(this.mismatchCollector)
                .connect("sub-node",  "out",      "rule-node",         "in")
                .connect("rule-node", "match",    "match-collector",   "in")
                .connect("rule-node", "mismatch", "mismatch-collector","in");

        startEngine(flow);

        publish("test/sensor/temp", "{\"temperature\": 35.0}"); // match
        publish("test/sensor/temp", "{\"temperature\": 25.0}"); // mismatch
        Thread.sleep(1000);

        assertEquals(1, matchCollector.getCollected().size());
        assertEquals(1, mismatchCollector.getCollected().size());
    }

    @Test
    @DisplayName("Rule match → MODBUS 쓰기 (규칙 만족 시 MODBUS 레지스터에 값이 기록됨)")
    void ruleMatchToModbusWriteTest() throws Exception {

        Flow flow = new Flow("flow2");
        flow.addNode(this.subscriber)
                .addNode(this.rule)
                .addNode(this.writer)
                .connect("sub-node", "out", "rule-node", "in")
                .connect("rule-node", "match", "writer-node", "in");

        startEngine(flow);

        publish("test/sensor/temp", "{\"temperature\": 35.0}");
        Thread.sleep(1000);

        assertEquals(350, simulator.getRegister(0));
    }

    @Test
    @DisplayName("Rule match → MQTT 알림 (규칙 만족 시 알림 토픽에 메시지가 발행됨)")
    void ruleMatchToMqttAlertTest() throws Exception {

        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient alertSubscriber = createSubscriber("test/alert/temp", received);

        Flow flow = new Flow("flow3");
        flow.addNode(subscriber).addNode(rule).addNode(publisher)
                .connect("sub-node",  "out",   "rule-node", "in")
                .connect("rule-node", "match", "pub-node",  "in");

        startEngine(flow);

        publish("test/sensor/temp", "{\"temperature\": 35.0}");
        Thread.sleep(1000);

        assertFalse(received.isEmpty(), "alert/temp에 메시지가 발행되어야 합니다.");

        alertSubscriber.disconnect();
        alertSubscriber.close();
    }

    @Test
    @DisplayName("End-to-End 흐름 (전체 파이프라인이 중단 없이 동작)")
    void endToEndTest() throws Exception {

        List<String> alertReceived = new CopyOnWriteArrayList<>();
        MqttClient alertSubscriber = this.createSubscriber("test/alert/temp", alertReceived);

        Flow flow = new Flow("flow4");
        flow.addNode(subscriber).addNode(rule).addNode(publisher).addNode(writer)
                .connect("sub-node",  "out",   "rule-node",   "in")
                .connect("rule-node", "match", "pub-node",    "in")
                .connect("rule-node", "match", "writer-node", "in");

        startEngine(flow);

        publish("test/sensor/temp", "{\"temperature\": 35.0}");
        Thread.sleep(1500);

        assertFalse(alertReceived.isEmpty(), "MQTT 알림 발행 확인");
        assertEquals(350, simulator.getRegister(0), "MODBUS 레지스터 기록 확인");

        alertSubscriber.disconnect();
        alertSubscriber.close();
    }


    private void startEngine(Flow flow) throws Exception {

        this.engine = new FlowEngine();
        this.engine.register(flow);
        this.engine.startFlow(flow.getId());

        for (Connection conn : flow.getConnections()) {
            for (var entry : Map.of(
                    rule.getInputPort("in"), rule,
                    matchCollector.getInputPort("in"), matchCollector,
                    mismatchCollector.getInputPort("in"), mismatchCollector,
                    publisher.getInputPort("in"), publisher,
                    writer.getInputPort("in"), writer
            ).entrySet()) {
                if (conn.getTarget() == entry.getKey()) {
                    Thread w = new Thread(() -> {
                        while (!Thread.currentThread().isInterrupted()) {
                            Message msg = conn.poll();
                            if (msg != null) entry.getValue().process(msg);
                        }
                    }, "Worker-" + entry.getValue().getId());
                    w.setDaemon(true);
                    w.start();
                    workers.add(w);
                }
            }
        }
        Thread.sleep(500); // 연결 안정화 대기
    }

    private void publish(String topic, String payload) throws Exception {
        MqttClient pub = new MqttClient("tcp://localhost:1883", "test-pub-" + System.currentTimeMillis(), new MemoryPersistence());
        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        pub.connect(opts);
        MqttMessage msg = new MqttMessage(payload.getBytes());
        msg.setQos(1);
        pub.publish(topic, msg);
        pub.disconnect();
        pub.close();
    }

    private MqttClient createSubscriber(String topic, List<String> received) throws Exception {
        MqttClient client = new MqttClient("tcp://localhost:1883", "test-sub-alert-" + System.currentTimeMillis(), new MemoryPersistence());
        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        client.connect(opts);
        IMqttMessageListener listener = (t, m) -> received.add(new String(m.getPayload()));
        client.subscribe(new MqttSubscription[]{new MqttSubscription(topic, 1)}, new IMqttMessageListener[]{listener});
        return client;
    }

}
/*
4	End-to-End 흐름	전체 파이프라인이 중단 없이 동작
 */