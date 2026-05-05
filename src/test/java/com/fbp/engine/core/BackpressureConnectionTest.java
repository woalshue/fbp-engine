package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class BackpressureConnectionTest {

    private Message createMessage(int value) {
        return new Message(new HashMap<>(Map.of("value", value)));

    }

    @Test
    @DisplayName("Block 전략 - 큐 가득 참 -> send()가 블로킹됨 (타임아웃으로 확인)")
    void blockStrategyTest() throws Exception {

        BackpressureConnection conn = new BackpressureConnection("conn", 2); // 용량 2

        // 큐 가득 채우기
        conn.deliver(this.createMessage(1));
        conn.deliver(this.createMessage(2));

        AtomicBoolean blocked = new AtomicBoolean(false);

        Thread producer = new Thread(() -> {
            blocked.set(true);
            conn.deliver(this.createMessage(3)); // 블로킹됨
            blocked.set(false);
        });

        producer.setDaemon(true);
        producer.start();
        Thread.sleep(200);

        // 200ms 후에도 블로킹 중이어야 함
        assertTrue(blocked.get()); // 큐가 가득 차면 블로킹되어야 함

        producer.interrupt();
    }

    @Test
    @DisplayName("DropOldest 전략 - 큐 가득 참 + 새 메시지 -> 가장 오래된 메시지 제거 확인")
    void dropOldestStrategyTest() {

        DropOldestStrategy strategy = new DropOldestStrategy();
        BackpressureConnection conn = new BackpressureConnection("conn", 2, strategy);

        // 용량은 2
        conn.deliver(this.createMessage(1)); // 가장 오래된
        conn.deliver(this.createMessage(2));
        conn.deliver(this.createMessage(3)); // 세 메시지 (1번 드랍)

        // 큐에는 2, 3만 있어야 함
        // 내부적으로 BlockingQueue인데, poll 하면 FIFO로 꺼내지므로 2부터 나옴
        Message first = conn.poll(); // 2
        Message second = conn.poll(); // 3

        assertEquals(2, (Integer) first.get("value"));
        assertEquals(3, (Integer) second.get("value"));
    }

    @Test
    @DisplayName("DropNewest 전략 - 큐 가득 참 + 새 메시지 -> 새 메시지가 버려짐")
    void dropNewestStrategyTest() {

        DropNewestStrategy strategy = new DropNewestStrategy();
        BackpressureConnection conn = new BackpressureConnection("conn", 2, strategy);

        conn.deliver(this.createMessage(1));
        conn.deliver(this.createMessage(2));
        conn.deliver(this.createMessage(3)); // 버려짐

        Message first = conn.poll(); // 1
        Message second = conn.poll(); // 2

        assertEquals(1, (Integer) first.get("value"));
        assertEquals(2, (Integer) second.get("value"));
        assertEquals(2, conn.getBufferSize() + 2); // 0 + 2 = 2 (총 2개만 처리됨)
    }

    @Test
    @DisplayName("전략 변경 - 런타임에 전략 변경 후 새 전략이 적용됨")
    void strategyChangeTest() {

        DropOldestStrategy dropOldest = new DropOldestStrategy();
        DropNewestStrategy dropNewest = new DropNewestStrategy();

        BackpressureConnection conn = new BackpressureConnection("conn", 2, dropOldest);

        conn.deliver(this.createMessage(1)); // 드랍
        conn.deliver(this.createMessage(2));
        conn.deliver(this.createMessage(3));

        assertEquals(1, dropOldest.getDropCount());

        // 일단 큐 비우기
        conn.poll();
        conn.poll();

        // 런타임에 전략 변경
        conn.setStrategy(dropNewest);

        conn.deliver(createMessage(4));
        conn.deliver(createMessage(5));
        conn.deliver(createMessage(6)); // 드랍

        assertEquals(1, dropNewest.getDropCount());
    }

    @Test
    @DisplayName("큐 크기 설정 - 생성 시 지정한 큐 용량이 적용됨")
    void queueSizeTest() {
        BackpressureConnection conn = new BackpressureConnection("conn", 5);

        // 5개까지는 블로킹 없이 들어가야 함
        for (int i = 0; i < 5; i++) {
            final int val = i;
            assertDoesNotThrow(() -> {
                // offer로 테스트 (블로킹 없이)
                boolean result = conn.getBuffer().offer(this.createMessage(val));
                assertTrue(result);
            });
        }

        // 6번째는 들어가지 않아야 함
        assertFalse(conn.getBuffer().offer(this.createMessage(6)));
    }

    @Test
    @DisplayName("드랍 카운트 - DropOldest/DropNewest 전략에서 드랍된 메시지 수 메트릭")
    void dropCountTest() {

        DropOldestStrategy dropOldest = new DropOldestStrategy();
        BackpressureConnection conn1 = new BackpressureConnection("conn1", 2, dropOldest);

        conn1.deliver(createMessage(1)); // 제일 먼저 드랍
        conn1.deliver(createMessage(2)); // 그 다음 드랍
        conn1.deliver(createMessage(3));
        conn1.deliver(createMessage(4));

        assertEquals(2, dropOldest.getDropCount());

        DropNewestStrategy dropNewest = new DropNewestStrategy();
        BackpressureConnection conn2 = new BackpressureConnection("conn2", 2, dropNewest);

        conn2.deliver(createMessage(1));
        conn2.deliver(createMessage(2)); // 제일 먼저 드랍
        conn2.deliver(createMessage(3)); // 그 다음 드랍
        conn2.deliver(createMessage(4));

        assertEquals(2, dropNewest.getDropCount());
    }

    @Test
    @DisplayName("멀티스레드 - 여러 생산자 스레드에서 동시 전송 시 데이터 손실 없음")
    void multiThreadTest() throws InterruptedException {

        DropOldestStrategy strategy = new DropOldestStrategy();
        BackpressureConnection conn = new BackpressureConnection("conn", 100, strategy);

        // 10개 스레드가 각각 10개씩 총 100개 메시지 전송함
        int threadCount = 10;
        int messagePerThread = 10;

        // 모든 스레드가 완료될 때까지 기다리는 도구
        // 10으로 초기화하면 countDown()이 10번 호출될 때까지 await()가 블로킹됨
        CountDownLatch latch = new CountDownLatch(threadCount);

        // 10개 스레드풀 생성
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        // 10개 스레드 각각이 10개 메시지를 전송함
        for (int i = 0; i < threadCount; i++) { // 10개 스레드
            final int threadId = i;

            executor.submit(() -> {
                for (int j = 0; j < messagePerThread; j++) {
                    // threadId * 10 + j로 메시지 값이 겹치지 않게 함
                    conn.deliver(this.createMessage(threadId * 10 + j));
                }

                // 완료 후 호출
                latch.countDown(); // i번째 스레드 완료
            });
        }

        // 모든 스레드가 countDown()을 호출할 때까지(10번) 대기
        latch.await();
        executor.shutdown();

        // 총 100개 전송
        // 큐 용량 100이고 메시지도 100개라 드랍 없이 전부 들어가야 함
        assertEquals(0, strategy.getDropCount());
        assertEquals(100, conn.getBufferSize());
    }
}