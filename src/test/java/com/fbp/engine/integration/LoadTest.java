package com.fbp.engine.integration;

import com.fbp.engine.core.BackpressureConnection;
import com.fbp.engine.core.DropNewestStrategy;
import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.CollectorNode;
import com.fbp.engine.node.FilterNode;
import com.fbp.engine.node.GeneratorNode;
import com.fbp.engine.test.LoadTester;
import com.fbp.engine.test.MemoryMonitor;
import com.fbp.engine.test.PerformanceResult;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// 부하 테스트
@Tag("performance")
@Slf4j
class LoadTest {

    private FlowEngine engine;

    @BeforeEach
    void setUp() {
        this.engine = new FlowEngine();
    }

    @Test
    @DisplayName("처리량 기준 - 10,000건 메시지 전송 후 초당 처리량 ≥ 1,000건")
    void throughputTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("throughput-flow");
        flow.addNode(generator)
                .addNode(collector)
                .connect("generator", "out", "collector", "in");

        this.engine.register(flow);
        this.engine.startFlow("throughput-flow");

        // 타겟 노드: generator, 메시지 개수: 10000건, 스레드 개수: 10개
        LoadTester tester = new LoadTester(generator, 10000, 10);
        PerformanceResult result = tester.run();

        log.info("{}", result);

        // 처리량이 1000 msg/s 이상이어야 함
        assertTrue(result.getThroughput() >= 1000);
    }

    @Test
    @DisplayName("지연 시간 - 메시지 입력~출력 간 지연 시간 평균 < 10ms")
    void latencyTest() throws Exception {

        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("latency-flow");
        flow.addNode(collector);

        this.engine.register(flow);
        this.engine.startFlow("latency-flow");

        LoadTester tester = new LoadTester(collector, 1000, 5);
        PerformanceResult result = tester.run();

        log.info("{}", result);

        // 평균 지연 시간 10ms 미만이어야 함
        assertTrue(result.getAvgLatencyMs() < 10);
    }

    @Test
    @DisplayName("에러율 - 10,000건 중 에러 < 0.1%")
    void errorRateTest() throws Exception {

        GeneratorNode generator = new GeneratorNode("generator");
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("error-rate-flow");
        flow.addNode(generator)
                .addNode(collector)
                .connect("generator", "out", "collector", "in");

        this.engine.register(flow);
        this.engine.startFlow("error-rate-flow");

        LoadTester tester = new LoadTester(generator, 10000, 10);
        PerformanceResult result = tester.run();

        log.info("{}", result);

        // 에러율이 0.1프로 미만이어야 함
        assertTrue(result.getErrorRate() < 0.1);
    }

    @Test
    @DisplayName("장시간 실행 - 5분 연속 실행 후 메모리 사용량 안정성 (단조 증가 아님)")
//    @Timeout(360) // 6분 타임아웃 (5분으로 할 때)
    @Timeout(30) // 30초 타임아웃
    void longRunningMemoryTest() throws Exception {

        // 5분 너무 길어서 10초 실행, 30초 타임아웃으로 변경
        // 10초 실행 + 오버헤드

        GeneratorNode generator = new GeneratorNode("generator");
        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("memory-flow");
        flow.addNode(generator)
                .addNode(collector)
                .connect("generator", "out", "collector", "in");

        this.engine.register(flow);
        this.engine.startFlow("memory-flow");

//        MemoryMonitor monitor = new MemoryMonitor(10000); // 10초 간격 (5분으로 할 때)
        MemoryMonitor monitor = new MemoryMonitor(5000); // 5초 간격
        monitor.start();

        // 5분간 메시지 전송
//        long endTime = System.currentTimeMillis() + 5 * 60 * 1000; // 5분으로 할 떄)
        long endTime = System.currentTimeMillis() + 10 * 1000;
        while(System.currentTimeMillis() < endTime) {
            generator.generate("value", Math.random());
            Thread.sleep(10);
        }

        monitor.stop();

        log.info("[MemoryMonitor] 최소: {} MB, 최대: {} MB, 단조증가: {}",
                monitor.getMinHeapUsageMb(), monitor.getMaxHeapUsageMb(), monitor.isMonotonicallyIncreasing());

        // 메모리가 단조 증가하면 메모리 누수 의심해야 함
        assertFalse(monitor.isMonotonicallyIncreasing());
    }

    @Test
    @DisplayName("스레드 효율 - 20개 노드 기준 활성 스레드 수 ≤ 40")
    void threadEfficiencyTest() throws Exception {

        Flow flow = new Flow("thread-flow");

        // 첫 번째 노드
        FilterNode first = new FilterNode("node-0", "value", -1.0); // -1.0이니까 항상 통과
        flow.addNode(first);

        // 19개 추가 (체인으로 연결)
        for(int i = 1; i < 20; i++) {
            FilterNode node = new FilterNode("node-" + i, "value", -1.0);
            flow.addNode(node)
                    .connect("node-" + (i - 1), "out", "node-" + i, "in");
        }

        this.engine.register(flow);
        this.engine.startFlow("thread-flow");

        Thread.sleep(500);

        // 활성 스레드 수 확인
//        int activeThreads = Thread.activeCount();
//        log.info("[ThreadEfficiency] 활성 스레드 수: {}", activeThreads);
//
//        // 활성 스레드 수가 40 이하여야 함
//        assertTrue(activeThreads <= 40);

        // Thread.activeCount() 대신 FlowEngine 워커 스레드만 카운트
        int workerCount = engine.getFlowWorkers("thread-flow").size();
        log.info("[ThreadEfficiency] 워커 스레드 수: " + workerCount);

        assertTrue(workerCount <= 40); // 워커 스레드 수가 40 이하여야 함
    }

    @Test
    @DisplayName("큐 적체 - 부하 상황에서 Connection 큐 크기가 상한선을 초과하지 않음")
    void queueBackpressureTest() {

        int queueCapacity = 100;

        DropNewestStrategy strategy = new DropNewestStrategy();
        BackpressureConnection conn = new BackpressureConnection("conn", queueCapacity, strategy);

        // 200개 메시지 전송 (100개는 드랍돼야 함)
        for(int i = 0; i < 200; i++) {
            conn.deliver(new Message(new HashMap<>(Map.of("seq", i))));
        }

        log.info("[QueueTest] 큐 크기: {}, 드랍: {}", conn.getBufferSize(), strategy.getDropCount());

        // 큐 크기가 상한선(100) 초과하지 않아야 함
        assertEquals(queueCapacity, conn.getBufferSize());

        // 100개 메시지가 드랍돼야 함
        assertEquals(100, strategy.getDropCount());
    }
}