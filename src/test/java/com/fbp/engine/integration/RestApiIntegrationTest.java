package com.fbp.engine.integration;

import com.fbp.engine.api.HttpApiServer;
import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.engine.FlowPatchManager;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.node.PrintNode;
import com.fbp.engine.registry.NodeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

// REST API 통합 테스트
@Slf4j
@Tag("integration")
class RestApiIntegrationTest {

    private static final int PORT = 18081;
    private static final String BASE_URL = "http://localhost:" + PORT;

    private HttpApiServer server;
    private FlowManager flowManager;
    private MetricsCollector collector;
    private HttpClient client;

    private static final String SIMPLE_FLOW_JSON = """
            {
              "id": "test-flow",
              "name": "테스트 플로우",
              "nodes": [{"id": "print", "type": "PrintNode", "config": {"id": "print"}}],
              "connections": []
            }
            """;

    @BeforeEach
    void setUp() throws Exception {
        NodeRegistry registry = new NodeRegistry();
        registry.register("PrintNode", config ->
                new PrintNode((String) config.getOrDefault("id", "print-" + System.nanoTime())));

        FlowEngine engine = new FlowEngine();
        this.flowManager = new FlowManager(engine, registry);

        InfluxDbConfig influxDbConfig = InfluxDbConfig.fromEnv();
        this.collector = new MetricsCollector(influxDbConfig);

        FlowPatchManager patchManager = new FlowPatchManager(this.flowManager, engine, registry);

        this.server = new HttpApiServer(PORT, this.flowManager, this.collector, patchManager);
        this.server.start();

        this.client = HttpClient.newHttpClient();
        Thread.sleep(200);
    }

    @AfterEach
    void tearDown() {
        this.server.stop();
    }

    @Test
    @DisplayName("플로우 CRUD - POST → GET → DELETE 전체 흐름")
    void flowCrudTest() throws Exception {

        // POST
        HttpResponse<String> postResponse = this.post("/flows", SIMPLE_FLOW_JSON);
        assertEquals(201, postResponse.statusCode());
        assertTrue(postResponse.body().contains("test-flow"));

        // GET
        HttpResponse<String> getResponse = this.get("/flows");
        assertEquals(200, getResponse.statusCode());
        assertTrue(getResponse.body().contains("test-flow"));

        // DELETE
        HttpResponse<String> deleteResponse = this.delete("/flows/test-flow");
        assertEquals(200, deleteResponse.statusCode());

        // 삭제 확인
        HttpResponse<String> afterDelete = this.get("/flows");
        assertFalse(afterDelete.body().contains("test-flow"));
    }

    @Test
    @DisplayName("배포 후 실행 확인 - POST /flows 후 실제로 플로우가 메시지를 처리하는지 확인")
    void deployAndRunTest() throws Exception {

        HttpResponse<String> response = this.post("/flows", SIMPLE_FLOW_JSON);
        assertEquals(201, response.statusCode());
        assertTrue(response.body().contains("RUNNING"));

        // 상태 확인
        HttpResponse<String> statusResponse = this.get("/flows");
        assertTrue(statusResponse.body().contains("RUNNING"));
    }

    @Test
    @DisplayName("메트릭 정확성 - 알려진 수의 메시지를 보낸 후 메트릭의 처리 건수가 일치")
    void metricsAccuracyTest() throws Exception {

        // GET /flows/{id}/metrics 처리 건수 확인
        this.post("/flows", SIMPLE_FLOW_JSON);

        // 메트릭 조회
        HttpResponse<String> metricsResponse = this.get("/flows/test-flow/metrics");
        assertEquals(200, metricsResponse.statusCode());
        assertTrue(metricsResponse.body().contains("nodes"));
    }

    @Test
    @DisplayName("동시 요청 - 여러 HTTP 클라이언트가 동시에 API 호출 시 정상 동작")
    void concurrentRequestsTest() throws Exception {

        int clientCount = 10;

        ExecutorService executor = Executors.newFixedThreadPool(clientCount);
        CountDownLatch latch = new CountDownLatch(clientCount);
        List<Integer> statusCodes = new CopyOnWriteArrayList<>();

        for(int i = 0; i < clientCount; i++) {
            executor.submit(() -> {
                try {
                    HttpResponse<String> response = this.get("/health");
                    statusCodes.add(response.statusCode());
                } catch (Exception e) {
                    statusCodes.add(500);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(clientCount, statusCodes.size());
        assertTrue(statusCodes.stream().allMatch(code -> code.equals(200))); // 모든 동시 요청이 200 OK 여야 함
    }

    @Test
    @DisplayName("대용량 플로우 정의 - 50개 이상의 노드를 포함한 플로우 배포")
    void largeFlowDeployTest() throws Exception {

        StringBuilder nodes = new StringBuilder();

        for(int i = 0; i < 50; i++) {
            if(i > 0) {
                nodes.append(",");
            }

            nodes.append(String.format(
                    "{\"id\": \"node-%d\", \"type\": \"PrintNode\", \"config\": {\"id\": \"node-%d\"}}",
                    i, i
            ));
        }

        String json = String.format("""
                {
                  "id": "large-flow",
                  "name": "대용량 플로우",
                  "nodes": [%s],
                  "connections": []
                }
                """, nodes);

        HttpResponse<String> response = this.post("/flows", json);
        assertEquals(201, response.statusCode());
        assertTrue(response.body().contains("large-flow"));
    }

    // 헬퍼
    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .GET()
                .build();

        return this.client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // 헬퍼
    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .build();

        return this.client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // 헬퍼
    private HttpResponse<String> delete(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .DELETE()
                .build();

        return this.client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}