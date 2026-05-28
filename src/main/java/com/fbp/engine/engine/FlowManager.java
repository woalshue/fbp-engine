package com.fbp.engine.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.metrics.collector.MetricsCollector;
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

        @Setter
        private long startTime = 0;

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
    private final MetricsCollector metricsCollector; // deploy/stop/remove 시 flow_events 기록
    private final String engineId; // null이면 단일 엔진 모드, 설정 시 분산 플로우 활성화

    public FlowManager(FlowEngine engine, NodeRegistry registry,
                       BridgeConnectionFactory connectionFactory,
                       MetricsCollector metricsCollector) {
        this(engine, registry, connectionFactory, metricsCollector, null);
    }

    public FlowManager(FlowEngine engine, NodeRegistry registry,
                       BridgeConnectionFactory connectionFactory,
                       MetricsCollector metricsCollector,
                       String engineId) {
        this.engine = engine;
        this.registry = registry;
        this.connectionFactory = connectionFactory;
        this.metricsCollector = metricsCollector;
        this.engineId = engineId;
    }

    public FlowManager(FlowEngine engine, NodeRegistry registry, BridgeConnectionFactory connectionFactory) {
        this(engine, registry, connectionFactory, null, null);
    }

    public FlowManager(FlowEngine engine, NodeRegistry registry) {
        this(engine, registry, null, null, null);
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
        entry.setStartTime(System.currentTimeMillis());

        this.flows.put(definition.getId(), entry);

        // flow_events 기록
        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    definition.getId(),
                    "DEPLOY",
                    "system",
                    null,
                    "플로우 배포: " + definition.getId()
            );
        }
    }

    public void update(FlowDefinition definition) {

        String flowId = definition.getId();

        // 실행 중이면 정지 후 삭제
        if (this.flows.containsKey(flowId)) {
            this.remove(flowId);
        }

        this.deploy(definition); // 재배포

        // UPDATE 이벤트 명시적 기록 (remove + deploy 각각에서 이미 flow_events가 기록되기는 하지만)
        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    "UPDATE",
                    "system",
                    null,
                    "플로우 업데이트: " + flowId
            );
        }
    }

    // flows의 key 값인 FlowDefinition의 id 셋 리턴
    public List<String> list() {

        return Collections.unmodifiableList(new ArrayList<>(this.flows.keySet()));
    }

    public FlowStatus getStatus(String flowId) {

        return this.getEntry(flowId).getStatus();
    }

    public void start(String flowId) {
        FlowEntry entry = this.getEntry(flowId);


        if (entry.getStatus() == FlowStatus.RUNNING) {
            throw new FlowParserException("이미 실행 중인 플로우: " + flowId);
        }

        this.engine.startFlow(flowId);
        entry.setStatus(FlowStatus.RUNNING);
        entry.setStartTime(System.currentTimeMillis());

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    "START",
                    "system",
                    null,
                    "플로우 시작: " + flowId
            );
        }
    }

    public void stop(String flowId) {

        FlowEntry entry = this.getEntry(flowId);

        entry.getFlow().getConnections().forEach(Connection::close); // 브릿지 연결 구독 해지
        entry.getFlow().shutdown();
        entry.setStatus(FlowStatus.STOPPED);
        this.engine.stopFlow(flowId); // 엔진 상태 싱크 맞추려고

        // flow_events 기록
        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    "STOP",
                    "system",
                    null,
                    "플로우 정지: " + flowId
            );
        }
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
        entry.setStartTime(System.currentTimeMillis());

        // flow_events 기록
        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    "RESTART",
                    "system",
                    null,
                    "플로우 재시작: " + flowId
            );
        }
    }

    public void remove(String flowId) {

        FlowEntry entry = this.getEntry(flowId);

        if (entry.getStatus() == FlowStatus.RUNNING) {
            this.stop(flowId);
        }

        this.engine.stopFlow(flowId);
        this.flows.remove(flowId);

        // flow_events 기록
        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    "REMOVE",
                    "system",
                    null,
                    "플로우 제거: " + flowId
            );
        }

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

        // 노드 생성 - 분산 모드이면 이 엔진 소유 노드만 생성
        for (NodeDefinition nodeDef : definition.getNodes()) {
            if (!isOwnedByThisEngine(nodeDef)) {
                continue;
            }

            try {
                Map<String, Object> config = new HashMap<>(nodeDef.getConfig());
                config.put("id", nodeDef.getId());

                Node node = this.registry.create(nodeDef.getType(), config);
                flow.addNode((AbstractNode) node);
            } catch (NodeRegistryException e) {
                throw new FlowParserException("노드 생성 실패: " + nodeDef.getType(), e);
            }
        }

        // 연결 처리
        for (ConnectionDefinition connDef : definition.getConnections()) {
            String srcEngine = definition.getNode(connDef.getSourceNodeId())
                    .map(n -> n.getEngine()).orElse(null);
            String tgtEngine = definition.getNode(connDef.getTargetNodeId())
                    .map(n -> n.getEngine()).orElse(null);

            boolean isCrossEngine = this.engineId != null
                    && Objects.nonNull(srcEngine)
                    && Objects.nonNull(tgtEngine)
                    && !srcEngine.equals(tgtEngine);

            if (isCrossEngine) {
                if (this.engineId.equals(srcEngine)) {
                    // Publisher 측: 소스가 이 엔진 → 출력 포트에만 연결
                    Connection conn = this.connectionFactory.createCrossEnginePublisher(connDef, definition);
                    flow.connectOutput(connDef.getSourceNodeId(), connDef.getSourcePort(), conn);
                    log.info("[FlowManager] CrossEngine Publisher 연결: {}:{} → topic", connDef.getSourceNodeId(), connDef.getSourcePort());
                } else if (this.engineId.equals(tgtEngine)) {
                    // Subscriber 측: 타겟이 이 엔진 → 입력 포트에만 연결
                    Connection conn = this.connectionFactory.createCrossEngineSubscriber(connDef, definition);
                    flow.connectInput(conn, connDef.getTargetNodeId(), connDef.getTargetPort());
                    log.info("[FlowManager] CrossEngine Subscriber 연결: topic → {}:{}", connDef.getTargetNodeId(), connDef.getTargetPort());
                }
                // 이 엔진과 무관한 연결은 스킵
            } else {
                // 양쪽 노드가 모두이 엔진 소유인지 확인
                NodeDefinition srcNode = definition.getNode(connDef.getSourceNodeId()).orElse(null);
                NodeDefinition tgtNode = definition.getNode(connDef.getTargetNodeId()).orElse(null);

                if (this.engineId != null) {
                    boolean srcOwned = srcNode == null || isOwnedByThisEngine(srcNode);
                    boolean tgtOwned = tgtNode == null || isOwnedByThisEngine(tgtNode);
                    if (!srcOwned || !tgtOwned) {
                        continue; // 이 엔진과 무관한 연결 스킵
                    }
                }

                // 단일 엔진 내 연결 또는 단일 엔진 모드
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
        }

        return flow;
    }

    // 이 엔진이 소유한 노드인지 확인 (engineId=null이면 모든 노드 소유)
    private boolean isOwnedByThisEngine(NodeDefinition nodeDef) {
        if (this.engineId == null) return true; // 단일 엔진 모드
        if (nodeDef.getEngine() == null) return true; // engine 필드 없으면 모든 엔진에서 생성
        return this.engineId.equals(nodeDef.getEngine());
    }

    public long getStartTime(String flowId) {
        return this.getEntry(flowId).getStartTime();
    }
}