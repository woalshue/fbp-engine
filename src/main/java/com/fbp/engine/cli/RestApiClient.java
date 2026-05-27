package com.fbp.engine.cli;

import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

// REST API 클라이언트 - 엔진 REST API 호출
// HTTP 클라이언트 (FlowManager REST API 호출)
@Slf4j
public class RestApiClient {

    private final String baseUrl;
    private final HttpClient httpClient;

    public RestApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    // GET 요청
    public String get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .GET()
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    // POST 요청
    public String post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    // POST with author header
    public String post(String path, String body, String author) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json")
                .header("X-User-Id", author)
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    // PATCH 요청
    public String patch(String path, String body, String author) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body))
                .headers("Content-Type", "application/json")
                .header("X-User-Id", author)
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    // DELETE 요청
    public String delete(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .DELETE()
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    // DELETE with author header
    public String delete(String path, String author) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(this.baseUrl + path))
                .DELETE()
                .header("Content-Type", "application/json")
                .header("X-User-Id", author)
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = this.httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        this.checkStatus(response);

        return response.body();
    }

    private void checkStatus(HttpResponse<String> response) throws Exception {
        if (response.statusCode() >= 400) {
            throw new RuntimeException("API 오류 " + response.statusCode() + ": " + response.body());
        }
    }

    public boolean isEngineReachable() {
        try {
            this.get("/health");
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}