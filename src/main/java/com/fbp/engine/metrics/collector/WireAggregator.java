package com.fbp.engine.metrics.collector;


import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

// 연결(Wire)별 메트릭 집계
public class WireAggregator {

    private final String wireId;
    private final String transport; // "local" 혹은 "mqtt"

    // 카운터
    private final LongAdder delivered = new LongAdder();
    private final LongAdder dropped = new LongAdder();

    // 게이지 (AtomicLong)
    private final AtomicLong queueSize = new AtomicLong(0);
    private final AtomicLong mqttRttMs = new AtomicLong(0); // MQTT 왕복 지연

    private final String topic;

    public WireAggregator(String wireId, String transport, String topic) {
        this.wireId = wireId;
        this.transport = transport;
        this.topic = Objects.nonNull(topic) ? topic : "";
    }

    public void recordDeliver() {
        this.delivered.increment();
    }

    public void recordDrop() {
        this.dropped.increment();
    }

    public void updateQueueSize(long size) {
        this.queueSize.set(size);
    }

    public void updateMqttRtt(long rttMs) {
        this.mqttRttMs.set(rttMs);
    }

    public Snapshot snapshot() {
        return new Snapshot(
                this.wireId,
                this.transport,
                this.topic,
                this.delivered.sum(),
                this.queueSize.get(),
                this.dropped.sum(),
                this.mqttRttMs.get()
        );
    }


    public record Snapshot(
            String wireId,
            String transport,
            String topic,
            long delivered,
            long queueSize,
            long dropped,
            long mqttRttMs
    ) {
    }
}