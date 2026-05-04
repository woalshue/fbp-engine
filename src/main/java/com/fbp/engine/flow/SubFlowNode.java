package com.fbp.engine.flow;

import com.fbp.engine.core.*;
import com.fbp.engine.message.Message;
import com.fbp.engine.parser.ConnectionDefinition;
import com.fbp.engine.registry.NodeRegistry;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

// 내부에 Flow를 포함하는 복합 노드
@Slf4j
public class SubFlowNode extends AbstractNode {

    private final Flow internalFlow;
    private final String inputNodeId;
    private final String outputNodeId;
    private final List<Thread> workers = new ArrayList<>();
    private AbstractNode inputNode;
    private AbstractNode outputNode;

    public SubFlowNode(String id, Flow internalFlow, String inputNodeId, String outputNodeId) {
        super(id);
        this.internalFlow = internalFlow;
        this.inputNodeId = inputNodeId;
        this.outputNodeId = outputNodeId;

        addInputPort("in");
        addOutputPort("out");
        this.outputPorts.put("error", new ErrorPort());
    }

    // config 기반 생성자 (제이슨 파싱용)
    @SuppressWarnings("unchecked")
    public SubFlowNode(String id, Map<String, Object> config, NodeRegistry registry) {
        super(id);

        this.inputNodeId = (String) config.get("inputNodeId");
        this.outputNodeId = (String) config.get("outputNodeId");

        // 내부 플로우 구성
        this.internalFlow = new Flow(id + "-internal");

        List<Map<String, Object>> nodeDefs = (List<Map<String, Object>>) config.get("nodes");
        List<Map<String, Object>> connDefs = (List<Map<String, Object>>) config.get("connections");

        // 노드 생성 및 등록
        for(Map<String, Object> nodeDef : nodeDefs) {
            String nodeId = (String) nodeDef.get("id");
            String nodeType = (String) nodeDef.get("type");

            Map<String, Object> nodeConfig = nodeDef.containsKey("config") ? (Map<String, Object>) nodeDef.get("config") : new HashMap<>();

            Node node = registry.create(nodeType, nodeConfig);

            this.internalFlow.addNode((AbstractNode) node);
        }

        // 연결
        if(Objects.nonNull(connDefs)) {
            for(Map<String, Object> connDef : connDefs) {
                ConnectionDefinition conn = new ConnectionDefinition(
                        (String) connDef.get("from"),
                        (String) connDef.get("to")
                );

                this.internalFlow.connect(
                        conn.getSourceNodeId(), conn.getSourcePort(),
                        conn.getTargetNodeId(), conn.getTargetPort()
                );
            }
        }

        addInputPort("in");
        addOutputPort("out");
        this.outputPorts.put("error", new ErrorPort());
    }

    @Override
    public void initialize() {
        super.initialize();

        // 내부 플로우 초기화
        this.internalFlow.initialize();

        // 입력/출력 노드 찾기
        for(AbstractNode node : this.internalFlow.getNodes()) {
            if(node.getId().equals(this.inputNodeId)) {
                this.inputNode = node;
            }

            if(node.getId().equals(this.outputNodeId)) {
                this.outputNode = node;
            }
        }

        if(Objects.isNull(this.inputNode) || Objects.isNull(this.outputNode)) {
            throw new IllegalArgumentException("입력/출력 노드를 찾을 수 없습니다.");
        }

        // 내부 플로우 워커 시작
        for(Connection conn : this.internalFlow.getConnections()) {

            if(conn.getTarget() instanceof DefaultInputPort dip) {
                final AbstractNode finalTarget = (AbstractNode) dip.getOwner();

                Thread worker = new Thread(() -> {
                    while(!Thread.currentThread().isInterrupted()) {
                        Message msg = conn.poll();

                        if(Objects.nonNull(msg)) {
                            finalTarget.process(msg);
                        }
                    }
                }, "SubFlow-Worker-" + finalTarget.getId());

                worker.setDaemon(true);
                worker.start();
                this.workers.add(worker);
            }
        }

        // 출력 노드의 out 포트를 SubFlowNode의 out 포트로 연결
        OutputPort outputNodeOutPort = this.outputNode.getOutputPort("out");

        if(Objects.nonNull(outputNodeOutPort)) {
            Connection outConn = new Connection(getId() + "-out");
            outputNodeOutPort.connect(outConn);

            // 출력 연결 워커
            Thread outWorker = new Thread(() -> {
                while(!Thread.currentThread().isInterrupted()) {
                    Message msg = outConn.poll();

                    if(Objects.nonNull(msg)) {
                        send("out", msg);
                    }
                }
            }, "SubFlow-OutWorker-" + getId());

            outWorker.setDaemon(true);
            outWorker.start();
            this.workers.add(outWorker);
        }

        log.info("[{}] SubFlowNode 초기화 완료", getId());
    }

    @Override
    protected void onProcess(Message message) {

        if (message == null) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        try {
            // 입력 노드로 메시지 전달
            this.inputNode.process(message);
        } catch (Exception e) {
            log.error("[{}] 내부 플로우 처리 중 에러 : {}", getId(), e.getMessage());

            // 에러 메시지 생성 후 error 포트로 전파
            Map<String, Object> errorPayload = new HashMap<>();
            errorPayload.put("nodeId", getId());
            errorPayload.put("errorMessage", e.getMessage());
            errorPayload.put("errorType", e.getClass().getSimpleName());
            errorPayload.put("originalPayload", message.getPayload());
            errorPayload.put("timestamp", System.currentTimeMillis());

            send("error", new Message(errorPayload));
        }
    }

    @Override
    public void shutdown() {

        // 내부 플로우 정지
        this.internalFlow.shutdown();

        // 워커 스레드 정지
        this.workers.forEach(Thread::interrupt);
        this.workers.clear();

        super.shutdown();

        log.info("[{}] SubFlowNode 종료", getId());
    }
}