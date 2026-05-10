package com.fbp.engine.node;

import com.fbp.engine.core.LocalConnection;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimerNodeTest {

    private TimerNode timerNode;
    private LocalConnection connection;
    private final long INTERVAL = 500L;

    @BeforeEach
    void setUp() {
        this.timerNode = new TimerNode("timer", INTERVAL); // 500ms 주기의 타이머 노드 생성
        this.connection = new LocalConnection("testConnection", 10);

        // 타이머의 out 포트를 커넥션에 연결
        this.timerNode.getOutputPort("out").connect(connection);
    }

    @AfterEach
    void tearDown() {
        this.timerNode.shutdown(); // 테스트 끝나면 셧다운해서 스케줄러 스레드 종료
    }

    @Test
    @DisplayName("initialize 후 메시지 생성")
    void messageCreationAfterInitializeTest() throws InterruptedException {
        // initialize() 호출 후 일정 시간 대기하면 OutputPort로 메시지가 전송됨 (CollectorNode 또는 Connection의 poll로 확인)
        this.timerNode.initialize();

        Thread.sleep(100); // 첫 번째 메시지 즉시 생성되므로 짧게 대기

        Message message = this.connection.poll();

        assertNotNull(message);
        assertNotNull(message.get("timestamp")); // 메시지에 timestamp가 포함되어야 함
    }

    @Test
    @DisplayName("tick 증가")
    void tickIncrementTest() throws InterruptedException {
//        수신한 메시지들의 tick 값이 0, 1, 2, ... 순서로 증가
        this.timerNode.initialize();

        // 3개의 메시지 쌓일떄까지 대기 (0ms, 500ms, 1000ms)
        Thread.sleep(1200); // 첫 번째 메시지 즉시 생성되므로 짧게 대기

        assertEquals(0, (Integer) this.connection.poll().get("tick"));
        assertEquals(1, (Integer) this.connection.poll().get("tick"));
        assertEquals(2, (Integer) this.connection.poll().get("tick"));
    }

    @Test
    @DisplayName("shutdown 후 정지")
    void stopAfterShutdownTest() throws InterruptedException {
        // shutdown() 호출 후에는 더 이상 메시지 생성되지 않음
        this.timerNode.initialize();

        Thread.sleep(200); // 첫 메시지 생성 확인 위해서

        assertNotNull(connection.poll());

        this.timerNode.shutdown();

        // 버퍼 비우기
        while (this.connection.getBufferSize() > 0) {
            this.connection.poll();
        }

        Thread.sleep(1000); // 1초 더 기다려도 메시지 안 생겨야 함

        assertEquals(0, this.connection.getBufferSize());
    }

    @Test
    @DisplayName("주기 확인")
    void intervalTest() throws InterruptedException {
        // 500ms 주기로 설정 시 2초간 대략 4개 메시지가 생성됨 (오차 허용)
        assertEquals(0, this.connection.getBufferSize());

        this.timerNode.initialize();

        Thread.sleep(2000); // 5개 생성될듯

        assertTrue(this.connection.getBufferSize() >= 4);
    }
}