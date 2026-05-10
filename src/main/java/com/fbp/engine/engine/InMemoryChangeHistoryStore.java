package com.fbp.engine.engine;

import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
public class InMemoryChangeHistoryStore implements ChangeHistoryStore {

    // 플로우 ID별 변경 이력 저장
    private final Map<String, List<FlowChangeRecord>> history = new ConcurrentHashMap<>();

    // 변경 이력 저장
    @Override
    public void save(FlowChangeRecord record) {

        // computeIfAbsent는 Map에서 키가 없을 때만 값을 생성해서 넣는 메서드
//        this.history.computeIfAbsent(record.getFlowId(), id -> new CopyOnWriteArrayList<>())
//                .add(record);

        String flowId = record.getFlowId(); // record.getFlowId()로 키 조회

        // 해당 키의 리스트가 없으면 새로 생성해서 넣음
        if(!this.history.containsKey(flowId)) {
            this.history.put(flowId, new CopyOnWriteArrayList<>());
        }

        // 리스트를 가져와서 record 추가
        List<FlowChangeRecord> list = this.history.get(flowId);
        list.add(record);

        log.info("[ChangeHistoryStore] 이력 저장: {}", record);
    }

    // 특정 플로우의 전체 변경 이력 조회
    @Override
    public List<FlowChangeRecord> getHistory(String flowId) {

        return Collections.unmodifiableList(
                this.history.getOrDefault(flowId, Collections.emptyList())
        );
    }

    // 특정 플로우의 특정 revision 조회
    @Override
    public Optional<FlowChangeRecord> getRevision(String flowId, String revision) {

        return this.getHistory(flowId).stream()
                .filter(record -> record.getRevision().equals(revision))
                .findFirst();
    }

    // 특정 플로우의 이력 전체 삭제
    @Override
    public void clearHistory(String flowId) {

        this.history.remove(flowId);

        log.info("[ChangeHistoryStore] 이력 삭제: flowId = {}", flowId);
    }
}