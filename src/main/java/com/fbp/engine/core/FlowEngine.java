package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import com.fbp.engine.metrics.collector.MetricsCollector;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class FlowEngine {

    // 엔진의 상태를 정의하는 Enum
    public enum State {
        INITIALIZED, RUNNING, STOPPED
    }

    private final Map<String, Flow> flows;

    // 각 플로우 ID 별 상태 관리하기 위한
    private final Map<String, State> flowStates;

    private final Map<String, List<Thread>> flowWorkers = new ConcurrentHashMap<>(); // 플로우별 워커 관리

    @Getter
    private State state;

    // 추가
    private final MetricsCollector metricsCollector;

    public FlowEngine(MetricsCollector metricsCollector) {
        this.flows = new ConcurrentHashMap<>(); // 스레드 안정성 위해서 해시맵 말고.
        this.flowStates = new ConcurrentHashMap<>(); // 개별 상태 저장하는 곳
        this.state = State.INITIALIZED;
        this.metricsCollector = metricsCollector;
    }

    public FlowEngine() {
        this(null); // 기본값 널 (선택적)
    }

    // 플로우를 flows 맵에 등록
    // [Engine] 플로우 'flowId' 등록됨 로그 출력
    public void register(Flow flow) {

        if (Objects.isNull(flow)) {
            throw new IllegalArgumentException("파라미터로 전달된 등록할 flow가 null입니다.");
        }

        this.flows.put(flow.getId(), flow);
        this.flowStates.put(flow.getId(), State.INITIALIZED);

        log.info("[Engine] 플로우 '{}' 등록됨", flow.getId());
    }

    public void startFlow(String flowId) {

        if (Objects.isNull(flowId) || flowId.isBlank()) {
            throw new IllegalArgumentException("파라미터로 전달된 flowId가 null이거나 비어있습니다.");
        }

        // flows에서 flowId 조회
        Flow flow = this.flows.get(flowId);

        // 없으면 예외 던짐
        if (Objects.isNull(flow)) {
            throw new IllegalArgumentException("존재하지 않는 플로우 ID입니다: " + flowId);
        }

        // 유효성 검증
        List<String> errors = flow.validate();

        // 에러 있으면 예외 던짐
        if (!errors.isEmpty()) {
            throw new IllegalStateException("플로우 유효성 검증 에러: " + String.join(", ", errors));
        }

        flow.initialize();

        // 워커 자동 생성
        for (Connection conn : flow.getConnections()) {
            if(conn instanceof LocalConnection lc) {
                lc.setMetricsCollector(this.metricsCollector, flowId);
            } else if(conn instanceof MqttBridgeConnection mc) {
                mc.setMetricsCollector(this.metricsCollector, flowId);
            }

            this.addWorker(flowId, conn);
        }

        this.flowStates.put(flowId, State.RUNNING);
        this.state = State.RUNNING;

        log.info("[Engine] 플로우 '{}' 시작됨", flowId);
    }

    // 하나만 셧다운
    public void stopFlow(String flowId) {

        Flow flow = this.flows.get(flowId);

        if (Objects.nonNull(flow)) {
            flow.shutdown();
            this.stopWorkers(flowId);
            this.flowStates.put(flowId, State.STOPPED);

            log.info("[Engine] 플로우 '{}' 정지됨", flowId);
        }
    }

    // 전체 셧다운
    public void shutdown() {

        for (Flow flow : this.flows.values()) {
            flow.shutdown();
            this.stopWorkers(flow.getId());
            this.flowStates.put(flow.getId(), State.STOPPED);
        }

        this.state = State.STOPPED;
    }

    private void stopWorkers(String flowId) {
        List<Thread> workers = this.flowWorkers.remove(flowId);

        if (Objects.nonNull(workers)) {
            workers.forEach(Thread::interrupt);
            log.debug("[Engine] 플로우 '{}' 워커 {}개 정지", flowId, workers.size());
        }
    }

    // 기존 addWorker
//    public void addWorker(String flowId, Connection conn) {
//        if(conn.getTarget() instanceof DefaultInputPort dip) {
//            final Node targetNode = dip.getOwner();
//
//            Thread worker = new Thread(() -> {
//                while(!Thread.currentThread().isInterrupted()) {
//                    Message msg = conn.poll();
//
//                    if(Objects.nonNull(msg)) {
//                        try {
//                            targetNode.process(msg);
//                        } catch (Exception e) {
//                            log.error("[Worker] {} 처리 중 예외: {}", targetNode.getId(), e.getMessage());
//                        }
//                    }
//                }
//            }, "Worker-" + targetNode.getId() + "-" + flowId);
//
//            worker.setDaemon(true);
//            worker.start();
//            this.flowWorkers.computeIfAbsent(flowId, id -> new ArrayList<>())
//                    .add(worker);
//
//            log.debug("[Engine] 워커 추가: flowId = {}, nodeId = {}", flowId, targetNode.getId());
//        }
//    }

    public void addWorker(String flowId, Connection conn) {
        if (conn.getTarget() instanceof DefaultInputPort dip) {
            final Node targetNode = dip.getOwner();

            Thread worker = new Thread(() -> {
                while (!Thread.currentThread().isInterrupted()) {
                    Message msg = conn.poll();

                    if (Objects.nonNull(msg)) {
                        try {
                            if (Objects.nonNull(metricsCollector)) {
                                // 큐 적체량 기록
                                metricsCollector.recordWireQueueSize(flowId, conn.getId(), conn.getBufferSize());

                                // 메트릭 수집 - NODE_IN
                                long bytes = msg.toString().getBytes().length;
                                metricsCollector.recordNodeIn(flowId, targetNode.getId(), bytes);
                            }

                            long start = System.nanoTime();
                            targetNode.process(msg);
                            long elapsed = System.nanoTime() - start;

                            // 메트릭 수집 - NODE_PROCESS
                            if (Objects.nonNull(metricsCollector)) {
                                metricsCollector.recordNodeProcess(flowId, targetNode.getId(), elapsed);
                            }

                        } catch (Exception e) {
                            log.error("[Worker] {} 처리 중 예외: {}", targetNode.getId(), e.getMessage());

                            // 메트릭 수집 - NODE_ERROR
                            if (Objects.nonNull(metricsCollector)) {
                                metricsCollector.recordNodeError(flowId, targetNode.getId());
                            }
                        }
                    }
                }
            }, "Worker-" + targetNode.getId() + "-" + flowId);

            worker.setDaemon(true);
            worker.start();
            this.flowWorkers.computeIfAbsent(flowId, id -> new ArrayList<>()).add(worker);

            log.debug("[Engine] 워커 추가: flowId = {}, nodeId = {}", flowId, targetNode.getId());
        }
    }

    public void removeWorkers(String flowId, String nodeId) {
        List<Thread> workers = this.flowWorkers.get(flowId);

        if (Objects.nonNull(workers)) {
            workers.removeIf(worker -> {
                if (worker.getName().contains("Worker-" + nodeId)) {
                    worker.interrupt();
                    return true;
                }

                return false;
            });

            log.debug("[Engine] 노드 '{}' 워커 제거: flowId = {}", nodeId, flowId);
        }
    }

    // 모든 플로우의 ID와 상태 출력
    public void listFlows() {
        System.out.println("=== [Engine] Flow List Status ===");

        if (this.flows.isEmpty()) {
            System.out.println("등록된 플로우가 없습니다.");
        } else {
            for (String flowId : this.flows.keySet()) {
                System.out.printf("Flow ID : %s | Status : %s%n", flowId, this.flowStates.get(flowId));
            }
        }
    }

    // 외부에서 특정 플로우의 상태를 확인할 수 있는 메서드 추가함
    public State getFlowState(String flowId) {
        return this.flowStates.getOrDefault(flowId, State.INITIALIZED);
    }

    // 등록된 플로우 맵을 반환 - 수정 방지를 위해 Unmodifiable 맵 반환
    public Map<String, Flow> getFlows() {
        return Collections.unmodifiableMap(this.flows);
    }

    public List<Thread> getFlowWorkers(String flowId) {
        return Collections.unmodifiableList(
                this.flowWorkers.getOrDefault(flowId, Collections.emptyList())
        );
    }
}