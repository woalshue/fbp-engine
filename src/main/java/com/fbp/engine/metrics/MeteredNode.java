package com.fbp.engine.metrics;

import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;

// AbstractNode를 extends 하면 안 됨. MeterNode는 기존 노드를 감싸는 프록시 역할이라 직접 노드 로직을 구현하지 않음
// AbstractNode를 extends 하면 onProcess() 같은 추상메서드를 구현해야 하고, 포트 등록도 따로 해야 해서 프록시 패턴의 의미가 없어짐
public class MeteredNode implements Node {

    // delegate: 대리자
    private final Node delegate;
    private final MetricsCollector collector;

    public MeteredNode(Node delegate, MetricsCollector collector) {
        this.delegate = delegate;
        this.collector = collector;
    }

    @Override
    public String getId() {
        return this.delegate.getId();
    }

    @Override
    public void process(Message message) {
        long start = System.nanoTime();

        boolean success = true;

        try {
            this.delegate.process(message);
        } catch (Exception e) {
            success = false;
            throw e;
        } finally {
            this.collector.recordProcessing(
                    this.delegate.getId(),
                    System.nanoTime() - start,
                    success
            );
        }
    }

    @Override
    public void processWithException(Message message) throws Exception {
        this.delegate.processWithException(message);
    }

    @Override
    public void initialize() {
        this.delegate.initialize();
    }

    @Override
    public void shutdown() {
        this.delegate.shutdown();
    }
}