package com.fbp.engine.engine;

import com.fbp.engine.core.*;
import com.fbp.engine.metrics.collector.MetricsCollector;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.parser.FlowDefinition;
import com.fbp.engine.parser.FlowParserException;
import com.fbp.engine.parser.NodeDefinition;
import com.fbp.engine.registry.NodeRegistry;
import com.fbp.engine.registry.NodeRegistryException;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

// 동적 변경 (addNode, removeNode, addWire, patch, rollback)
@Slf4j
public class FlowPatchManager {

    private final FlowManager flowManager;
    private final FlowEngine engine;
    private final NodeRegistry registry;
    private final BridgeConnectionFactory connectionFactory;
    private final ChangeHistoryStore historyStore;
    private final Map<String, ReentrantLock> flowLocks = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> revisionCounters = new ConcurrentHashMap<>();
    private final MetricsCollector metricsCollector;

    public FlowPatchManager(FlowManager flowManager, FlowEngine engine, NodeRegistry registry,
                            BridgeConnectionFactory connectionFactory, ChangeHistoryStore historyStore,
                            MetricsCollector metricsCollector) {
        this.flowManager = flowManager;
        this.engine = engine;
        this.registry = registry;
        this.connectionFactory = connectionFactory;
        this.historyStore = historyStore;
        this.metricsCollector = metricsCollector;
    }

    public FlowPatchManager(FlowManager flowManager, FlowEngine engine, NodeRegistry registry, BridgeConnectionFactory connectionFactory, ChangeHistoryStore historyStore) {
        this(flowManager, engine, registry, connectionFactory, historyStore, null);
    }

    public FlowPatchManager(FlowManager flowManager, FlowEngine engine, NodeRegistry registry) {
        this(flowManager, engine, registry, null, new InMemoryChangeHistoryStore(), null);
    }

    // 락
    private ReentrantLock getLock(String flowId) {

        // computeIfAbsent는 Map에서 키가 없을 때만 값을 생성해서 넣는 메서드 (키가 있으면 기존 값을 그대로 반환하고, 람다는 실행되지 않음)
        return this.flowLocks.computeIfAbsent(flowId, id -> new ReentrantLock());
    }

    // revision
    private String nextRevision(String flowId) {
        return String.valueOf(
                this.revisionCounters
                        .computeIfAbsent(flowId, id -> new AtomicInteger(0)) // 없으면 람다 후 다음 체인
                        .incrementAndGet() // 있으면 바로 이쪽 체인
        );
    }

    // 노드 추가 (새 노드 인스턴스 생성, 입력 연결까지 추가되면 메시지 수신 시작) (영향 범위: 신규 노드만)
    public void addNode(String flowId, NodeDefinition nodeDef, String author) {

        ReentrantLock lock = getLock(flowId);
        lock.lock();

        try {
            this.addNodeInternal(flowId, nodeDef, author);
        } finally {
            lock.unlock();
        }
    }

    private void addNodeInternal(String flowId, NodeDefinition nodeDef, String author) {
        FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
        Flow flow = this.flowManager.getFlow(flowId);
        String revision = this.nextRevision(flowId);

        Node node;
        try {
            // config에 id 추가
            Map<String, Object> config = new HashMap<>(nodeDef.getConfig());
            config.put("id", nodeDef.getId());

            node = this.registry.create(nodeDef.getType(), config);
        } catch (NodeRegistryException e) {
            throw new FlowParserException("노드 생성 실패: " + nodeDef.getType(), e);
        }

        flow.addNode((AbstractNode) node);
        node.initialize();

        List<NodeDefinition> newNodes = new ArrayList<>(currentFlowDef.getNodes());
        newNodes.add(nodeDef);
        FlowDefinition newDef = new FlowDefinition(
                currentFlowDef.getId(), currentFlowDef.getName(), currentFlowDef.getDescription(),
                newNodes, new ArrayList<>(currentFlowDef.getConnections()), currentFlowDef.getTransport()
        );
        this.flowManager.updateDefinition(flowId, newDef);

        this.historyStore.save(new FlowChangeRecord(
                revision, flowId, FlowChangeRecord.ADD_NODE,
                "노드 추가: " + nodeDef.getId(), author, currentFlowDef
        ));

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    FlowChangeRecord.ADD_NODE,
                    author,
                    revision,
                    "노드 추가: " + nodeDef.getId()
            );
        }

        log.info("[FlowPatchManager] 노드 추가: flowId={}, nodeId={}", flowId, nodeDef.getId());
    }

    // 노드 제거 (입력 연결 차단 -> in-flight 메시지 처리 완료 -> 노드 종료) (영향 범위: 제거 노드 + 직접 연결된 노드)
    public void removeNode(String flowId, String nodeId, String author) {

        ReentrantLock lock = getLock(flowId);
        lock.lock();

        try {
            this.removeNodeInternal(flowId, nodeId, author);
        } finally {
            lock.unlock();
        }
    }

    private void removeNodeInternal(String flowId, String nodeId, String author) {
        FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
        Flow flow = this.flowManager.getFlow(flowId);

        // 노드 존재 여부 확인
        AbstractNode node = flow.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .map(n -> (AbstractNode) n)
                .orElseThrow(() -> new FlowParserException("존재하지 않는 노드: " + nodeId));

        // 입력 연결 차단
        List<Connection> inputConns = flow.getConnections().stream()
                .filter(conn -> conn.getTarget() != null
                        && conn.getTarget().equals(node.getInputPort(conn.getTarget().getName())))
                .toList();
        inputConns.forEach(Connection::close);

        // in-flight 메시지 처리 완료 대기 (타임아웃 5초)
        long timeout = System.currentTimeMillis() + 5000;
        for (Connection conn : inputConns) {
            while (conn.getBufferSize() > 0 && System.currentTimeMillis() < timeout) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        // 노드 종료
        node.shutdown();

        // 플로우에서 노드 제거
        flow.removeNode(nodeId);

        // 워커 정리
        this.engine.removeWorkers(flowId, nodeId);

        // FlowDefinition 갱신
        List<NodeDefinition> newNodes = currentFlowDef.getNodes().stream()
                .filter(n -> !n.getId().equals(nodeId))
                .toList();

        List<ConnectionDefinition> newConns = currentFlowDef.getConnections().stream()
                .filter(c -> !c.getSourceNodeId().equals(nodeId) && !c.getTargetNodeId().equals(nodeId))
                .toList();

        FlowDefinition newDef = new FlowDefinition(
                currentFlowDef.getId(), currentFlowDef.getName(), currentFlowDef.getDescription(),
                newNodes, newConns, currentFlowDef.getTransport()
        );

        this.flowManager.updateDefinition(flowId, newDef);

        // 이력 저장
        String revision = this.nextRevision(flowId);
        this.historyStore.save(new FlowChangeRecord(
                revision, flowId, FlowChangeRecord.REMOVE_NODE,
                "노드 제거: " + nodeId, author, currentFlowDef
        ));

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    FlowChangeRecord.REMOVE_NODE,
                    author,
                    revision,
                    "노드 제거: " + nodeId
            );
        }

        log.info("[FlowPatchManager] 노드 제거: flowId={}, nodeId={}", flowId, nodeId);
    }

    // 연결 추가 - Connection 객체 생성, 양쪽 노드의 포트에 등록 (영향 범위: 두 노드 간)
    public void addWire(String flowId, String from, String to, String author) {

        ReentrantLock lock = this.getLock(flowId);
        lock.lock();

        try {
            this.addWireInternal(flowId, from, to, author);
        } finally {
            lock.unlock();
        }
    }

    private void addWireInternal(String flowId, String from, String to, String author) {
        FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
        Flow flow = this.flowManager.getFlow(flowId);
        String revision = this.nextRevision(flowId);

        ConnectionDefinition connDef = new ConnectionDefinition(from, to);

        // Connection 생성
        Connection connection;
        if (Objects.nonNull(this.connectionFactory)) {
            connection = this.connectionFactory.create(connDef, currentFlowDef);
        } else {
            String connId = connDef.getSourceNodeId() + "." + connDef.getSourcePort()
                    + "_to_"
                    + connDef.getTargetNodeId() + "." + connDef.getTargetPort();

            connection = new LocalConnection(connId);
        }

        // 플로우에 연결 추가
        flow.connect(
                connDef.getSourceNodeId(), connDef.getSourcePort(),
                connDef.getTargetNodeId(), connDef.getTargetPort(),
                connection
        );

        // FlowEngine에 워커 추가
        this.engine.addWorker(flowId, connection);

        // FlowDefinition 갱신
        List<ConnectionDefinition> newConns = new ArrayList<>(currentFlowDef.getConnections());
        newConns.add(connDef);

        FlowDefinition newFlowDef = new FlowDefinition(
                currentFlowDef.getId(), currentFlowDef.getName(), currentFlowDef.getDescription(),
                new ArrayList<>(currentFlowDef.getNodes()), newConns, currentFlowDef.getTransport()
        );

        this.flowManager.updateDefinition(flowId, newFlowDef);

        // 이력 저장
        this.historyStore.save(new FlowChangeRecord(
                revision, flowId, FlowChangeRecord.ADD_WIRE,
                "연결 추가: " + from + " -> " + to,
                author, currentFlowDef
        ));

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    FlowChangeRecord.ADD_WIRE,
                    author,
                    revision,
                    "연결 추가: " + from + " -> " + to
            );
        }

        log.info("[FlowPatchManager] 연결 추가: flowId = {}, from = {}, to = {}", flowId, from, to);
    }

    // 연결 제거 (큐 drain -> Connection close) (영향 범위: 두 노드 간)
    public void removeWire(String flowId, String wireId, String author) {

        ReentrantLock lock = this.getLock(flowId);
        lock.lock();

        try {
            this.removeWireInternal(flowId, wireId, author);
        } finally {
            lock.unlock();
        }
    }

    private void removeWireInternal(String flowId, String wireId, String author) {
        FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
        Flow flow = this.flowManager.getFlow(flowId);
        String revision = this.nextRevision(flowId);

        // wireId로 Connection 찾기
        Connection targetConn = flow.getConnections().stream()
                .filter(conn -> conn.getId().equals(wireId))
                .findFirst()
                .orElseThrow(() -> new FlowParserException("존재하지 않는 연결: " + wireId));

        // 큐 drain (타임아웃 5초)
        long timeout = System.currentTimeMillis() + 5000;
        while (targetConn.getBufferSize() > 0 && System.currentTimeMillis() < timeout) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        // Connection close
        targetConn.close();

        // 플로우에서 연결 제거
        flow.removeConnection(wireId);

        // 워커 정리
        this.engine.removeWorkers(flowId, wireId);

        // FlowDefinition 갱신
        List<ConnectionDefinition> newConns = currentFlowDef.getConnections().stream()
                .filter(c -> !FlowPatch.wireKey(c).equals(wireId))
                .toList();

        FlowDefinition newFlowDef = new FlowDefinition(
                currentFlowDef.getId(), currentFlowDef.getName(), currentFlowDef.getDescription(),
                new ArrayList<>(currentFlowDef.getNodes()), newConns, currentFlowDef.getTransport()
        );

        this.flowManager.updateDefinition(flowId, newFlowDef);

        // 이력 저장
        this.historyStore.save(new FlowChangeRecord(
                revision, flowId, FlowChangeRecord.REMOVE_WIRE,
                "연결 제거: " + wireId, author, currentFlowDef
        ));

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    FlowChangeRecord.REMOVE_WIRE,
                    author,
                    revision,
                    "연결 제거: " + wireId
            );
        }

        log.info("[FlowPatchManager] 연결 제거: flowId = {}, wireId = {}", flowId, wireId);
    }


    // 노드 설정 변경 (가능하면 hot-reload, 불가능하면 stop/replace/start) (영향 범위: 두 노드 간)
    public void updateConfig(String flowId, String nodeId, Map<String, Object> config, String author) {

        ReentrantLock lock = this.getLock(flowId);
        lock.lock();

        try {
            this.updateConfigInternal(flowId, nodeId, config, author);
        } finally {
            lock.unlock();
        }
    }

    private void updateConfigInternal(String flowId, String nodeId, Map<String, Object> config, String author) {
        FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
        Flow flow = this.flowManager.getFlow(flowId);
        String revision = this.nextRevision(flowId);

        // 노드 존재 여부 확인
        AbstractNode node = flow.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .map(n -> (AbstractNode) n)
                .orElseThrow(() -> new FlowParserException("존재하지 않는 노드: " + nodeId));

        if (node instanceof HotReloadable hr) {
            // hot-reload 가능한 노드
            boolean success = hr.updateConfig(config);

            if (!success) {
                log.warn("[FlowPatchManager] hot-reload 실패, stop/replace/start 진행: nodeId = {}", nodeId);
                this.stopReplaceStart(flowId, nodeId, config, flow, currentFlowDef);
            } else {
                log.info("[FlowPatchManager] hot-reload 성공: nodeId = {}", nodeId);
            }
        } else {
            // hot-reload 불가능한 노드 - stop/replace/start
            this.stopReplaceStart(flowId, nodeId, config, flow, currentFlowDef);
        }

        // FlowDefinition 갱신
        List<NodeDefinition> newNodes = currentFlowDef.getNodes().stream()
                .map(n -> n.getId().equals(nodeId)
                        ? new NodeDefinition(n.getId(), n.getType(), config)
                        : n)
                .toList();

        FlowDefinition newFlowDef = new FlowDefinition(
                currentFlowDef.getId(), currentFlowDef.getName(), currentFlowDef.getDescription(),
                newNodes, new ArrayList<>(currentFlowDef.getConnections()), currentFlowDef.getTransport()
        );
        this.flowManager.updateDefinition(flowId, newFlowDef);

        // 이력 저장
        this.historyStore.save(new FlowChangeRecord(
                revision, flowId, FlowChangeRecord.UPDATE_CONFIG,
                "설정 변경: " + nodeId, author, currentFlowDef
        ));

        if (Objects.nonNull(this.metricsCollector)) {
            this.metricsCollector.recordFlowEvent(
                    flowId,
                    FlowChangeRecord.UPDATE_CONFIG,
                    author,
                    revision,
                    "설정 변경: " + nodeId
            );
        }

        log.info("[FlowPatchManager] 설정 변경: flowId = {}, nodeId = {}", flowId, nodeId);
    }

    // stop/replace/start
    private void stopReplaceStart(String flowId, String nodeId, Map<String, Object> config,
                                  Flow flow, FlowDefinition currentFlowDef) {

        // 해당 노드 타입 찾기
        NodeDefinition nodeDef = currentFlowDef.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .orElseThrow(() -> new FlowParserException("존재하지 않는 노드: " + nodeId));

        // stop (해당 노드 워커 중단)
        this.engine.removeWorkers(flowId, nodeId);

        // 기존 노드 종료
        flow.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .ifPresent(AbstractNode::shutdown);

        // replace (새 설정으로 새 노드 생성)
        Node newNode;
        try {
            newNode = this.registry.create(nodeDef.getType(), config);
        } catch (Exception e) {
            throw new FlowParserException("노드 생성 실패: " + nodeDef.getType(), e);
        }

        // 플로우에서 기존 노드 교체
        flow.replaceNode(nodeId, (AbstractNode) newNode);

        // start (새 노드 초기화 및 워커 재시작)
        newNode.initialize();

        // 해당 노드로 향하는 Connection에 워커 재시작
        flow.getConnections().stream()
                .filter(conn -> Objects.nonNull(conn.getTarget())
                        && conn.getTarget().equals(((AbstractNode) newNode).getInputPort(conn.getTarget().getName())))
                .forEach(conn -> this.engine.addWorker(flowId, conn));

        log.info("[FlowPatchManager] stop/replace/start 완료: nodeId = {}", nodeId);
    }

    // 플로우 핫 패치 (정의 diff 계산 → 위 단위 작업으로 분해하여 순차 실행) (영향 범위: 변경 부분만)
    public void patch(String flowId, FlowDefinition newFlowDef, String author) {

        ReentrantLock lock = this.getLock(flowId);
        lock.lock();

        try {
            FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);

            log.info("[DEBUG] currentFlowDef nodes: {}", currentFlowDef.getNodes().size());
            log.info("[DEBUG] newFlowDef nodes: {}", newFlowDef.getNodes().size());

            String revision = this.nextRevision(flowId);

            // diff 계산
            FlowPatch patch = FlowPatch.diff(currentFlowDef, newFlowDef);

            if (patch.isEmpty()) {
                log.info("[FlowPatchManager] 변경 사항 없음: " + flowId);
                return;
            }

            try {
                this.applyPatch(flowId, patch, author);
            } catch (Exception e) {
                // 실패 시 현재 상태와 원래 상태의 diff로 롤백
                log.error("[FlowPatchManager] 패치 실패, 롤백 시작: {}", e.getMessage());

                try {
                    FlowDefinition partialFlowDef = this.flowManager.getDefinition(flowId);
                    FlowPatch rollbackPatch = FlowPatch.diff(partialFlowDef, currentFlowDef);

                    if (!rollbackPatch.isEmpty()) {
                        this.applyPatch(flowId, rollbackPatch, author);
                    }

                    log.info("[FlowPatchManager] 롤백 완료: flowId = {}", flowId);
                } catch (Exception rollbackEx) {
                    log.error("[FlowPatchManager] 롤백도 실패: {}", rollbackEx.getMessage());
                }

                throw e; // 원래 예외 재던짐
            }

            // 이력 저장
            this.historyStore.save(new FlowChangeRecord(
                    revision, flowId, FlowChangeRecord.PATCH,
                    "패치 적용: 노드추가 = " + patch.getNodesToAdd().size()
                            + ", 노드제거 = " + patch.getNodesToRemove().size()
                            + ", 연결추가 = " + patch.getWiresToAdd().size()
                            + ", 연결제거 = " + patch.getWiresToRemove().size(),
                    author, currentFlowDef
            ));

            if (Objects.nonNull(this.metricsCollector)) {
                this.metricsCollector.recordFlowEvent(
                        flowId,
                        FlowChangeRecord.PATCH,
                        author,
                        revision,
                        "패치 적용: 노드 추가 = " + patch.getNodesToAdd().size() + ", 노드 제거 = " + patch.getNodesToRemove().size()
                );
            }

            log.info("[FlowPatchManager] 패치 완료: flowId = {}", flowId);
        } finally {
            lock.unlock();
        }
    }

    // 변경 이력 조회
    public List<FlowChangeRecord> getHistory(String flowId) {
        return this.historyStore.getHistory(flowId);
    }

    // 롤백 (diff 기반으로 변경 부분만)
    public void rollback(String flowId, String revision, String author) {

        ReentrantLock lock = this.getLock(flowId);
        lock.lock();

        try {
            // 해당 revision의 스냅샷 조회
            FlowChangeRecord record = this.historyStore.getRevision(flowId, revision)
                    .orElseThrow(() -> new FlowParserException("존재하지 않는 revision: " + revision));

            FlowDefinition currentFlowDef = this.flowManager.getDefinition(flowId);
            FlowDefinition snapshotDef = record.getSnapshot(); // 변경 전 상태

            String nextRevision = this.nextRevision(flowId);

            // diff 계산 후 변경 부분만 적용
            FlowPatch patch = FlowPatch.diff(currentFlowDef, snapshotDef);

            if (patch.isEmpty()) {
                log.info("[FlowPatchManager] 롤백할 변경 사항 없음: flowId = {}, revision = {}", flowId, revision);
                return;
            }

            try {
                this.applyPatch(flowId, patch, author);
            } catch (Exception e) {
                log.error("[FlowPatchManager] 롤백 실패, 원상복귀 시도: {}", e.getMessage());

                try {
                    FlowDefinition partialFlowDef = this.flowManager.getDefinition(flowId);
                    FlowPatch recoveryPatch = FlowPatch.diff(partialFlowDef, currentFlowDef);

                    if (!recoveryPatch.isEmpty()) {
                        this.applyPatch(flowId, recoveryPatch, author);
                    }
                } catch (Exception recoveryEx) {
                    log.error("[FlowPatchManager] 원상복귀도 실패: {}", recoveryEx.getMessage());
                }

                throw e;
            }

            // 이력 저장
            this.historyStore.save(new FlowChangeRecord(
                    nextRevision, flowId, FlowChangeRecord.ROLLBACK,
                    "롤백: revision = " + revision + "으로 복원", author, currentFlowDef
            ));

            if (Objects.nonNull(this.metricsCollector)) {
                this.metricsCollector.recordFlowEvent(
                        flowId,
                        FlowChangeRecord.ROLLBACK,
                        author,
                        nextRevision,
                        "롤백: revision = " + revision + "으로 복원"
                );
            }

            log.info("[FlowPatchManager] 롤백 완료: flowId = {}, revision = {}", flowId, revision);
        } finally {
            lock.unlock();
        }
    }

    private void applyPatch(String flowId, FlowPatch patch, String author) {

        // 연결 제거 (노드 제거 전에 먼저)
        for (String wireId : patch.getWiresToRemove()) {
            this.removeWireInternal(flowId, wireId, author);
        }

        // 노드 제거
        for (String nodeId : patch.getNodesToRemove()) {
            this.removeNodeInternal(flowId, nodeId, author);
        }

        // 설정 변경 ← 노드 추가 전으로 이동 (포트가 먼저 생성돼야 함)
        for (Map.Entry<String, Map<String, Object>> entry : patch.getConfigsToUpdate().entrySet()) {
            this.updateConfigInternal(flowId, entry.getKey(), entry.getValue(), author);
        }

        // 노드 추가
        for (NodeDefinition nodeDef : patch.getNodesToAdd()) {
            this.addNodeInternal(flowId, nodeDef, author);
        }

        // 연결 추가
        for (ConnectionDefinition connDef : patch.getWiresToAdd()) {
            this.addWireInternal(flowId,
                    connDef.getSourceNodeId() + ":" + connDef.getSourcePort(),
                    connDef.getTargetNodeId() + ":" + connDef.getTargetPort(),
                    author);
        }
    }
}