package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.function.Predicate;

public class TimeWindowRuleNode extends AbstractNode {

    private final Predicate<Message> condition;
    private final long windowMs; // 시간 창 크기
    private final int threshold; // 발생 횟수 기준
    private final Queue<Long> events = new ArrayDeque<>(); // 시간 창 내 조건 만족 이벤트 기록

    public TimeWindowRuleNode(String id, Predicate<Message> condition, long windowMs, int threshold) {
        super(id);
        this.condition = condition;
        this.windowMs = windowMs;
        this.threshold = threshold;

        addInputPort("in");
        addOutputPort("alert");
        addOutputPort("pass");
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다");
        }

        long now = System.currentTimeMillis(); // 현재 시간을 잼

        // 조건 평가
        if(this.condition.test(message)) { // 메시지가 조건에 맞으면 (예: 온도 > 30)

            // 만족 시 현재 시각을 events에 추가
            this.events.offer(now); // 지금 이 순간(시각) 만족했음을 큐에 추가
        }

        // windowMs보다 오래된 이벤트 제거
        while(!this.events.isEmpty() && now - this.events.peek() > this.windowMs) { // 제일 오래된 기록 꺼내서(peek) 현재시각(now)과의 차이가 windowMs보다 크면
            this.events.poll(); // 지워버림 (poll)
        }

        // events 크기 >= threshold이면 send("alert", message), 아니면 send("pass", message)
        if(this.events.size() >= this.threshold) { // 큐에 남은 기록이 기준 횟수 이상이면 경고
            send("alert", message);
        } else {
            send("pass", message); // 아니면 그냥 통과
        }
    }
}

// ProtocolNodeTest
// RuleNodeTest
// [ERROR]   ProtocolNodeTest.reconnectTest:139 expected: <ERROR> but was: <CONNECTING>
//[ERROR]   RuleNodeTest.conditionUnsatisfyMismatchTest:50 expected: <1> but was: <0>