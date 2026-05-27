package com.fbp.engine.api;

import com.fbp.engine.core.FlowEngine;
import com.fbp.engine.engine.FlowManager;
import com.fbp.engine.engine.FlowPatchManager;
import com.fbp.engine.metrics.collector.InfluxDbConfig;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.node.PrintNode;
import com.fbp.engine.registry.NodeRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

class
HttpApiServerTest {

    private HttpApiServer server;
    private FlowManager flowManager;
    private MetricsCollector collector;
    private HttpClient client;

    private static final int PORT = 18080;
    private static final String BASE_URL = "http://localhost:" + PORT;
    private static final String VALID_FLOW_JSON = """
            {
              "id": "test-flow",
              "name": "테스트 플로우",
              "nodes": [{"id": "print", "type": "PrintNode"}],
              "connections": []
            }
            """;

    @BeforeEach
    void setUp() throws Exception {
        NodeRegistry registry = new NodeRegistry();
        registry.register("PrintNode", config -> new PrintNode("print-" + System.nanoTime()));

        FlowEngine engine = new FlowEngine();
        this.flowManager = new FlowManager(engine, registry);

        InfluxDbConfig influxDbConfig = InfluxDbConfig.fromEnv();
        this.collector = new MetricsCollector(influxDbConfig);

        FlowPatchManager patchManager = new FlowPatchManager(this.flowManager, engine, registry);

        this.server = new HttpApiServer(PORT, this.flowManager, this.collector, patchManager);
        this.server.start();

        this.client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        this.server.stop();
    }

    @Test
    @DisplayName("서버 시작/정지 - start() -> 포트 바인딩 확인, stop() -> 정상 종료")
    void startStopTest() throws Exception {
        assertTrue(this.server.isRunning());

        HttpResponse<String> response = this.get("/health");
        assertEquals(200, response.statusCode());

        this.server.stop();
        assertFalse(this.server.isRunning());
    }

    @Test
    @DisplayName("GET /health - 200 OK, status 필드 포함")
    void healthTest() throws Exception {
        HttpResponse<String> resp = this.get("/health");

        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("status"));
    }

    @Test
    @DisplayName("GET /flows - 200 OK, 배포된 플로우 목록 반환")
    void listFlowsTest() throws Exception {
        this.post("/flows", VALID_FLOW_JSON);

        HttpResponse<String> resp = this.get("/flows");

        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("test-flow"));
    }

    @Test
    @DisplayName("POST /flows - 유효한 JSON → 201 Created, 플로우 배포 확인")
    void deployFlowTest() throws Exception {
        HttpResponse<String> resp = this.post("/flows", VALID_FLOW_JSON);

        assertEquals(201, resp.statusCode());
        assertTrue(resp.body().contains("test-flow"));
    }

    @Test
    @DisplayName("POST /flows 잘못된 JSON - 400 Bad Request")
    void deployInvalidJsonTest() throws Exception {
        HttpResponse<String> resp = this.post("/flows", "{invalid json}");

        assertEquals(400, resp.statusCode());
    }

    @Test
    @DisplayName("DELETE /flows/{id} - 존재하는 플로우 삭제 → 200 OK")
    void deleteFlowTest() throws Exception {
        this.post("/flows", VALID_FLOW_JSON);

        HttpResponse<String> resp = this.delete("/flows/test-flow");

        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("message"));
    }

    @Test
    @DisplayName("DELETE /flows/{id} 없는 id - 404 Not Found")
    void deleteNonExistentFlowTest() throws Exception {
        HttpResponse<String> resp = this.delete("/flows/nonExistent");

        assertEquals(404, resp.statusCode());
    }

    @Test
    @DisplayName("GET /flows/{id}/metrics - 배포된 플로우의 메트릭 JSON 반환")
    void flowMetricsTest() throws Exception {
        this.post("/flows", VALID_FLOW_JSON);

        HttpResponse<String> resp = this.get("/flows/test-flow/metrics");

        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("nodes"));
    }

    @Test
    @DisplayName("존재하지 않는 경로 - 404 Not Found")
    void notFoundPathTest() throws Exception {
        HttpResponse<String> resp = this.get("/notFound");

        assertEquals(404, resp.statusCode());
    }

    @Test
    @DisplayName("잘못된 HTTP 메서드 - 405 Method Not Allowed")
    void methodNotAllowedTest() throws Exception {
        HttpResponse<String> resp = this.delete("/health");

        assertEquals(405, resp.statusCode());
    }

    @Test
    @DisplayName("포트 충돌 - 이미 사용 중인 포트로 시작 시 예외")
    void portConflictTest() {
        FlowPatchManager patchManager = new FlowPatchManager(this.flowManager, new FlowEngine(), new NodeRegistry());
        HttpApiServer conflictServer = new HttpApiServer(PORT, this.flowManager, this.collector, patchManager);

        assertThrows(Exception.class, conflictServer::start);
    }

    @Test
    @DisplayName("Content-Type - 응답 헤더에 application/json 포함")
    void contentTypeTest() throws Exception {
        HttpResponse<String> resp = this.get("/health");

        // ApiResponse에서 응답 헤더에 Content-Type: application/json 을 설정하였음. 클라이언트가 응답을 제이슨으로 해석하도록 알려주는 것
        assertTrue(resp.headers().firstValue("Content-Type")
                .orElse("").contains("application/json"));
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .GET()
                .build();

        return this.client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .build();

        return this.client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .DELETE()
                .build();

        return this.client.send(req, HttpResponse.BodyHandlers.ofString());
    }
}