package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import com.fbp.engine.node.ModbusReaderNode;
import com.fbp.engine.node.ModbusWriterNode;
import com.fbp.engine.node.TransformNode;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

// Stage2_Step5-4: Modbus 통합 테스트
@Tag("integration")
class ModbusIntegrationTest {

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
    @DisplayName("Reader → 레지스터 읽기 (시뮬레이터의 레지스터 값이 정확히 읽힘)")
    void readerTest() throws Exception {

        this.simulator.setRegister(0, 250);

        CollectorNode collector = new CollectorNode("collector");
        ModbusReaderNode reader = this.createReader("reader", 0, 1, null);

        Flow flow = this.buildFlow("modbusReadFlow", reader, collector, "reader", "out", "collector", "in");

        this.startEngine(flow, Map.of(collector.getInputPort("in"), (Node) collector));

        reader.process(new Message(new HashMap<>()));
        Thread.sleep(500);

        assertFalse(collector.getCollected().isEmpty());
        Map<String, Object> registers = collector.getCollected().getFirst().get("registers");

        assertEquals(250, ((Number) registers.get("0")).intValue());
    }

    @Test
    @DisplayName("Writer → 레지스터 쓰기 (기록한 값이 시뮬레이터에서 확인됨)")
    void writerTest() throws Exception {

        this.simulator.setRegister(5, 0);

        ModbusWriterNode writer = this.createWriter("writer", 5);

        Flow flow = new Flow("modbusWriteFlow");
        flow.addNode(writer);

        this.engine = new FlowEngine();
        this.engine.register(flow);
        this.engine.startFlow(flow.getId());

        writer.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        Thread.sleep(500);

        assertEquals(350, this.simulator.getRegister(5));
    }

    @Test
    @DisplayName("Reader → Writer 파이프라인 (읽은 값을 기반으로 다른 레지스터에 쓰기 성공)")
    void readerToWriterTest() throws Exception {

        // 0번째의 값인 350을 읽어서 3번째에다가 갖다 쓰자는 시나리오
        this.simulator.setRegister(0, 350);
        this.simulator.setRegister(3, 0);

        ModbusReaderNode reader = this.createReader("reader", 0, 1, null); // 0번째 읽음
        ModbusWriterNode writer = this.createWriter("writer", 3); // 3번째에 씀

        TransformNode transformer = new TransformNode("transformer", msg -> {
            Map<String, Object> regs = msg.get("registers");
            int val = ((Number) regs.get("0")).intValue();
            return msg.withEntry("temperature", val / 10.0);
        });

        Flow flow = new Flow("modbusPipeFlow");
        flow.addNode(reader)
                .addNode(transformer)
                .addNode(writer)
                .connect("reader", "out", "transformer", "in")
                .connect("transformer", "out", "writer", "in");

        this.startEngine(flow, Map.of(
                transformer.getInputPort("in"), (Node) transformer,
                writer.getInputPort("in"), (Node) writer
        ));

        reader.process(new Message(new HashMap<>()));
        Thread.sleep(500);

        assertEquals(350, this.simulator.getRegister(3));
    }

    @Test
    @DisplayName("연결 끊김 처리 - 시뮬레이터 중지 시 에러 포트로 에러 메시지 전달")
    void disconnectTest() throws Exception {

        this.simulator.setRegister(0, 100); // 0번째 값 100 설정

        CollectorNode errorCollector = new CollectorNode("error-collector");
        ModbusReaderNode reader = this.createReader("reader", 0, 1, null); // 0번째부터 1개 읽음

        Flow flow = new Flow("modbusErrorFlow");
        flow.addNode(reader)
                .addNode(errorCollector)
                .connect("reader", "error", "error-collector", "in");

        this.startEngine(flow, Map.of(errorCollector.getInputPort("in"), (Node) errorCollector));

        this.simulator.stop();
        Thread.sleep(500);

        reader.process(new Message(new HashMap<>())); // 첫 번째 - 성공할 수 있음
        Thread.sleep(500);

        reader.process(new Message(new HashMap<>())); // 두 번쨰 - 실패해야 함
        Thread.sleep(4000);

        assertFalse(errorCollector.getCollected().isEmpty()); // 에러 포트로 메시지 전달되어야 함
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
}