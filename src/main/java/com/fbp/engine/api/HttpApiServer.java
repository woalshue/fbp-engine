package com.fbp.engine.api;

import com.fbp.engine.engine.EngineDiscoveryService;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.engine.FlowPatchManager;

import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.sun.net.httpserver.HttpServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.concurrent.Executors;

// HttpServer 기반 REST API 서버
@Slf4j
@RequiredArgsConstructor
public class HttpApiServer {

    private final int port;
    private final FlowManager flowManager;
    private final MetricsCollector collector;
    private final FlowPatchManager patchManager;
    private final InfluxDbConfig influxDbConfig;
    private final EngineDiscoveryService discoveryService; // nullable
    private HttpServer server;

    public HttpApiServer(int port, FlowManager flowManager, MetricsCollector collector, FlowPatchManager patchManager) {
        this(port, flowManager, collector, patchManager, InfluxDbConfig.fromEnv(), null);
    }

    public HttpApiServer(int port, FlowManager flowManager, MetricsCollector collector,
                         FlowPatchManager patchManager, InfluxDbConfig influxDbConfig) {
        this(port, flowManager, collector, patchManager, influxDbConfig, null);
    }

    public void start() throws Exception {
        this.server = HttpServer.create(new InetSocketAddress(this.port), 0);

        EngineHandler engineHandler = Objects.nonNull(this.discoveryService)
                ? new EngineHandler(this.discoveryService)
                : new EngineHandler(null);

        RouterHandler router = new RouterHandler(
                new FlowHandler(this.flowManager, this.patchManager, this.collector),
                new MetricsHandler(this.flowManager, this.collector),
                new HealthHandler(this.flowManager),
                new NodeHandler(this.flowManager, this.collector),
                new WireHandler(this.flowManager, this.collector),
                new StatsHandler(this.flowManager, this.collector, this.influxDbConfig),
                engineHandler
        );

        // 모든 요청을 "/" 컨텍스트로 받음 (단일 컨텍스트로 통합)
        this.server.createContext("/", router);

        // 스레드풀 설정
        this.server.setExecutor(Executors.newFixedThreadPool(4));
        this.server.start();

        log.info("[HttpApiServer] 서버 시작: port = {}", this.port);
    }

    public void stop() {
        if (this.isRunning()) {
            this.server.stop(0); // 0초 대기 후 종료
            this.server = null;
            log.info("[HttpApiServer] 서버 종료");
        }
    }

    public boolean isRunning() {
        return Objects.nonNull(this.server);
    }
}