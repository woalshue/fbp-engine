package com.fbp.engine.runner;

import com.fbp.engine.api.HttpApiServer;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.engine.FlowPatchManager;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.InfluxDbInitializer;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.registry.NodeRegistry;

public class Main {

    public static void main(String[] args) throws Exception {

        // 설정
        int port = Integer.parseInt(System.getenv().getOrDefault("FBP_PORT", "8080"));
        InfluxDbConfig influxConfig = InfluxDbConfig.fromEnv();

        InfluxDbInitializer initializer = new InfluxDbInitializer(influxConfig);
        try {
            initializer.initialize();
            System.out.println("InfluxDB bucket 초기화 완료");
        } catch (Exception e) {
            System.out.println("InfluxDB 초기화 실패 (연결 없이 계속 진행): " + e.getMessage());
        }

        // 컴포넌트 초기화
        NodeRegistry registry = new NodeRegistry();
        MetricsCollector collector = new MetricsCollector(influxConfig);
        FlowEngine engine = new FlowEngine(collector);
        FlowManager flowManager = new FlowManager(engine, registry, null, collector);
        FlowPatchManager patchManager = new FlowPatchManager(flowManager, engine, registry,
                null, null, collector);

        // HTTP API 서버 시작
        HttpApiServer server = new HttpApiServer(port, flowManager, collector,
                patchManager, influxConfig);
        server.start();

        System.out.println("FBP IoT Engine 시작 - port = " + port);

        // 종료 훅
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop();
            collector.stop();
            System.out.println("FBP IoT Engine 종료");
        }));
    }
}