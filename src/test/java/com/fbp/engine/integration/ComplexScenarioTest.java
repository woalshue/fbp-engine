package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.flow.SubFlowNode;
import com.fbp.engine.message.Message;
import com.fbp.engine.metrics.MeteredNode;
import com.fbp.engine.metrics.MetricsCollector;
import com.fbp.engine.node.*;
import com.fbp.engine.parser.JsonFlowParser;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import com.fbp.engine.registry.NodeRegistry;
import org.eclipse.paho.mqttv5.client.IMqttMessageListener;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// 복합 시나리오 통합 테스트
@Tag("integration")
class ComplexScenarioTest {

    private static final int MODBUS_PORT = 5030;
    private ModbusTcpSimulator simulator;
    private FlowEngine engine;
    private NodeRegistry registry;
    private FlowManager flowManager;

    @BeforeEach
    void setUp() throws Exception {

        this.simulator = new ModbusTcpSimulator(MODBUS_PORT, 20);
        this.simulator.start();
        Thread.sleep(100);

        this.registry = new NodeRegistry();
        this.registry.register("PrintNode", config -> new PrintNode((String) config.getOrDefault("id", "print")));
        this.registry.register("CollectorNode", config -> new CollectorNode((String) config.getOrDefault("id", "collector")));
        this.registry.register("FilterNode", config -> new FilterNode(
                (String) config.get("id"),
                (String) config.get("field"),
                ((Number) config.get("threshold")).doubleValue()
        ));

        this.engine = new FlowEngine();
        this.flowManager = new FlowManager(this.engine, this.registry);
    }

    @AfterEach
    void tearDown() {
        this.engine.shutdown();
        this.simulator.stop();
    }

    @Test
    @DisplayName("JSON 플로우 배포 - JSON 파일에서 플로우 정의 읽기 → 배포 → RUNNING 상태")
    void jsonFlowDeployTest() {

        String json = """
                {
                  "id": "json-flow",
                  "name": "JSON 배포 테스트",
                  "nodes": [
                    {"id": "print", "type": "PrintNode", "config": {"id": "print"}}
                  ],
                  "connections": []
                }
                """;

        JsonFlowParser parser = new JsonFlowParser();
        this.flowManager.deploy(parser.parse(json));

        assertEquals(FlowManager.FlowStatus.RUNNING, flowManager.getStatus("json-flow"));
    }

    @Test
    @DisplayName("MQTT→Rule→MQTT - MQTT 수신 → 규칙 적용 → 조건 충족 메시지만 MQTT 발행")
    void mqttToRuleToMqttTest() throws Exception {

        List<String> received = new CopyOnWriteArrayList<>();
        MqttClient alertSub = this.createMqttSubscriber("complex/alert", received, "complex-alert-sub");

        Map<String, Object> subConfig = new HashMap<>();
        subConfig.put("brokerUrl", "tcp://localhost:1883");
        subConfig.put("clientId", "complex-sub");
        subConfig.put("topic", "complex/sensor");
        subConfig.put("qos", 1);
        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub", subConfig);

        RuleNode rule = new RuleNode("rule", "temperature > 30.0");

        Map<String, Object> pubConfig = new HashMap<>();
        pubConfig.put("brokerUrl", "tcp://localhost:1883");
        pubConfig.put("clientId", "complex-pub");
        pubConfig.put("topic", "complex/alert");
        pubConfig.put("qos", 1);
        pubConfig.put("retained", false);
        MqttPublisherNode publisher = new MqttPublisherNode("pub", pubConfig);

        LogNode logger = new LogNode("log");

        Flow flow = new Flow("mqtt-rule-flow");
        flow.addNode(subscriber)
                .addNode(rule)
                .addNode(publisher)
                .addNode(logger)
                .connect("sub", "out", "rule", "in")
                .connect("rule", "match", "pub", "in")
                .connect("rule", "mismatch", "log", "in");

        this.engine.register(flow);
        this.engine.startFlow("mqtt-rule-flow");
        Thread.sleep(500);

        this.publish("complex/sensor", "{\"temperature\": 35.0}"); // match
        this.publish("complex/sensor", "{\"temperature\": 25.0}"); // mismatch
        Thread.sleep(500);

        assertEquals(1, received.size());

        alertSub.disconnect();
        alertSub.close();
    }

    @Test
    @DisplayName("동적 라우팅 - 센서 타입별로 서로 다른 처리 경로로 분기")
    void dynamicRoutingTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        DynamicRouterNode router = new DynamicRouterNode("router");
        CollectorNode tempCollector = new CollectorNode("temp-collector");
        CollectorNode humCollector = new CollectorNode("hum-collector");

        router.addRule(new RoutingRule("type", "==", "temperature", "tempPort"));
        router.addRule(new RoutingRule("type", "==", "humidity", "humPort"));

        Flow flow = new Flow("dynamic-routing-flow");
        flow.addNode(generator)
                .addNode(router)
                .addNode(tempCollector)
                .addNode(humCollector)
                .connect("generator", "out", "router", "in")
                .connect("router", "tempPort", "temp-collector", "in")
                .connect("router", "humPort", "hum-collector", "in");

        this.engine.register(flow);
        this.engine.startFlow("dynamic-routing-flow");

        generator.generate("type", "temperature");
        generator.generate("type", "humidity");
        Thread.sleep(300);

        assertEquals(1, tempCollector.getCollected().size());
        assertEquals(1, humCollector.getCollected().size());
    }

    @Test
    @DisplayName("에러 핸들링 - 처리 중 에러 발생 → 에러 플로우로 분기 → 로그 기록")
    void errorHandlingTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        CollectorNode errorCollector = new CollectorNode("error-collector");

        // 항상 예외를 던지는 노드
        AbstractNode errorNode = new AbstractNode("error-node") {

            {
                addInputPort("in");
                outputPorts.put("error", new ErrorPort());
            }

            @Override
            protected void onProcess(Message message) {
                throw new RuntimeException("강제 에러");
            }
        };

        Flow flow = new Flow("error-flow");
        flow.addNode(generator)
                .addNode(errorNode)
                .addNode(errorCollector)
                .connect("generator", "out", "error-node", "in")
                .connect("error-node", "error", "error-collector", "in");

        this.engine.register(flow);
        this.engine.startFlow("error-flow");

        generator.generate("value", 1);
        Thread.sleep(300);

        assertFalse(errorCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("서브플로우 - 서브플로우를 포함한 플로우가 정상 동작")
    void subFlowTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        FilterNode internalFilter = new FilterNode("internal-filter", "value", -1.0);

        Flow internalFlow = new Flow("internal-flow");
        internalFlow.addNode(internalFilter);

        SubFlowNode subFlow = new SubFlowNode("sub", internalFlow, "internal-filter", "internal-filter");
        CollectorNode collector = new CollectorNode("collector");

        Flow mainFlow = new Flow("subflow-flow");
        mainFlow.addNode(generator)
                .addNode(subFlow)
                .addNode(collector)
                .connect("generator", "out", "sub", "in")
                .connect("sub", "out", "collector", "in");

        this.engine.register(mainFlow);
        this.engine.startFlow("subflow-flow");

        generator.generate("value", 1);
        Thread.sleep(500);

        assertFalse(collector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("백프레셔 - 느린 소비자에서 큐 적체 → 백프레셔 전략 동작 확인")
    void backpressureTest() {

        DropNewestStrategy strategy = new DropNewestStrategy();
        BackpressureConnection conn = new BackpressureConnection("conn", 5, strategy);

        // 10개 메시지 전송 - 큐 용량 5개이므로 5개 드랍
        for(int i = 0; i < 10; i++) {
            conn.deliver(new Message(new HashMap<>(Map.of("seq", i))));
        }

        assertTrue(strategy.getDropCount() > 0);
        assertEquals(5, strategy.getDropCount());
        assertEquals(5, conn.getBufferSize());
    }

    @Test
    @DisplayName("MODBUS 연동 - 규칙 충족 시 MODBUS TCP 레지스터에 값 기록 (Socket 기반)")
    void modbusIntegrationTest() throws Exception {

        this.simulator.setRegister(0, 0);

        GeneratorNode generator = new GeneratorNode("generator");
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");

        Map<String, Object> writerConfig = new HashMap<>();
        writerConfig.put("host", "localhost");
        writerConfig.put("port", MODBUS_PORT);
        writerConfig.put("slaveId", 1);
        writerConfig.put("registerAddress", 0);
        writerConfig.put("valueField", "temperature");
        writerConfig.put("scale", 10.0);
        ModbusWriterNode writer = new ModbusWriterNode("writer", writerConfig);

        Flow flow = new Flow("modbus-flow");
        flow.addNode(generator)
                .addNode(rule)
                .addNode(writer)
                .connect("generator", "out", "rule", "in")
                .connect("rule", "match", "writer", "in");

        this.engine.register(flow);
        this.engine.startFlow("modbus-flow");

        generator.generate("temperature", 35.0);
        Thread.sleep(500);

        assertEquals(350, this.simulator.getRegister(0));
    }

    @Test
    @DisplayName("REST API 연동 - POST /flows로 플로우 배포, GET /flows로 확인, DELETE로 삭제")
    void restApiIntegrationTest() {

        // HttpApiServer는 RestApiIntegrationTest에서 별도로 테스트
        // 여기서는 FlowManager CRUD만 검증
        String json = """
                {
                  "id": "api-flow",
                  "name": "API 테스트",
                  "nodes": [
                    {"id": "print", "type": "PrintNode", "config": {"id": "print"}}
                  ],
                  "connections": []
                }
                """;

        JsonFlowParser parser = new JsonFlowParser();
        this.flowManager.deploy(parser.parse(json));

        assertTrue(this.flowManager.list().contains("api-flow"));
        assertEquals(FlowManager.FlowStatus.RUNNING, this.flowManager.getStatus("api-flow"));

        this.flowManager.remove("api-flow");
        assertFalse(this.flowManager.list().contains("api-flow"));
    }

    @Test
    @DisplayName("메트릭 수집 - 플로우 실행 후 GET /flows/{id}/metrics에서 처리량 확인")
    void metricsCollectionTest() {

        MetricsCollector collector = new MetricsCollector();

        GeneratorNode generator = new GeneratorNode("generator");
        MeteredNode meteredPrint = new MeteredNode(new PrintNode("print"), collector);

        // MeteredNode는 Node 인터페이스 구현 -> 직접 process() 호출
        generator.generate("value", 1);
        meteredPrint.process(new Message(new HashMap<>(Map.of("value", 1))));
        meteredPrint.process(new Message(new HashMap<>(Map.of("value", 2))));

        assertEquals(2, collector.getNodeMetrics("print").processed());
    }

    @Test
    @DisplayName("다중 플로우 - 3개 이상의 플로우를 동시에 배포 및 실행")
    void multipleFlowsTest() {

        for(int i = 1; i <= 3; i++) {
            String json = String.format("""
                    {
                      "id": "multi-flow-%d",
                      "name": "다중 플로우 %d",
                      "nodes": [
                        {"id": "print-%d", "type": "PrintNode", "config": {"id": "print-%d"}}
                      ],
                      "connections": []
                    }
                    """, i, i, i, i);

            this.flowManager.deploy(new JsonFlowParser().parse(json));
        }

        assertEquals(3, this.flowManager.list().size());

        for(int i = 1; i <= 3; i++) {
            assertEquals(FlowManager.FlowStatus.RUNNING, this.flowManager.getStatus("multi-flow-" + i));
        }
    }

    @Test
    @DisplayName("복합 시나리오 - MQTT → DynamicRouter → ThresholdRule/TimeWindowRule/CompositeRule → MODBUS/MQTT/SubFlow[Alert→FileWriter]")
    void complexScenarioTest() throws Exception {

        // 노드 구성

        // MQTT Subscriber (JSON Parser 역할 포함)
        Map<String, Object> subConfig = new HashMap<>();
        subConfig.put("brokerUrl", "tcp://localhost:1883");
        subConfig.put("clientId",  "complex-scenario-sub");
        subConfig.put("topic",     "complex/scenario");
        subConfig.put("qos", 1);
        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub", subConfig);

        // DynamicRouter
        DynamicRouterNode router = new DynamicRouterNode("router");
        router.addRule(new RoutingRule("type", "==", "threshold",  "thresholdPort"));
        router.addRule(new RoutingRule("type", "==", "timewindow", "timeWindowPort"));
        router.addRule(new RoutingRule("type", "==", "composite",  "compositePort"));

        // ThresholdFilterNode → ModbusWriterNode → ErrorHandlerNode
        ThresholdFilterNode thresholdRule = new ThresholdFilterNode("threshold-rule", "temperature", 30.0);

        Map<String, Object> writerConfig = new HashMap<>();
        writerConfig.put("host",            "localhost");
        writerConfig.put("port",            MODBUS_PORT);
        writerConfig.put("slaveId",         1);
        writerConfig.put("registerAddress", 0);
        writerConfig.put("valueField",      "temperature");
        writerConfig.put("scale",           10.0);
        ModbusWriterNode modbusWriter = new ModbusWriterNode("modbus-writer", writerConfig);

        CollectorNode retryTarget     = new CollectorNode("retry-target");
        ErrorHandlerNode errorHandler = new ErrorHandlerNode("error-handler", retryTarget, 3);

        // TimeWindowRuleNode → MqttPublisherNode
        TimeWindowRuleNode timeWindowRule = new TimeWindowRuleNode(
                "time-window-rule",
                msg -> {
                    Object temp = msg.get("temperature");
                    return temp instanceof Number n && n.doubleValue() > 30.0;
                },
                5000L, 3
        );

        Map<String, Object> pubConfig = new HashMap<>();
        pubConfig.put("brokerUrl", "tcp://localhost:1883");
        pubConfig.put("clientId",  "complex-scenario-pub");
        pubConfig.put("topic",     "alert/temp");
        pubConfig.put("qos", 1);
        pubConfig.put("retained", false);
        MqttPublisherNode mqttPublisher = new MqttPublisherNode("mqtt-publisher", pubConfig);

        // CompositeRuleNode → SubFlowNode[AlertNode] → FileWriterNode
        CompositeRuleNode compositeRule = new CompositeRuleNode("composite-rule", CompositeRuleNode.Operator.AND);
        compositeRule.addCondition("temperature", ">", 25.0);
        compositeRule.addCondition("humidity",    ">", 60.0);

        // SubFlowNode 내부: AlertNode만 (inputNodeId == outputNodeId)
        AlertNode alertNode = new AlertNode("alert");
        Flow internalFlow   = new Flow("alert-internal-flow");
        internalFlow.addNode(alertNode);
        SubFlowNode alertSubFlow = new SubFlowNode("alert-subflow", internalFlow, "alert", "alert");

        // FileWriterNode - SubFlowNode 외부에 연결
        String alertFilePath = "complex_scenario_alert.txt";
        FileWriterNode fileWriter = new FileWriterNode("file-writer", alertFilePath);

        CollectorNode normalCollector     = new CollectorNode("normal-collector");
        CollectorNode timeWindowCollector = new CollectorNode("time-window-collector");
        CollectorNode mismatchCollector   = new CollectorNode("mismatch-collector");

        // MQTT alert 수신 확인용
        List<String> mqttAlertReceived = new CopyOnWriteArrayList<>();
        MqttClient alertSub = createMqttSubscriber("alert/temp", mqttAlertReceived, "complex-alert-sub");

        // 플로우 구성

        simulator.setRegister(0, 0);

        Flow mainFlow = new Flow("complex-scenario-flow");
        mainFlow.addNode(subscriber)
                .addNode(router)
                .addNode(thresholdRule)
                .addNode(modbusWriter)
                .addNode(errorHandler)
                .addNode(timeWindowRule)
                .addNode(mqttPublisher)
                .addNode(compositeRule)
                .addNode(alertSubFlow)
                .addNode(fileWriter)
                .addNode(normalCollector)
                .addNode(timeWindowCollector)
                .addNode(mismatchCollector)
                // sub → router
                .connect("sub",              "out",            "router",               "in")
                // router → 각 규칙
                .connect("router",           "thresholdPort",  "threshold-rule",       "in")
                .connect("router",           "timeWindowPort", "time-window-rule",     "in")
                .connect("router",           "compositePort",  "composite-rule",       "in")
                // threshold → modbus → errorHandler
                .connect("threshold-rule",   "alert",          "modbus-writer",        "in")
                .connect("threshold-rule",   "normal",         "normal-collector",     "in")
                .connect("modbus-writer",    "result",         "error-handler",        "in")
                // timeWindow → mqtt
                .connect("time-window-rule", "alert",          "mqtt-publisher",       "in")
                .connect("time-window-rule", "pass",           "time-window-collector","in")
                // composite → subflow → fileWriter
                .connect("composite-rule",   "match",          "alert-subflow",        "in")
                .connect("alert-subflow",    "out",            "file-writer",          "in")
                .connect("composite-rule",   "mismatch",       "mismatch-collector",   "in");

        engine.register(mainFlow);
        engine.startFlow("complex-scenario-flow");
        Thread.sleep(500);

        // 메시지 발행

        // threshold 타입 - 온도 35도 → MODBUS 기록
        publish("complex/scenario",
                "{\"type\": \"threshold\", \"temperature\": 35.0, " +
                        "\"sensorId\": \"sensor-1\", \"timestamp\": 1234567890, \"unit\": \"°C\"}");

        // timewindow 타입 - 3번 발행 → MQTT 알림
        for (int i = 0; i < 3; i++) {
            publish("complex/scenario",
                    "{\"type\": \"timewindow\", \"temperature\": 35.0, " +
                            "\"sensorId\": \"sensor-2\", \"timestamp\": 1234567890, \"unit\": \"°C\"}");
        }

        // composite 타입 - 온도 26도 + 습도 65% → SubFlow → FileWriter
        publish("complex/scenario",
                "{\"type\": \"composite\", \"temperature\": 26.0, \"humidity\": 65.0, " +
                        "\"sensorId\": \"sensor-3\", \"timestamp\": 1234567890, \"unit\": \"°C\"}");

        Thread.sleep(2000);

        // 검증

        // ThresholdRule → MODBUS 기록 확인
        assertEquals(350, simulator.getRegister(0)); // MODBUS 레지스터에 350이 기록되어야 함

        // TimeWindowRule → MQTT 알림 확인
        assertFalse(mqttAlertReceived.isEmpty()); // MQTT alert/temp에 메시지가 발행되어야 함

        // CompositeRule → SubFlow → FileWriter 파일 생성 확인
        assertTrue(Files.exists(Path.of(alertFilePath))); // FileWriterNode가 파일을 생성해야 함

        alertSub.disconnect();
        alertSub.close();

        // 파일 정리
        Files.deleteIfExists(Path.of(alertFilePath));
    }

    // 헬퍼
    private void publish(String topic, String payload) throws Exception {

        MqttClient pub = new MqttClient(
                "tcp://localhost:1883",
                "complex-test-pub-" + System.nanoTime(),
                new MemoryPersistence());

        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        pub.connect(opts);

        MqttMessage msg = new MqttMessage(payload.getBytes());
        msg.setQos(1);
        pub.publish(topic, msg);
        pub.disconnect();
        pub.close();
    }

    // 헬퍼
    private MqttClient createMqttSubscriber(String topic, List<String> received, String clientId) throws Exception {

        MqttClient client = new MqttClient(
                "tcp://localhost:1883",
                clientId,
                new MemoryPersistence());

        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        client.connect(opts);
        client.subscribe(
                new MqttSubscription[]{new MqttSubscription(topic, 1)},
                new IMqttMessageListener[]{(t, m) -> received.add(new String(m.getPayload()))}
        );

        return client;
    }
}