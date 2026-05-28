package com.fbp.engine.parser;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fbp.engine.metrics.collector.DomainMetricDefinition;
import lombok.Getter;

import java.util.*;

// 플로우 정의 데이터 객체 (노드 목록, 연결 목록)
@Getter
@JsonIgnoreProperties(ignoreUnknown = true)
public class FlowDefinition {

    private final String id;
    private final String name;
    private final String description;
    private final List<NodeDefinition> nodes;
    private final List<ConnectionDefinition> connections;
    private final TransportDefinition transport;
    private final List<DomainMetricDefinition> domainMetrics; // 추가함

    @JsonCreator
    public FlowDefinition(
            @JsonProperty("id") String id,
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("nodes") List<NodeDefinition> nodes,
            @JsonProperty("connections") List<ConnectionDefinition> connections,
            @JsonProperty("transport") TransportDefinition transport,
            @JsonProperty("domainMetrics") List<DomainMetricDefinition> domainMetrics) {

        this.id = id;
        this.name = name;
        this.description = description;
        this.nodes = nodes != null ? Collections.unmodifiableList(nodes) : Collections.emptyList();
        this.connections = connections != null ? Collections.unmodifiableList(connections) : Collections.emptyList();
        this.transport = transport;
        this.domainMetrics = domainMetrics != null ? Collections.unmodifiableList(domainMetrics) : Collections.emptyList();
    }


    // domainMetrics 안 받는 생성자
    public FlowDefinition(String id, String name, String description,
                          List<NodeDefinition> nodes, List<ConnectionDefinition> connections, TransportDefinition transport) {
        this(id, name, description, nodes, connections, transport, null);
    }

    public boolean isMqttTransport() {
        return Objects.nonNull(this.transport) && "mqtt".equals(this.transport.getType());
    }

    // id로 특정 노드 정의 조회
    public Optional<NodeDefinition> getNode(String id) {
        return this.nodes.stream()
                .filter(nodeDefinition -> nodeDefinition.getId().equals(id))
                .findFirst();
    }

    // 모든 연결이 존재하는 노드를 참조하는지 검증
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        Set<String> nodeIds = new HashSet<>();

        // nodes 안에 있는 NodeDefinition의 아이디를 nodeIds에 전부 집어넣음
        this.nodes.forEach(nodeDefinition -> nodeIds.add(nodeDefinition.getId()));

        // connections 안에 있는 ConnectionDefinition의 소스 노드 아이디와 타겟 노드 아이디들이 nodeIds에 있는지 검증하고, 없으면 errors에 집어넣음
        for (ConnectionDefinition conn : this.connections) {
            if (!nodeIds.contains(conn.getSourceNodeId())) {
                errors.add("존재하지 않는 소스 노드: " + conn.getSourceNodeId());
            }

            if (!nodeIds.contains(conn.getTargetNodeId())) {
                errors.add("존재하지 않는 타겟 노드: " + conn.getTargetNodeId());
            }
        }

        return errors;
    }
}