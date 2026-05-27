package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import com.fbp.engine.metrics.collector.MetricsCollector;
import lombok.Getter;
import lombok.Setter;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

@Setter
@Getter
public class LocalConnection implements Connection {

    /*
    buffer를 LinkedBlockingQueue<Message>로 변경
    deliver(Message) — buffer.put(message) (넣기만 함)
    poll() — buffer.take() (꺼내기, 대기 가능)
    생성자에서 버퍼 크기를 지정할 수 있도록 오버로딩 (기본값 100)
     */

    private final String id;
    private InputPort target;
    private final BlockingQueue<Message> buffer;
    private MetricsCollector metricsCollector;
    private String flowId;

    // 기본 생성자 (버퍼 크기 기본값 100)
    public LocalConnection(String id) {
        this(id, 100);
    }

    // 버퍼 크기 지정할 수 있게 생성자 오버로딩
    public LocalConnection(String id, int capacity) {
        this.id = id;
        this.buffer = new LinkedBlockingQueue<>(capacity);
    }

    public void setMetricsCollector(MetricsCollector metricsCollector, String flowId) {
        this.metricsCollector = metricsCollector;
        this.flowId = flowId;
    }

    // 버퍼에 넣고 target이 있으면 꺼내서 target.receive() 호출
    @Override
    public void deliver(Message message) {
        if (Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        try {
            // put은 공간이 생길때까지 대기
            this.buffer.put(message); // 버퍼에 메시지 저장

            // 메트릭 수집
            if (Objects.nonNull(this.metricsCollector)) {
                long bytes = message.toString().getBytes().length;
                this.metricsCollector.recordWireDeliver(this.flowId, this.id, bytes);
            }
        } catch (InterruptedException e) {
            // 인터럽트 발생 시 현재 스레드의 상태 재설정하고 종료
            Thread.currentThread().interrupt();
        }
    }

    // 소비자(다음 노드)의 스레드에서 호출됨
    @Override
    public Message poll() {
        try {
            // 큐가 비어있으면 데이터가 들어올떄까지 대기(Block)
            return this.buffer.take(); // 메시지를 버퍼에서 꺼냄
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    // 현재 버퍼 크기
    @Override
    public int getBufferSize() {
        return this.buffer.size();
    }
}
