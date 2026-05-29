package com.fbp.engine.runner;

import com.fbp.engine.api.HttpApiServer;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.core.JsonMessageSerializer;
import com.fbp.engine.core.MessageSerializer;
import com.fbp.engine.engine.*;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.InfluxDbInitializer;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.plugin.PluginManager;
import com.fbp.engine.registry.NodeRegistry;

import java.nio.file.Path;
import java.util.Objects;

public class Main {

    public static void main(String[] args) throws Exception {

        // 설정
        int port = Integer.parseInt(System.getenv().getOrDefault("FBP_PORT", "8080"));
        String engineId = System.getenv("FBP_ENGINE_ID"); // null이면 단일 엔진 모드
        String systemBroker = System.getenv("FBP_SYSTEM_BROKER"); // 분산 모드에서 사용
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

        // PluginManager로 자동 등록
        Path pluginDir = Path.of("plugins");
        PluginManager pluginManager = new PluginManager(registry, pluginDir);
        pluginManager.loadPlugins();

        MetricsCollector collector = new MetricsCollector(influxConfig, engineId);
        FlowEngine engine = new FlowEngine(collector);

        MessageSerializer serializer = new JsonMessageSerializer();
        BridgeConnectionFactory connectionFactory = new BridgeConnectionFactory(serializer, 100, collector);

        FlowManager flowManager = new FlowManager(engine, registry, connectionFactory, collector, engineId);

        InfluxDbChangeHistoryStore historyStore = new InfluxDbChangeHistoryStore(influxConfig);

        FlowPatchManager patchManager = new FlowPatchManager(flowManager, engine, registry,
                null, historyStore, collector);

        // 분산 모드: EngineDiscoveryService 시작
        EngineDiscoveryService discoveryService = null;
        if (Objects.nonNull(engineId) && Objects.nonNull(systemBroker)) {
            discoveryService = new EngineDiscoveryService(engineId, port, systemBroker);
            discoveryService.start();
            System.out.println("엔진 발견 서비스 시작 - engineId=" + engineId + ", broker=" + systemBroker);
        }

        collector.start();

        // HTTP API 서버 시작
        HttpApiServer server = new HttpApiServer(port, flowManager, collector,
                patchManager, influxConfig, discoveryService);
        server.start();

        System.out.println("FBP IoT Engine 시작 - port=" + port
                + (engineId != null ? ", engineId=" + engineId : ""));

        final EngineDiscoveryService finalDiscovery = discoveryService;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (Objects.nonNull(finalDiscovery)) {
                finalDiscovery.stop();
            }
            server.stop();
            collector.stop();
            System.out.println("FBP IoT Engine 종료");
        }));
    }
}