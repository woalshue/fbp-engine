package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import org.junit.jupiter.api.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class ModbusWriterNodeTest {

    private static final int TEST_PORT = 5022;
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
        // getInputPort("in")이 null이 아님
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());

        assertNotNull(writer.getInputPort("in"));
    }

    @Test
    @DisplayName("초기 상태")
    void initStateTest() {
        // 생성 직후 isConnected()가 false
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());

        assertFalse(writer.isConnected());
    }

    @Test
    @DisplayName("config 확인")
    void configCheckTest() {
        // getConfig("registerAddress") 등이 설정 값과 일치
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());

        assertEquals("localhost", writer.getConfig("host"));
        assertEquals(TEST_PORT, writer.getConfig("port"));
        assertEquals(1, writer.getConfig("slaveId"));
        assertEquals(10, writer.getConfig("registerAddress"));
        assertEquals("value", writer.getConfig("valueField"));
        assertEquals(1.0, writer.getConfig("scale"));
    }

    // =============================== 통합 테스트 ===============================

    @Test
    @Tag("integration")
    @DisplayName("연결 성공")
    void connectSuccessTest() {
        // initialize() 후 isConnected()가 true
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());
        assertFalse(writer.isConnected());

        writer.initialize(); // 내부적으로 connect 호출
        assertTrue(writer.isConnected());

        writer.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("레지스터 쓰기")
    void writeRegisterTest() throws Exception {
        // FBP Message를 process()로 보낸 후, 시뮬레이터의 getRegister()로 값 변경 확인
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());
        writer.initialize();

        // value 키에 100 담아 보냄 (scale 1.0)
        Map<String, Object> payload = new HashMap<>(Map.of("value", 100));
        writer.process(new Message(payload));

        Thread.sleep(200);

        // createConfig에서 config.put("registerAddress", 10)로 했으므로 시뮬레이터의 10번 레지스터에 쓰임
        assertEquals(100, this.simulator.getRegister(10));
    }

    @Test
    @Tag("integration")
    @DisplayName("스케일 변환")
    void convertScaleTest() throws Exception {
        // scale=10.0 설정 시 25.5 → 255로 변환되어 기록됨
        Map<String, Object> config = this.createConfig();
        config.put("scale", 10.0);
        config.put("registerAddress", 5);

        ModbusWriterNode writer = new ModbusWriterNode("writer", config);
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("testFlow");
        flow.addNode(writer)
                .addNode(collector)
                .connect("writer", "result", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("testFlow");

        Thread worker = this.createWorker((LocalConnection) flow.getConnections().getFirst(), collector, "Worker-WriterResult");
        worker.start();

        // 25.5 전송
        Map<String, Object> payload = new HashMap<>();
        payload.put("value", 25.5);
        writer.process(new Message(payload));

        Thread.sleep(300);

        // 시뮬 값 확인 (25.5 * 10 = 255)
        assertEquals(255, this.simulator.getRegister(5));

        // 결과 포트 메시지 확인
        List<Message> results = collector.getCollected();
        assertFalse(results.isEmpty());
        assertEquals(255, (int) results.getFirst().get("writtenValue"));
        assertEquals(25.5, (double) results.getFirst().get("originalValue"));

        worker.interrupt();
        engine.shutdown();
    }

    @Test
    @Tag("integration")
    @DisplayName("shutdown 후 연결 해제")
    void connectionReleaseAfterShutdownTest() {
        // shutdown() 후 isConnected()가 false
        ModbusWriterNode writer = new ModbusWriterNode("writer", this.createConfig());
        writer.initialize();

        assertTrue(writer.isConnected());

        writer.shutdown();

        assertFalse(writer.isConnected());
    }

    // 헬퍼메서드
    private Map<String, Object> createConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("host", "localhost");
        config.put("port", TEST_PORT);
        config.put("slaveId", 1);
        config.put("registerAddress", 10);
        config.put("valueField", "value");
        config.put("scale", 1.0);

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