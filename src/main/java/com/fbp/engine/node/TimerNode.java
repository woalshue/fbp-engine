package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

// 일정 주기마다 현재 시각과 실행 횟수가 담긴 메시지를 생성하여 전송하는 노드
@Slf4j
public class TimerNode extends AbstractNode {

    private final long intervalMs;
    private int tickCount = 0;
    private ScheduledExecutorService scheduler;

    // 노드 ID와 발생주기(밀리초) 받음
    public TimerNode(String id, long intervalMs) {
        super(id);
        this.intervalMs = intervalMs;

        // 출력 포트
        addOutputPort("out");
    }

    @Override
    public void initialize() {
        // 부모의 로그 출력 유지
        super.initialize();

        // 1개 스레드 사용하는 스케줄러 생성
        this.scheduler = Executors.newSingleThreadScheduledExecutor();

        // 고정 지연 주기로 작업 예약 (0초 뒤 시작, intervalMs 마다 반복)
        this.scheduler.scheduleAtFixedRate(this::generateTick, 0, intervalMs, TimeUnit.MILLISECONDS);

        log.info("[{}] Timer started with interval {}ms", getId(), intervalMs);
    }

    // 실제 메시지 생성하고 전송함
    private void generateTick() {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("tick", tickCount++);
            payload.put("timestamp", System.currentTimeMillis());

            Message message = new Message(payload);

            send("out", message);
        } catch (Exception e) {
            log.error("[{}] Error during tick generation", getId(), e);
        }
    }

    @Override
    protected void onProcess(Message message) {
        // 빈 구현 - TimerNode는 외부 메시지를 처리하지 않음
    }

    @Override
    public void shutdown() {
        if (Objects.nonNull(this.scheduler) && !this.scheduler.isShutdown()) {

            this.scheduler.shutdown();

            try {
                // 최대 1초 동안 작업 종료를 대기
                if (!this.scheduler.awaitTermination(1, TimeUnit.SECONDS)) {
                    this.scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                this.scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }

        super.shutdown();
    }
}
