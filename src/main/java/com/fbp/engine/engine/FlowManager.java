package com.fbp.engine.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.FlowParserException;
import com.fbp.engine.parser.NodeDefinition;
import com.fbp.engine.registry.NodeRegistry;
import com.fbp.engine.registry.NodeRegistryException;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

// 플로우 CRUD (생명주기) — 런타임 추가/조회/수정/삭제
@Slf4j
public class FlowManager {

    public enum FlowStatus {
        RUNNING, STOPPED
    }

    @Getter
    private static class FlowEntry {

        private final Flow flow;

        @Setter
        private FlowDefinition definition; // final 제거하고 세터 추가함

        @Setter
        private FlowStatus status;

        FlowEntry(Flow flow, FlowDefinition definition) {
            this.flow = flow;
            this.definition = definition;
            this.status = FlowStatus.STOPPED;
        }
    }

    private final FlowEngine engine;
    private final NodeRegistry registry;
    private final Map<String, FlowEntry> flows = new LinkedHashMap<>(); // FlowDefinition의 id, FlowEntry
    private final BridgeConnectionFactory connectionFactory;

    // 생성자
    public FlowManager(FlowEngine engine, NodeRegistry registry, BridgeConnectionFactory connectionFactory) {
        this.engine = engine;
        this.registry = registry;
        this.connectionFactory = connectionFactory;
    }

    // 생성자
    public FlowManager(FlowEngine engine, NodeRegistry registry) {
        this(engine, registry, null);
    }

    // FlowDefinition -> Flow 생성 -> 등록, 실행
    public void deploy(FlowDefinition definition) {

        if (this.flows.containsKey(definition.getId())) {
            throw new FlowParserException("이미 배포된 플로우 id: " + definition.getId());
        }

        Flow flow = this.buildFlow(definition);

        this.engine.register(flow);
        this.engine.startFlow(flow.getId());

        FlowEntry entry = new FlowEntry(flow, definition);
        entry.setStatus(FlowStatus.RUNNING);

        this.flows.put(definition.getId(), entry);
    }

    public void update(FlowDefinition definition) {

        String flowId = definition.getId();

        // 실행 중이면 정지 후 삭제
        if (this.flows.containsKey(flowId)) {
            this.remove(flowId);
        }

        this.deploy(definition); // 재배포
    }

    // flows의 key 값인 FlowDefinition의 id 셋 리턴
    public List<String> list() {

        return Collections.unmodifiableList(new ArrayList<>(this.flows.keySet()));
    }

    public FlowStatus getStatus(String flowId) {

        return this.getEntry(flowId).getStatus();
    }

    public void stop(String flowId) {

        FlowEntry entry = this.getEntry(flowId);

        entry.getFlow().getConnections().forEach(Connection::close); // 브릿지 연결 구독 해지
        entry.getFlow().shutdown();
        entry.setStatus(FlowStatus.STOPPED);
        this.engine.stopFlow(flowId); // 엔진 상태 싱크 맞추려고
    }

    public void restart(String flowId) {

        FlowEntry entry = this.getEntry(flowId);

        try {
            for (Connection conn : entry.getFlow().getConnections()) {
                conn.resubscribe(); // 브릿지 연결 재구독
            }
        } catch (Exception e) {
            throw new RuntimeException("재구독 실패: " + e.getMessage(), e);
        }

        this.engine.startFlow(flowId);
        entry.setStatus(FlowStatus.RUNNING);
    }

    public void remove(String flowId) {

        FlowEntry entry = this.getEntry(flowId);

        if (entry.getStatus() == FlowStatus.RUNNING) {
            this.stop(flowId);
        }

        this.engine.stopFlow(flowId);
        this.flows.remove(flowId);

        // 풀 정리
        if (Objects.nonNull(this.connectionFactory)) {
            this.connectionFactory.removePool(flowId);
        }
    }

    private FlowEntry getEntry(String flowId) {

        FlowEntry entry = this.flows.get(flowId);

        if (Objects.isNull(entry)) {
            throw new FlowParserException("존재하지 않는 플로우 id: " + flowId);
        }

        return entry;
    }

    public FlowDefinition getDefinition(String flowId) {
        return this.getEntry(flowId).getDefinition();
    }

    public Flow getFlow(String flowId) {
        return this.getEntry(flowId).getFlow();
    }

    public void updateDefinition(String flowId, FlowDefinition flowDef) {
        this.getEntry(flowId).setDefinition(flowDef);
    }

    private Flow buildFlow(FlowDefinition definition) {

        Flow flow = new Flow(definition.getId());

        // 노드 생성, 등록
        for (NodeDefinition nodeDef : definition.getNodes()) {

            try {
                Node node = this.registry.create(nodeDef.getType(), nodeDef.getConfig());
                flow.addNode((AbstractNode) node);
            } catch (NodeRegistryException e) {
                throw new FlowParserException("노드 생성 실패: " + nodeDef.getType(), e);
            }
        }

        // 연결 - connectionFactory가 있으면 factory 사용, 없으면 LocalConnection 자동 생성
        for (ConnectionDefinition connDef : definition.getConnections()) {

            if (Objects.nonNull(this.connectionFactory)) {

                Connection connection = this.connectionFactory.create(connDef, definition);
                flow.connect(
                        connDef.getSourceNodeId(), connDef.getSourcePort(),
                        connDef.getTargetNodeId(), connDef.getTargetPort(),
                        connection
                );

            } else {
                flow.connect(
                        connDef.getSourceNodeId(), connDef.getSourcePort(),
                        connDef.getTargetNodeId(), connDef.getTargetPort()
                );
            }
        }

        return flow;
    }
}