package com.fbp.engine.node;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Objects;

class CollectorNodeTest {

    private CollectorNode collectorNode;

    @BeforeEach
    void setUp() {
        this.collectorNode = new CollectorNode("collector");
    }

    @Test
    @DisplayName("메시지 수집")
    void collectMessageTest() {

        Message msg1 = new Message(Map.of("seq", 1));
        Message msg2 = new Message(Map.of("seq", 2));
        Message msg3 = new Message(Map.of("seq", 3));

        collectorNode.process(msg1);
        collectorNode.process(msg2);
        collectorNode.process(msg3);

        List<Message> results = this.collectorNode.getCollected();

        assertEquals(3, results.size());
    }

    @Test
    @DisplayName("수집 순서 보존")
    void seqTest() {
        Message msg1 = new Message(Map.of("seq", 1));
        Message msg2 = new Message(Map.of("seq", 2));
        Message msg3 = new Message(Map.of("seq", 3));

        collectorNode.process(msg1);
        collectorNode.process(msg2);
        collectorNode.process(msg3);

        List<Message> results = this.collectorNode.getCollected();

        assertEquals(3, results.size());

        assertEquals(1, (Integer) results.get(0).get("seq"));
        assertEquals(2, (Integer) results.get(1).get("seq"));
        assertEquals(3, (Integer) results.get(2).get("seq"));
    }

    @Test
    @DisplayName("초기 상태 빈 리스트")
    void emptyListWhenInitStateTest() {
        List<Message> collected = this.collectorNode.getCollected();

        assertNotNull(collected);
        assertTrue(collected.isEmpty());
    }

    @Test
    @DisplayName("InputPort 존재")
    void inputPortTest() {

        assertNotNull(this.collectorNode.getInputPort("in"));
    }

    @Test
    @DisplayName("파이프라인 연결 검증")
    void pipelineTest() throws InterruptedException {

        GeneratorNode generator = new GeneratorNode("generator");

        Flow flow = new Flow("flow");
        flow.addNode(generator)
                .addNode(this.collectorNode)
                .connect("generator", "out", "collector", "in");

        FlowEngine flowEngine = new FlowEngine();
        flowEngine.register(flow);
        flowEngine.startFlow("flow");

        for (Connection conn : flow.getConnections()) {
            if (conn.getTarget() == collectorNode.getInputPort("in")) {
                Thread worker = createWorker(conn, collectorNode, "Worker-Collector");
                worker.start();
            }
        }

        generator.generate("data", "hello");

        // 워커가 poll 해서 처리할 시간 확보
        Thread.sleep(200);

        List<Message> results = collectorNode.getCollected();
        assertEquals(1, results.size(), "메시지가 1개 수집되어야 합니다.");
        assertEquals("hello", results.getFirst().get("data"));
    }

    private static Thread createWorker(Connection conn, Node node, String name) {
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
