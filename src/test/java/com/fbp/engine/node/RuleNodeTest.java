package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class RuleNodeTest {

    private CollectorNode matchCollector;
    private CollectorNode mismatchCollector;

    @BeforeEach
    void setUp() {
        this.matchCollector = new CollectorNode("match-collector");
        this.mismatchCollector = new CollectorNode("mismatch-collector");
    }

    @Test
    @DisplayName("조건 만족 -> match")
    void conditionSatisfyMatchTest() throws Exception {
        RuleNode rule = new RuleNode("rule", msg -> (Double) msg.get("temperature") > 30.0);

        this.connectPorts(rule);

        rule.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));

        Thread.sleep(500); // 워커가 처리할 시간 줌

        assertEquals(1, this.matchCollector.getCollected().size());
        assertTrue(this.mismatchCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("조건 불만족 → mismatch")
    void conditionUnsatisfyMismatchTest() throws Exception {
        RuleNode rule = new RuleNode("rule", msg -> (Double) msg.get("temperature") > 30.0);
        this.connectPorts(rule);

        rule.process(new Message(new HashMap<>(Map.of("temperature", 25.0))));

        Thread.sleep(500); // 워커가 처리할 시간 줌

        assertTrue(this.matchCollector.getCollected().isEmpty());
        assertEquals(1, this.mismatchCollector.getCollected().size());
    }

    @Test
    @DisplayName("포트 구성")
    void portConfigTest() {
        RuleNode rule = new RuleNode("rule", msg -> true);

        assertNotNull(rule.getInputPort("in"));
        assertNotNull(rule.getOutputPort("match"));
        assertNotNull(rule.getOutputPort("mismatch"));
    }

    @Test
    @DisplayName("null 필드 처리")
    void nullFieldTest() throws Exception {

        // 문자열 조건식 생성자 사용 -> 필드 없으면 evaluate가 false 리턴
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");
        this.connectPorts(rule);

        assertDoesNotThrow(() -> {
            // 조건에 사용되는 필드(temperature)가 없는 메시지 -> 예외 없이 처리됨
            rule.process(new Message(new HashMap<>(Map.of("humidity", 60.0))));
        });

        Thread.sleep(500);

        // 필드 없으면 미스매치로
        assertEquals(1, this.mismatchCollector.getCollected().size());
    }

    @Test
    @DisplayName("다수 메시지 분기")
    void multipleMessageRoutingTest() throws Exception {
        // 혼합된 메시지를 연속 처리 시 각각 올바른 포트로 분기됨
        RuleNode rule = new RuleNode("rule", "temperature > 30.0");
        this.connectPorts(rule);

        rule.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        rule.process(new Message(new HashMap<>(Map.of("temperature", 25.0))));
        rule.process(new Message(new HashMap<>(Map.of("temperature", 40.0))));
        rule.process(new Message(new HashMap<>(Map.of("temperature", 20.0))));
        rule.process(new Message(new HashMap<>(Map.of("temperature", 31.8))));

        Thread.sleep(500);

        assertEquals(3, this.matchCollector.getCollected().size());
        assertEquals(2, this.mismatchCollector.getCollected().size());
    }

    // RuleNode의 match / mismatch 포트를 CollectorNode에 연결
    private void connectPorts(RuleNode rule) {
        LocalConnection matchConn = new LocalConnection("match-conn");
        LocalConnection mismatchConn = new LocalConnection("mismatch-conn");

        rule.getOutputPort("match").connect(matchConn);
        rule.getOutputPort("mismatch").connect(mismatchConn);

        this.startWorker(matchConn, this.matchCollector, "Worker-Match");
        this.startWorker(mismatchConn, this.mismatchCollector, "Worker-Mismatch");
    }

    private void startWorker(LocalConnection conn, CollectorNode collector, String name) {
        Thread worker = new Thread(() -> {
            while(!Thread.currentThread().isInterrupted()) {
                Message msg = conn.poll();

                if(Objects.nonNull(msg)) {
                    collector.process(msg);
                }
            }
        }, name);

        worker.setDaemon(true);
        worker.start();
    }
}