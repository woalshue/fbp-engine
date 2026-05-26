package com.fbp.engine.metrics.collector;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

// 텀블링 윈도우 기반 시간별 집계 - 1m/1h/1d
@Slf4j
public class TimeWindowBucketer {

    @RequiredArgsConstructor
    public enum WindowSize {
        ONE_MINUTE(60_000L),
        ONE_HOUR(3_600_000L),
        ONE_DAY(86_400_000L);

        final long millis;
    }

    // sensorName:location -> Bucket
    private final ConcurrentHashMap<String, Bucket> buckets1m = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bucket> buckets1h = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Bucket> buckets1d = new ConcurrentHashMap<>();

    // 완료된 윈도우 결과
    private final List<WindowSnapshot> completedSnapshots = new ArrayList<>();

    public void record(String key, double value, long timestamp) {
        this.recordToBucket(this.buckets1m, key, value, timestamp, WindowSize.ONE_MINUTE);
        this.recordToBucket(this.buckets1h, key, value, timestamp, WindowSize.ONE_HOUR);
        this.recordToBucket(this.buckets1d, key, value, timestamp, WindowSize.ONE_DAY);
    }

    private void recordToBucket(ConcurrentHashMap<String, Bucket> bucketMap,
                                String key, double value, long timestamp, WindowSize windowSize) {

        long windowStart = (timestamp / windowSize.millis) * windowSize.millis;

        Bucket bucket = bucketMap.computeIfAbsent(key, k -> new Bucket(windowStart));

        // 윈도우가 바뀌면 flush
        if (bucket.getWindowStart() != windowStart) {
            WindowSnapshot snapshot = bucket.toSnapshot(key, windowSize);

            synchronized (this.completedSnapshots) {
                this.completedSnapshots.add(snapshot);
            }

            bucketMap.put(key, new Bucket(windowStart));
            bucket = bucketMap.get(key);
        }

        bucket.record(value);
    }

    // 완료된 윈도우 스냅샷 drain
    public List<WindowSnapshot> drainCompleted() {
        synchronized (this.completedSnapshots) {
            List<WindowSnapshot> result = new ArrayList<>(this.completedSnapshots);
            this.completedSnapshots.clear();

            return result;
        }
    }

    // 버킷 (윈도우 내 집계)
    @RequiredArgsConstructor
    private static class Bucket {

        @Getter
        private final long windowStart;
        private double sum = 0;
        private double min = Double.MAX_VALUE;
        private double max = Double.MIN_VALUE;
        private long count = 0;

        synchronized void record(double value) {
            this.sum += value;
            this.min = Math.min(this.min, value);
            this.max = Math.max(this.max, value);
            this.count++;
        }

        synchronized WindowSnapshot toSnapshot(String key, WindowSize windowSize) {
            double avg = this.count > 0
                    ? this.sum / this.count
                    : 0;

            return new WindowSnapshot(key, windowSize, this.windowStart, avg, this.min, this.max, this.count);
        }
    }

    public record WindowSnapshot(
            String key,
            WindowSize windowSize,
            long windowStart,
            double avg,
            double min,
            double max,
            long count
    ) {}
}