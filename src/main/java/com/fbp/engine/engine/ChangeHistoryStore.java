package com.fbp.engine.engine;

import java.util.List;
import java.util.Optional;

public interface ChangeHistoryStore {

    // 변경 이력 저장
    void save(FlowChangeRecord record);

    // 특정 플로우의 전체 변경 이력 조회
    List<FlowChangeRecord> getHistory(String flowId);

    // 특정 플로우의 특정 revision 조회
    Optional<FlowChangeRecord> getRevision(String flowId, String revision);

    // 특정 플로우의 이력 전체 삭제
    void clearHistory(String flowId);
}
