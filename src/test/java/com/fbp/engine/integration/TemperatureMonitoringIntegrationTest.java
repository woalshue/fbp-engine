package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import com.fbp.engine.node.TemperatureSensorNode;
import com.fbp.engine.node.ThresholdFilterNode;
import com.fbp.engine.node.TimerNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

// Step 9 - 온도 모니터링 통합 플로우 테스트
class TemperatureMonitoringIntegrationTest {

    @Test
    @DisplayName("Step 9 테스트 항목 - 온도 모니터링 통합 플로우")
    void temperatureMonitoringIntegrationTest() throws InterruptedException {

        TimerNode timer = new TimerNode("timer", 100); // 0.1초마다 발생
        TemperatureSensorNode sensor = new TemperatureSensorNode("sensor", 10.0, 50.0);
        ThresholdFilterNode filter = new ThresholdFilterNode("filter", "temperature", 30.0);

        CollectorNode alertCollector = new CollectorNode("alertCollector");
        CollectorNode normalCollector = new CollectorNode("normalCollector");

        Flow flow = new Flow("tempFlow");
        flow.addNode(timer)
                .addNode(sensor)
                .addNode(filter)
                .addNode(alertCollector)
                .addNode(normalCollector)
                .connect("timer", "out", "sensor", "trigger")
                .connect("sensor", "out", "filter", "in")
                .connect("filter", "alert", "alertCollector", "in")
                .connect("filter", "normal", "normalCollector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("tempFlow");

        List<Thread> workers = new ArrayList<>();

        for (Connection conn : flow.getConnections()) {
            InputPort targetPort = conn.getTarget();
            Node targetNode = null;

            // 포트 주소 비교를 통해 어떤 노드의 입력인지 확인
            if (targetPort == sensor.getInputPort("trigger")) targetNode = sensor;
            else if (targetPort == filter.getInputPort("in")) targetNode = filter;
            else if (targetPort == alertCollector.getInputPort("in")) targetNode = alertCollector;
            else if (targetPort == normalCollector.getInputPort("in")) targetNode = normalCollector;

            if (targetNode != null) {
                Thread worker = createWorker((LocalConnection) conn, targetNode, "Worker-" + targetNode.getId());
                worker.start();
                workers.add(worker);
            }
        }

        Thread.sleep(1500); // 1.5초동안 수집

        // 종료
        engine.shutdown();
        for (Thread t : workers) t.interrupt();

        // 검증
        List<Message> alerts = alertCollector.getCollected();
        List<Message> normals = normalCollector.getCollected();

        // alert 경로 검증 (전부 30도 초과인지)
        assertFalse(alerts.isEmpty());
        for (Message msg : alerts) {
            double temp = (double) msg.get("temperature");
            assertTrue(temp > 30.0);
        }

        // normal 경로 검증 (전부 30도 이하인지)
        assertFalse(normals.isEmpty());
        for (Message msg : normals) {
            double temp = (double) msg.get("temperature");
            assertTrue(temp <= 30.0);
        }

        // 전체 메시지 수 검증 (1.5초 가동 -> 16개)
        int totalProcessed = alerts.size() + normals.size();
        System.out.println("Total Processed Messages: " + totalProcessed);
        assertTrue(totalProcessed >= 15);
    }

    private static Thread createWorker(LocalConnection conn, Node node, String name) {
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
