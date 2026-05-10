package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
class ModbusReaderNodeTest {

    private static final int TEST_PORT = 5024;
    private ModbusTcpSimulator simulator;

    @BeforeEach
    void setUp() throws Exception {
        this.simulator = new ModbusTcpSimulator(TEST_PORT, 20);
        this.simulator.start();
    }

    @AfterEach
    void tearDown() {
        this.simulator.stop();
    }

    // =============================== 단위 테스트 ===============================

    @Test
    @DisplayName("포트 구성")
    void portConfigTest() {

        // getInputPort("trigger"), getOutputPort("out"), getOutputPort("error")가 null이 아님

        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());

        assertNotNull(reader.getInputPort("trigger"));
        assertNotNull(reader.getOutputPort("out"));
        assertNotNull(reader.getOutputPort("error"));
    }

    @Test
    @DisplayName("초기 상태")
    void initStateTest() {

        // 생성 직후 isConnected()가 false
        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());

        assertFalse(reader.isConnected());
    }

    @Test
    @DisplayName("config 확인")
    void configCheckTest() {

        // getConfig("host"), getConfig("slaveId") 등이 설정 값과 일치
        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());

        assertEquals("localhost", reader.getConfig("host"));
        assertEquals(TEST_PORT, reader.getConfig("port"));
        assertEquals(1, reader.getConfig("slaveId"));
        assertEquals(0, reader.getConfig("startAddress"));
        assertEquals(1, reader.getConfig("count"));
    }

    // =============================== 통합 테스트 ===============================

    @Test
    @Tag("integration")
    @DisplayName("연결 성공")
    void connectSuccessTest() {

        // initialize() 후 isConnected()가 true

        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());
        reader.initialize();
        assertTrue(reader.isConnected());

        reader.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("레지스터 읽기")
    void readRegisterTest() throws Exception {

        // trigger 메시지 전송 후 CollectorNode에서 레지스터 값이 포함된 메시지 수신

        this.simulator.setRegister(0, 250);

        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("testFlow");
        flow.addNode(reader)
                .addNode(collector)
                .connect("reader", "out", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow");

        Thread worker = this.createWorker((LocalConnection) flow.getConnections().getFirst(), collector, "Worker-Collector");
        worker.start();

        // 트리거 메시지 전송
        reader.process(new Message(new HashMap<>()));

        Thread.sleep(500);

        List<Message> results = collector.getCollected();
        assertFalse(results.isEmpty()); // 메시지가 수신돼야 함

        Message received = results.getFirst();
        Map<String, Object> registers = received.get("registers");
        assertEquals(250, ((Number) registers.get("0")).intValue());

        worker.interrupt();
        engine.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("registerMapping 적용")
    void applyRegisterMappingTest() throws Exception {

        // 매핑이 설정된 경우 의미 있는 키(temperature, humidity)로 변환됨

        this.simulator.setRegister(0, 250);
        this.simulator.setRegister(1, 600);

        Map<String, Object> tempMapping = new HashMap<>();
        tempMapping.put("name", "temperature");
        tempMapping.put("scale", 0.1);

        Map<String, Object> humidityMapping = new HashMap<>();
        humidityMapping.put("name", "humidity");
        humidityMapping.put("scale", 0.1);

        Map<String, Object> registerMapping = new HashMap<>();
        registerMapping.put("0", tempMapping);
        registerMapping.put("1", humidityMapping);

        Map<String, Object> config = this.createConfig();
        config.put("count", 2);
        config.put("registerMapping", registerMapping);

        ModbusReaderNode reader = new ModbusReaderNode("reader", config);
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("testFlow");
        flow.addNode(reader)
                .addNode(collector)
                .connect("reader", "out", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow");

        Thread worker = this.createWorker((LocalConnection) flow.getConnections().getFirst(), collector, "Worker-Collector");
        worker.start();

        reader.process(new Message(new HashMap<>()));
        Thread.sleep(500);

        List<Message> results = collector.getCollected();
        assertFalse(results.isEmpty());

        Message received = results.getFirst();
        assertEquals(25.0, (Double) received.get("temperature"));
        assertEquals(60.0, (Double) received.get("humidity"));

        worker.interrupt();
        engine.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("읽기 실패 시 에러 포트")
    void errorPortWhenReadFailTest() throws Exception {

        // 존재하지 않는 주소를 읽으면 "error" 포트로 에러 메시지 전달

        Map<String, Object> config = this.createConfig();
        config.put("startAddress", 50); // 시뮬 레지스터는 20개 -> 주소 50은 범위 초과

        ModbusReaderNode reader = new ModbusReaderNode("reader", config);
        CollectorNode collector = new CollectorNode("error-collector");

        Flow flow = new Flow("testFlow");
        flow.addNode(reader)
                .addNode(collector)
                .connect("reader", "error", "error-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow");


        Thread worker = this.createWorker((LocalConnection) flow.getConnections().getFirst(), collector, "Worker-Error");
        worker.start();

        reader.process(new Message(new HashMap<>()));
        Thread.sleep(500);

        List<Message> results = collector.getCollected();
        assertFalse(results.isEmpty());
        assertNotNull(results.getFirst().get("errorMessage"));

        worker.interrupt();
        engine.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("shutdown 후 연결 해제")
    void connectReleaseAfterShutdownTest() {

        ModbusReaderNode reader = new ModbusReaderNode("reader", this.createConfig());

        reader.initialize();
        assertTrue(reader.isConnected());

        reader.shutdown();
        assertFalse(reader.isConnected());
    }

    // 헬퍼메서드
    private Map<String, Object> createConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("host", "localhost");
        config.put("port", TEST_PORT);
        config.put("slaveId", 1);
        config.put("startAddress", 0);
        config.put("count", 1);

        return config;
    }

    private Thread createWorker(LocalConnection conn, CollectorNode collector, String name) {
        return new Thread(() -> {
            while(!Thread.currentThread().isInterrupted()) {
                Message msg = conn.poll();

                if(Objects.nonNull(msg)) {
                    collector.process(msg);
                }
            }
        }, name);
    }
}