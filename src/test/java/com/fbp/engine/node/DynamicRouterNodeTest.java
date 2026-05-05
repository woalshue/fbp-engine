package com.fbp.engine.node;

import com.fbp.engine.core.Flow;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DynamicRouterNodeTest {

    private DynamicRouterNode router;

    @BeforeEach
    void setUp() {
        this.router = new DynamicRouterNode("router");
    }

    @Test
    @DisplayName("조건 매칭 - 메시지 필드 값에 따라 올바른 출력 포트로 전달")
    void conditionMatchTest() throws Exception {

        this.router.addRule(new RoutingRule("temperature", ">", 30.0, "hot"));
        this.router.addRule(new RoutingRule("temperature", "<=", 30.0, "cold"));

        CollectorNode hotCollector = new CollectorNode("hot-collector");
        CollectorNode coldCollector = new CollectorNode("cold-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(hotCollector)
                .addNode(coldCollector)
                .connect("router", "hot", "hot-collector", "in")
                .connect("router", "cold", "cold-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        this.router.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 25.0))));
        Thread.sleep(300);

        assertEquals(1, hotCollector.getCollected().size());
        assertEquals(1, coldCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("다중 규칙 - 여러 RoutingRule 중 첫 매칭 규칙의 포트로 전달")
    void multipleRulesTest() throws Exception {

        this.router.addRule(new RoutingRule("temperature", ">", 40.0, "critical"));
        this.router.addRule(new RoutingRule("temperature", ">", 30.0, "hot"));
        this.router.addRule(new RoutingRule("temperature", ">", 20.0, "warm"));

        CollectorNode criticalCollector = new CollectorNode("critical-collector");
        CollectorNode hotCollector = new CollectorNode("hot-collector");
        CollectorNode warmCollector = new CollectorNode("warm-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(criticalCollector)
                .addNode(hotCollector)
                .addNode(warmCollector)
                .connect("router", "critical", "critical-collector", "in")
                .connect("router", "hot", "hot-collector", "in")
                .connect("router", "warm", "warm-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        // 45도 -> critical (첫 번째 매칭)
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 45.0))));
        Thread.sleep(300);

        assertEquals(1, criticalCollector.getCollected().size());
        assertEquals(0, hotCollector.getCollected().size());
        assertEquals(0, warmCollector.getCollected().size());

        // 21도 -> warm (첫 번째 매칭)
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 21.0))));
        Thread.sleep(300);

        assertEquals(1, criticalCollector.getCollected().size());
        assertEquals(0, hotCollector.getCollected().size());
        assertEquals(1, warmCollector.getCollected().size());

        // 31도 -> hot (첫 번째 매칭)
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 31.0))));
        Thread.sleep(300);

        assertEquals(1, criticalCollector.getCollected().size());
        assertEquals(1, hotCollector.getCollected().size());
        assertEquals(1, warmCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("기본 포트 - 어떤 규칙도 매칭되지 않으면 default 포트로 전달")
    void defaultPortTest() throws Exception {

        this.router.addRule(new RoutingRule("temperature", ">", 30.0, "hot"));

        CollectorNode defaultCollector = new CollectorNode("default-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(defaultCollector)
                .connect("router", "default", "default-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        // 10도 -> 매칭 없음 -> 디폴트
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 10.0))));
        Thread.sleep(300);

        assertEquals(1, defaultCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("규칙 없음 - 규칙이 비어 있으면 모든 메시지가 default로 전달")
    void noRuleTest() throws Exception {

        CollectorNode defaultCollector = new CollectorNode("default-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(defaultCollector)
                .connect("router", "default", "default-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        this.router.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        Thread.sleep(300);

        assertEquals(1, defaultCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("null 필드 - 라우팅 필드가 메시지에 없으면 default 포트")
    void nullFieldTest() throws Exception {

        this.router.addRule(new RoutingRule("temperature", ">", "30.0", "hot"));

        CollectorNode defaultCollector = new CollectorNode("default-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(defaultCollector)
                .connect("router", "default", "default-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        // temperature 키 없음 -> default
        this.router.process(new Message(new HashMap<>(Map.of("humidity", 60.0))));
        Thread.sleep(300);

        assertEquals(1, defaultCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("런타임 규칙 변경 - 실행 중 규칙 추가/제거 가능")
    void runtimeRuleChangeTest() throws Exception {

        CollectorNode hotCollector = new CollectorNode("hot-collector");
        CollectorNode defaultCollector = new CollectorNode("default-collector");

        // flow.connect() 전에 규칙 추가해서 포트 생성
        RoutingRule rule = new RoutingRule("temperature", ">", 30.0, "hot");
        this.router.addRule(rule);
        this.router.removeRule(rule); // 테스트 시작 시에는 규칙 없어야 하므로 제거 (단, 포트는 이미 추가됨)

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(hotCollector)
                .addNode(defaultCollector)
                .connect("router", "hot", "hot-collector", "in")
                .connect("router", "default", "default-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        // 규칙 없음 -> default
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        Thread.sleep(200);

        assertEquals(1, defaultCollector.getCollected().size());

        // 런타임에 규칙 추가
        this.router.addRule(rule);
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        Thread.sleep(200);

        assertEquals(1, hotCollector.getCollected().size());

        // 런타임에 규칙 제거
        this.router.removeRule(rule);
        this.router.process(new Message(new HashMap<>(Map.of("temperature", 35.0))));
        Thread.sleep(200);

        assertEquals(2, defaultCollector.getCollected().size());

        engine.shutdown();
    }

    @Test
    @DisplayName("성능 - 100개 규칙에서도 지연 시간이 허용 범위 내")
    void performanceTest() throws Exception {

        // 100개 규칙 추가
        for(int i = 0; i < 99; i++) {
            this.router.addRule(new RoutingRule(
                    "value",
                    ">",
                    (double) (i + 1000),
                    "port" + i));
        }
        this.router.addRule(new RoutingRule("value", ">", 30.0, "hot"));

        CollectorNode hotCollector = new CollectorNode("hot-collector");

        Flow flow = new Flow("test-flow");
        flow.addNode(this.router)
                .addNode(hotCollector)
                .connect("router", "hot", "hot-collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("test-flow");

        long start = System.nanoTime();

        this.router.process(new Message(new HashMap<>(Map.of("value", 35.0))));
        Thread.sleep(300);

        long elapsed = System.nanoTime() - start;

        assertEquals(1, hotCollector.getCollected().size());
        assertTrue(elapsed < 1_000_000_000L); // 100개 규칙 처리가 1초 이내여야 함

        engine.shutdown();
    }
}