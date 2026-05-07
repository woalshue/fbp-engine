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

class TimeWindowRuleNodeTest {

    private CollectorNode alertCollector;
    private CollectorNode passCollector;

    @BeforeEach
    void setUp() {
        this.alertCollector = new CollectorNode("alert-collector");
        this.passCollector = new CollectorNode("pass-collector");
    }

    @Test
    @DisplayName("기준 미달 -> pass")
    void thresholdUnderPassTest() throws Exception {

        // 3초동안 3번 발생해야 함
        // windowMs = 3000ms, threshold = 3
        TimeWindowRuleNode rule = new TimeWindowRuleNode("window-node", msg -> (Double) msg.get("val") > 50.0, 3000, 3);
        this.connectPorts(rule);

        // 2번만 발생시킴
        rule.process(new Message(new HashMap<>(Map.of("val", 60.0))));
        rule.process(new Message(new HashMap<>(Map.of("val", 70.0))));

        Thread.sleep(200);

        // 아직 3번 안 채웠으므로 모두 pass로 가야 함
        assertEquals(2, this.passCollector.getCollected().size());
        assertTrue(this.alertCollector.getCollected().isEmpty());
    }

    @Test
    @DisplayName("기준 도달 -> alert")
    void thresholdReachAlertTest() throws Exception {

        // 3초동안 3번 발생해야 함
        // windowMs = 3000ms, threshold = 3
        TimeWindowRuleNode rule = new TimeWindowRuleNode("window-node", msg -> (Double) msg.get("val") > 50.0, 3000, 3);
        this.connectPorts(rule);

        // 3번 발생시킴
        rule.process(new Message(new HashMap<>(Map.of("val", 60.0)))); // pass
        rule.process(new Message(new HashMap<>(Map.of("val", 70.0)))); // pass
        rule.process(new Message(new HashMap<>(Map.of("val", 80.0)))); // alert

        Thread.sleep(200);

        assertEquals(1, this.alertCollector.getCollected().size());
        assertEquals(2, this.passCollector.getCollected().size());
    }

    @Test
    @DisplayName("시간 창 만료 - windowMs 이전의 이벤트는 카운트에서 제외됨")
    void windowExpirationTest() throws Exception {

        // 1초동안 2번 발생 시 알람
        TimeWindowRuleNode rule = new TimeWindowRuleNode("window-node", msg -> (Double) msg.get("val") > 50.0, 1000, 2);
        this.connectPorts(rule);

        // 첫 번째 이벤트 발생
        rule.process(new Message(new HashMap<>(Map.of("val", 60.0))));

        // 1.2초 대기 (윈도우 만료)
        Thread.sleep(1200);

        // 두 번째 이벤트 발생
        rule.process(new Message(new HashMap<>(Map.of("val", 70.0))));

        Thread.sleep(200);

        // 첫 번째 기록이 poll로 삭제됐을것이므로 두 번째 이벤트도 여전히 size 1임 -> 따라서 둘 다 pass여야 함
        assertEquals(2, this.passCollector.getCollected().size());
        assertTrue(this.alertCollector.getCollected().isEmpty()); // 첫 번째 이벤트 만료돼서 alert 발생 안 해야 함
    }

    @Test
    @DisplayName("조건 불만족 메시지 - 이벤트로 기록되지 않음")
    void unsatisfyConditionNotCountedTest() throws Exception {

        // 3초동안 2번 발생 시 알람
        TimeWindowRuleNode rule = new TimeWindowRuleNode("window-node", msg -> (Double) msg.get("val") > 50.0, 3000, 2);
        this.connectPorts(rule);

        // 만족 1번, 불만족 1번, 만족 1번 -> 총 3번 투입
        rule.process(new Message(new HashMap<>(Map.of("val", 60.0)))); // 만족 (패스)
        rule.process(new Message(new HashMap<>(Map.of("val", 10.0)))); // 불만족 (기록안함) (패스)
        rule.process(new Message(new HashMap<>(Map.of("val", 70.0)))); // 만족 (알람)

        Thread.sleep(200);

        // 불만족 메시지는 큐에 기록되지 않으므로 3번째 메시지가 왔을때 큐 사이즈 2
        assertEquals(2, this.passCollector.getCollected().size());
        assertEquals(1, this.alertCollector.getCollected().size());
    }

    private void connectPorts(TimeWindowRuleNode node) {
        LocalConnection alertConn = new LocalConnection("alert-conn");
        LocalConnection passConn = new LocalConnection("pass-conn");

        node.getOutputPort("alert").connect(alertConn);
        node.getOutputPort("pass").connect(passConn);

        this.startWorker(alertConn, this.alertCollector, "Worker-Alert-" + node.getId());
        this.startWorker(passConn, this.passCollector, "Worker-Pass-" + node.getId());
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