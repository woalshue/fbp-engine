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

class CompositeRuleNodeTest {

    private CollectorNode matchCollector;
    private CollectorNode mismatchCollector;

    @BeforeEach
    void setUp() {
        this.matchCollector = new CollectorNode("match-collector");
        this.mismatchCollector = new CollectorNode("mismatch-collector");
    }

    @Test
    @DisplayName("AND - 모두 만족 (두 조건 모두 true일 때 match)")
    void andGateSatisfyTest() throws Exception {

        // 온도 > 30 AND 습도 < 60
        CompositeRuleNode rule = new CompositeRuleNode("and-node", CompositeRuleNode.Operator.AND);
        rule.addCondition("temperature", ">", 30.0) // 문자열 기반 조건 추가
                .addCondition(msg -> (Double) msg.get("humidity") < 60.0); // Predicate 기반 조건 추가

        this.connectPorts(rule);

        // 온도 습도 조건 모두 만족
        Message msg = new Message(new HashMap<>(Map.of("temperature", 35.5, "humidity", 23.4)));
        rule.process(msg);

        Thread.sleep(200);

        assertEquals(1, this.matchCollector.getCollected().size());
        assertTrue(this.mismatchCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("AND - 하나 불만족 (하나라도 false이면 mismatch)")
    void andGateUnsatisfyTest() throws Exception {

        // 온도 > 30 AND 습도 < 60
        CompositeRuleNode rule = new CompositeRuleNode("and-node", CompositeRuleNode.Operator.AND);
        rule.addCondition("temperature", ">", 30.0) // 문자열 기반 조건 추가
                .addCondition(msg -> (Double) msg.get("humidity") < 60.0); // Predicate 기반 조건 추가

        this.connectPorts(rule);

        // 온도 만족, 습도 불만족
        Message msg = new Message(new HashMap<>(Map.of("temperature", 35.5, "humidity", 80.0)));
        rule.process(msg);

        Thread.sleep(200);

        assertEquals(1, this.mismatchCollector.getCollected().size());
        assertTrue(this.matchCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("OR - 하나 만족 (하나만 true여도 match)")
    void orGateSatisfyTest() throws Exception {

        // 온도 > 30 AND 습도 < 60
        CompositeRuleNode rule = new CompositeRuleNode("and-node", CompositeRuleNode.Operator.OR);
        rule.addCondition("temperature", ">", 30.0) // 문자열 기반 조건 추가
                .addCondition(msg -> (Double) msg.get("humidity") < 60.0); // Predicate 기반 조건 추가

        this.connectPorts(rule);

        // 온도 만족, 습도 불만족
        Message msg = new Message(new HashMap<>(Map.of("temperature", 35.5, "humidity", 80.0)));
        rule.process(msg);

        Thread.sleep(200);

        assertEquals(1, this.matchCollector.getCollected().size());
        assertTrue(this.mismatchCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("OR - 모두 불만족 (모두 false이면 mismatch)")
    void orGateUnsatisfyTest() throws Exception {

        // 온도 > 30 AND 습도 < 60
        CompositeRuleNode rule = new CompositeRuleNode("and-node", CompositeRuleNode.Operator.OR);
        rule.addCondition("temperature", ">", 30.0) // 문자열 기반 조건 추가
                .addCondition(msg -> (Double) msg.get("humidity") < 60.0); // Predicate 기반 조건 추가

        this.connectPorts(rule);

        // 온도 습도 모두 불만족
        Message msg = new Message(new HashMap<>(Map.of("temperature", 20.0, "humidity", 80.0)));
        rule.process(msg);

        Thread.sleep(200);

        assertEquals(1, this.mismatchCollector.getCollected().size());
        assertTrue(this.matchCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("빈 조건 - 조건이 없을 때의 기본 동작 (AND: match, OR: mismatch")
    void blankConditionTest() throws Exception {

        // 조건이 하나도 없는 노드들
        CompositeRuleNode andRule = new CompositeRuleNode("empty-and", CompositeRuleNode.Operator.AND);
        CompositeRuleNode orRule = new CompositeRuleNode("empty-or", CompositeRuleNode.Operator.OR);

        this.connectPorts(andRule);
        this.connectPorts(orRule);

        Message msg = new Message(new HashMap<>(Map.of("any", "data")));

        andRule.process(msg);
        orRule.process(msg);

        Thread.sleep(200);

        // conditions.isEmpty() 이면 무조건 mismatch -> matchCollector는 비어있어야 하고 mismatchCollector에 2개 쌓여야 함
        assertTrue(this.matchCollector.getCollected().isEmpty());
        assertEquals(2, this.mismatchCollector.getCollected().size());
    }

    private void connectPorts(CompositeRuleNode node) {
        LocalConnection matchConn = new LocalConnection("match-conn");
        LocalConnection mismatchConn = new LocalConnection("mismatch-conn");

        node.getOutputPort("match").connect(matchConn);
        node.getOutputPort("mismatch").connect(mismatchConn);

        this.startWorker(matchConn, this.matchCollector, "Worker-Match-" + node.getId());
        this.startWorker(mismatchConn, this.mismatchCollector, "Worker-Mismatch-" + node.getId());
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