package com.fbp.engine.engine;

import com.fbp.engine.parser.FlowDefinition;
import lombok.Getter;

// 플로우에 가해진 변경 하나하나를 기록하는 데이터 객체
@Getter
public class FlowChangeRecord {

    // 누가 언제 무엇을 바꿨는지 추적
    // 누가 - author
    // 언제 - timestamp
    // 무엇을 - changeType + description

    private final String revision; // 변경 번호 (예: 1, 2, 3) (롤백 시 이 번호로 특정 시점 찾음)
    private final String flowId; // 어떤 플로우가 변경됐는지
    private final String changeType; // 무엇이 변경됐는지 (변경 타입 상수 중 하나)
    private final String description; // 변경 내용을 읽을 수 있는 형태로 설명 (예: 노드 추가: sensor-1)
    private final String author; // 변경자 (누가) (시스템, 사용자ID, API 호출자 등)
    private final FlowDefinition snapshot; // 변경 전 FlowDefinition 스냅샷. 롤백 시 이 스냅샷을 기준으로 현재 상태와 diff를 계산해서 변경된 부분만 되돌림
    private final long timestamp; // 언제 변경됐는지

    public FlowChangeRecord(String revision, String flowId, String changeType, String description, String author, FlowDefinition snapshot) {
        this.revision = revision;
        this.flowId = flowId;
        this.changeType = changeType;
        this.description = description;
        this.author = author;
        this.snapshot = snapshot;
        this.timestamp = System.currentTimeMillis();
    }

    // 변경 타입 상수 (changeType)
    public static final String ADD_NODE = "ADD_NODE";
    public static final String REMOVE_NODE = "REMOVE_NODE";
    public static final String ADD_WIRE = "ADD_WIRE";
    public static final String REMOVE_WIRE = "REMOVE_WIRE";
    public static final String UPDATE_CONFIG = "UPDATE_CONFIG";
    public static final String PATCH = "PATCH";
    public static final String ROLLBACK = "ROLLBACK";

    @Override
    public String toString() {
        return String.format("[%d] revision=%s, flowId=%s, changeType=%s, author=%s, description=%s",
                this.timestamp, this.revision, this.flowId, this.changeType, this.author, this.description);
    }
}
