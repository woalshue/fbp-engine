package com.fbp.engine.core;

import lombok.Getter;

import java.util.*;

public class Flow {

    @Getter
    private final String id;
    private final Map<String, AbstractNode> nodes = new HashMap<>();
    private final List<Connection> connections = new ArrayList<>();

    // 연결 시도했던 아이디들 저장할 리스트
    private final List<ConnectMeta> connectMetas = new ArrayList<>();

    // 내부적으로만 쓸 연결 메타데이터
    private record ConnectMeta(String sourceNodeId, String targetNodeId) {
    }

    public Flow(String id) {
        this.id = Objects.requireNonNull(id, "Flow ID는 null일 수 없습니다");
    }

    // 노드 등록 (return this로 메서드 체이닝 지원)
    public Flow addNode(AbstractNode node) {

        if (Objects.isNull(node)) {
            throw new IllegalArgumentException("등록할 노드가 null입니다");
        }

        if (this.nodes.containsKey(node.getId())) {
            throw new IllegalArgumentException("이미 존재하는 노드 ID입니다: " + node.getId());
        }

        this.nodes.put(node.getId(), node);

        return this;
    }

    public void removeNode(String nodeId) {

        if(!this.nodes.containsKey(nodeId)) {
            throw new IllegalArgumentException("존재하지 않는 노드 ID: " + nodeId);
        }

        // 해당 노드와 연결된 Connection 제거
        this.connections.removeIf(conn -> {
            String sourceNodeId = conn.getId().split(":")[0];
            String targetNodeId = Objects.nonNull(conn.getTarget())
                    ? conn.getId().split("_to_")[1].split("\\.")[0]
                    : "";

            return sourceNodeId.equals(nodeId) || targetNodeId.equals(nodeId);
        });

        this.nodes.remove(nodeId);
    }

    public void removeConnection(String wireId) {
        this.connections.removeIf(
                conn -> conn.getId().equals(wireId)
        );
    }

    public void replaceNode(String nodeId, AbstractNode newNode) {
        if(!this.nodes.containsKey(nodeId)) {
            throw new IllegalArgumentException("존재하지 않는 노드 ID: " + nodeId);
        }

        this.nodes.put(nodeId, newNode);
    }

    // cross-engine publisher 측 연결 - 소스 노드의 출력 포트에만 연결 (타겟은 다른 엔진)
    public Flow connectOutput(String sourceNodeId, String sourcePort, Connection connection) {
        AbstractNode sourceNode = this.nodes.get(sourceNodeId);
        if (Objects.isNull(sourceNode)) {
            throw new IllegalArgumentException("소스 노드를 찾을 수 없습니다: " + sourceNodeId);
        }
        OutputPort out = sourceNode.getOutputPort(sourcePort);
        if (Objects.isNull(out)) {
            throw new IllegalArgumentException(sourceNodeId + " 출력 포트 없음: " + sourcePort);
        }
        out.connect(connection);
        this.connections.add(connection);
        return this;
    }

    // cross-engine subscriber 측 연결 - 타겟 노드의 입력 포트에만 연결 (소스는 다른 엔진)
    public Flow connectInput(Connection connection, String targetNodeId, String targetPort) {
        AbstractNode targetNode = this.nodes.get(targetNodeId);
        if (Objects.isNull(targetNode)) {
            throw new IllegalArgumentException("대상 노드를 찾을 수 없습니다: " + targetNodeId);
        }
        InputPort in = targetNode.getInputPort(targetPort);
        if (Objects.isNull(in)) {
            throw new IllegalArgumentException(targetNodeId + " 입력 포트 없음: " + targetPort);
        }
        connection.setTarget(in);
        this.connections.add(connection);
        return this;
    }

    // 기존 4개 파라미터 버전 - LocalConnection 자동 생성
    public Flow connect(String sourceNodeId, String sourcePort,
                        String targetNodeId, String targetPort) {

        String connectionId = String.format("%s:%s->%s:%s",
                sourceNodeId, sourcePort, targetNodeId, targetPort);
        LocalConnection connection = new LocalConnection(connectionId);

        return connect(sourceNodeId, sourcePort, targetNodeId, targetPort, connection);
    }

    // 연결 생성 (return this)
    public Flow connect(String sourceNodeId, String sourcePort,
                        String targetNodeId, String targetPort, Connection connection) {

        if (Objects.isNull(sourceNodeId) || sourceNodeId.isBlank() ||
                Objects.isNull(sourcePort) || sourcePort.isBlank() ||
                Objects.isNull(targetNodeId) || targetNodeId.isBlank() ||
                Objects.isNull(targetPort) || targetPort.isBlank()
        ) {
            throw new IllegalArgumentException("파라미터로 전달된 값이 널이거나 비어있습니다");
        }

        // 나중에 validate()에서 확인 위해 ID들만 따로 저장
        this.connectMetas.add(new ConnectMeta(sourceNodeId, targetNodeId));

        // 노드 존재 여부 확인
        AbstractNode sourceNode = this.nodes.get(sourceNodeId);
        AbstractNode targetNode = this.nodes.get(targetNodeId);

        if (Objects.isNull(sourceNode)) {
            throw new IllegalArgumentException("소스 노드를 찾을 수 없습니다.");
        }

        if (Objects.isNull(targetNode)) {
            throw new IllegalArgumentException("대상 노드를 찾을 수 없습니다.");
        }

        // 포트 존재 여부 확인
        OutputPort out = sourceNode.getOutputPort(sourcePort);
        InputPort in = targetNode.getInputPort(targetPort);

        if (Objects.isNull(out)) {
            throw new IllegalArgumentException(sourceNodeId + " 노드에 출력 포트가 없습니다: " + sourcePort);
        }

        if (Objects.isNull(in)) {
            throw new IllegalArgumentException(targetNodeId + " 노드에 입력 포트가 없습니다: " + targetPort);
        }

//        // "소스ID:포트->대상ID:포트"
//        String connectionId = String.format("%s:%s->%s:%s", sourceNodeId, sourcePort, targetNodeId, targetPort);
//        LocalConnection connection = new LocalConnection(connectionId);

        out.connect(connection);
        connection.setTarget(in);
        this.connections.add(connection);

        return this;
    }

    // 모든 노드의 initialize() 호출
    public void initialize() {
        for (AbstractNode node : this.nodes.values()) {
            node.initialize();
        }
    }

    // 모든 노드의 shutdown() 호출
    public void shutdown() {
        for (AbstractNode node : this.nodes.values()) {
            node.shutdown();
        }
    }

    // @Getter 쓰면 필드 그대로 노출됨
    // 외부에서 수정 방지 위해 (캡슐화)
    public Collection<AbstractNode> getNodes() {
        return this.nodes.values();
    }

    public List<Connection> getConnections() {
        return Collections.unmodifiableList(this.connections);
    }

    public List<String> validate() {

        List<String> errors = new ArrayList<>();

        // 노드가 0개이면 에러
        if (this.nodes.isEmpty()) {
            errors.add("에러: Flow에 등록된 노드가 0개입니다.");
        }

        // 잘못된 노드 ID로 connect() 시 에러 (이미 예외가 발생하겠지만, validate()에서도 재확인)
        // 저장해둔 ID들이 실제 nodes 맵에 존재하는지
        for (ConnectMeta connectMeta : connectMetas) {

            // 소스 노드 아이디 확인
            if (!this.nodes.containsKey(connectMeta.sourceNodeId)) {
                errors.add("에러: 존재하지 않는 소스 노드 ID -> " + connectMeta.sourceNodeId);
            }

            // 대상 노드 아이디 확인
            if (!this.nodes.containsKey(connectMeta.targetNodeId)) {
                errors.add("에러: 존재하지 않는 대상 노드 ID -> " + connectMeta.targetNodeId);
            }
        }

        // 순환참조탐지 (DFS)
        Map<String, String> nodeStates = new HashMap<>(); // 모든 노드의 상태를 관리할 맵

        // 기본값 UNVISITED 로 세팅
        for (String nodeId : this.nodes.keySet()) {
            nodeStates.put(nodeId, "UNVISITED");
        }

        for (String nodeId : nodes.keySet()) {

            if ("UNVISITED".equals(nodeStates.get(nodeId))) {

                if (hasCycleDfs(nodeId, nodeStates)) {
                    errors.add("에러: Flow 내에 순환 참조 탐지되었습니다.");
                    break; // 순환 하나라도 발견되면 중단
                }
            }
        }

        return errors;
    }

//    private boolean hasCycleDfs(String currentId, Map<String, String> nodeStates) {
//
//        // 현재 노드 방문중 상태로
//        nodeStates.put(currentId, "VISITING");
//
//        // 현재 노드에서 출발하는 모든 연결 확인
//        for (Connection connection : this.connections) {
//
//            // 커넥션 ID에서 소스 노드 ID 추출 (timer:out->logger:in 에서 timer 추출)
//            String sourceNodeId = connection.getId().split(":")[0];
//
//            if(sourceNodeId.equals(currentId)) {
//
//                // 대상 노드 ID 추출 (timer:out->logger:in 에서 logger 추출)
//                String targetNodeId = connection.getId().split(">")[1].split(":")[0];
//
//                String targetState = nodeStates.get(targetNodeId);
//
//                // 방문중인 노드를 다시 만났다면 순환 발생
//                if("VISITING".equals(targetState)) {
//                    return true;
//                }
//
//                // 아직 방문하지 않은 노드라면 재귀적으로 탐색
//                if("UNVISITED".equals(targetState)) {
//
//                    if(hasCycleDfs(targetNodeId, nodeStates)) {
//                        return true;
//                    }
//                }
//            }
//        }
//
//        // 현재 노드에서 계속 나아가는 모든 경로에 순환이 없으면 방문완료 처리
//        nodeStates.put(currentId, "VISITED");
//
//        return false;
//    }

    private boolean hasCycleDfs(String currentId, Map<String, String> nodeStates) {

        // 현재 노드 방문중 상태로
        nodeStates.put(currentId, "VISITING");

        // 현재 노드에서 출발하는 모든 연결 확인
        for (ConnectMeta meta : this.connectMetas) {
            if(meta.sourceNodeId.equals(currentId)) {
                String targetState = nodeStates.get(meta.targetNodeId());

                if("VISITING".equals(targetState)) {
                    return true;
                }

                if("UNVISITED".equals(targetState)) {
                    if(hasCycleDfs(meta.targetNodeId(), nodeStates)) {
                        return true;
                    }
                }
            }
        }

        // 현재 노드에서 계속 나아가는 모든 경로에 순환이 없으면 방문완료 처리
        nodeStates.put(currentId, "VISITED");

        return false;
    }
}
