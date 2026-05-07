package com.fbp.engine.integration;

import com.fbp.engine.core.*;
import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

// Step 10-6 최종 종합 통합 테스트 (10-5에서 구성한 시나리오에 대한)
class FinalIntegrationTest {

    @Test
    @DisplayName("과제 10-6 - 최종 종합 통합 테스트")
    void finalIntegrationTest() throws IOException, InterruptedException {
        String projectPath = System.getProperty("user.dir");
        String resourcePath = projectPath + "/src/main/resources/normal_temperature.txt";
        Files.deleteIfExists(Path.of(resourcePath));

        TimerNode timer = new TimerNode("timer", 1000);
        TemperatureSensorNode sensor = new TemperatureSensorNode("sensor", 15.0, 45.0);
        ThresholdFilterNode filter = new ThresholdFilterNode("filter", "temperature", 30.0);

        CollectorNode alertCollector = new CollectorNode("alertCollector");
        CollectorNode normalCollector = new CollectorNode("normalCollector");

        AlertNode alerter = new AlertNode("alerter");
        LogNode logger = new LogNode("logger");
        FileWriterNode fileWriter = new FileWriterNode("fileWriter", resourcePath);

        Flow flow = new Flow("finalIntegration");
        flow.addNode(timer)
                .addNode(sensor)
                .addNode(filter)
                .addNode(alerter)
                .addNode(logger)
                .addNode(fileWriter)
                .addNode(alertCollector)
                .addNode(normalCollector)

                .connect("timer", "out", "sensor", "trigger")
                .connect("sensor", "out", "filter", "in")

                .connect("filter", "alert", "alerter", "in")
                .connect("filter", "alert", "alertCollector", "in")

                .connect("filter", "normal", "logger", "in")
                .connect("logger", "out", "fileWriter", "in")
                .connect("logger", "out", "normalCollector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("finalIntegration");

        List<Thread> workers = new ArrayList<>();
        for (Connection conn : flow.getConnections()) {
            Node targetNode = null;
            InputPort targetPort = conn.getTarget();

            if (targetPort == sensor.getInputPort("trigger")) {
                targetNode = sensor;
            } else if (targetPort == filter.getInputPort("in")) {
                targetNode = filter;
            } else if (targetPort == alerter.getInputPort("in")) {
                targetNode = alerter;
            } else if (targetPort == alertCollector.getInputPort("in")) {
                targetNode = alertCollector;
            } else if (targetPort == logger.getInputPort("in")) {
                targetNode = logger;
            } else if (targetPort == fileWriter.getInputPort("in")) {
                targetNode = fileWriter;
            } else if (targetPort == normalCollector.getInputPort("in")) {
                targetNode = normalCollector;
            }

            if (targetNode != null) {
                Thread worker = createWorker((LocalConnection) conn, targetNode, "Worker-" + targetNode.getId());
                worker.start();
                workers.add(worker);
            }
        }

        System.out.println("시스템 가동 중... (10초)");
        Thread.sleep(10200); // 10초보다 살짝 더

        System.out.println("10초 경과: 시스템 종료");
        engine.shutdown();

        Thread.sleep(500); // 큐 비우기 대기

        for (Thread worker : workers) {
            worker.interrupt();
        }

        // 검증 1. 엔진 시작/종료 - FlowEngine이 플로우를 정상 시작하고, shutdown 후 STOPPED 상태
        assertEquals(FlowEngine.State.STOPPED, engine.getState());

        List<Message> alertMsgs = alertCollector.getCollected();
        List<Message> normalMsgs = normalCollector.getCollected();
        List<Message> allMsgs = new ArrayList<>();
        allMsgs.addAll(alertMsgs);
        allMsgs.addAll(normalMsgs);

        // 검증 2. alert 경로 정확성 - alert 경로의 CollectorNode에 수집된 메시지의 temperature가 모두 30도 초과
        for (Message m : alertMsgs) {
            assertTrue((double) m.get("temperature") > 30.0);
        }

        // 검증 3. normal 경로 정확성 - normal 경로의 CollectorNode에 수집된 메시지의 temperature가 모두 30도 이하
        for (Message m : normalMsgs) {
            assertTrue((double) m.get("temperature") <= 30.0);
        }

        // 검증 4. 전체 분기 완전성 - alert 수집 수 + normal 수집 수 = 전체 센서 생성 수 (누락 없음)
        // 타이머 10초 가동 -> 11개
        int totalCollected = alertMsgs.size() + normalMsgs.size();
        assertEquals(11, totalCollected);

        // 검증 5. 파일 기록 검증 - FileWriterNode가 기록한 파일의 줄 수 = normal 경로 메시지 수
        if (Files.exists(Path.of(resourcePath))) {
            long lineCount = Files.lines(Path.of(resourcePath)).count();
            assertEquals(normalMsgs.size(), lineCount, "파일 줄 수와 normal 메시지 수가 일치해야 합니다.");
        }

        // 검증 6. 센서 데이터 형식 - 모든 수집 메시지에 "sensorId", "temperature", "unit" 키가 존재
        // 검증 7. 온도 범위 - 모든 수집 메시지의 temperature가 15.0 ~ 45.0 범위 이내
        for (Message m : allMsgs) {
            assertTrue(m.hasKey("sensorId"));
            assertTrue(m.hasKey("temperature"));
            assertTrue(m.hasKey("unit"));

            double temp = (double) m.get("temperature");
            assertTrue(temp >= 15.0 && temp <= 45.0, "온도 범위를 벗어났습니다: " + temp);
        }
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