package com.fbp.engine.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ProtocolNodeTest {

    private Map<String, Object> config;
    private TestProtocolNode protocolNode;

    // 테스트를 위해서 하위 클래스 하나 간단하게 만들기
    static class TestProtocolNode extends ProtocolNode {

        public boolean shouldFail = false;
        public AtomicInteger connectCount = new AtomicInteger(0);
        public boolean disconnectedCalled = false;

        public TestProtocolNode(String id, Map<String, Object> config) {
            super(id, config);
        }

        @Override
        public void connect() throws Exception {
            if(shouldFail) {
                throw new Exception("Connect Failed");
            }
        }

        @Override
        public void disconnect() throws Exception {
            disconnectedCalled = true;
        }
    }

    @BeforeEach
    void setUp() {
        this.config = new HashMap<>();
        this.config.put("reconnectIntervalMs", 100L);
        this.config.put("maxRetires", 3);

        this.protocolNode = new TestProtocolNode("testNode", config);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (Objects.nonNull(this.protocolNode)) {
            this.protocolNode.disconnect();
            this.protocolNode.shutdown();
        }

        Thread.sleep(100);
    }

    @Test
    @DisplayName("초기 상태")
    void initStateTest() {
        assertEquals(ProtocolNode.ConnectionState.DISCONNECTED, this.protocolNode.getConnectionState());
    }

    @Test
    @DisplayName("config 조회")
    void getConfigTest() {
        assertEquals(100L, this.protocolNode.getConfig("reconnectIntervalMs"));
        assertEquals(3, this.protocolNode.getConfig("maxRetires"));
    }

    @Test
    @DisplayName("initialize -> CONNECTED")
    void initConnectSuccessTest() {

        this.protocolNode.initialize();

        assertTrue(this.protocolNode.isConnected());
        assertEquals(ProtocolNode.ConnectionState.CONNECTED, this.protocolNode.getConnectionState());
    }

    @Test
    @DisplayName("initialize -> 연결 실패 시 상태")
    void initConnectFailTest() throws InterruptedException {
        this.protocolNode.shouldFail = true;

        this.protocolNode.initialize();

        assertNotEquals(ProtocolNode.ConnectionState.CONNECTED, this.protocolNode.getConnectionState());
    }

    @Test
    @DisplayName("shutdown -> DISCONNECTED")
    void shutdownTest() {
        this.protocolNode.initialize();
        this.protocolNode.shutdown();

        assertEquals(ProtocolNode.ConnectionState.DISCONNECTED, this.protocolNode.getConnectionState());
        assertTrue(this.protocolNode.disconnectedCalled);
    }

    @Test
    @DisplayName("isConnected 반환값")
    void isConnectedTest() {
        assertFalse(this.protocolNode.isConnected());

        this.protocolNode.initialize();

        assertTrue(this.protocolNode.isConnected());
    }

    @Test
    @DisplayName("재연결 시도")
    void reconnectTest() throws InterruptedException {
        // connect() 실패 후 재연결 스케줄러가 지정 간격으로 재시도함 (간접 확인)

        // 총 4번의 시도 (최초 1 + 재시도 3) 를 기다릴 래치
        int maxRetires = (int) this.config.get("maxRetires");
        CountDownLatch latch = new CountDownLatch(maxRetires + 1);

        // 익명클래스로 호출될때마다 카운트다운하는 행동 정의
        TestProtocolNode reconnectNode = new TestProtocolNode("reconnectNode", this.config) {
            @Override
            public void connect() throws Exception {
                this.connectCount.incrementAndGet();
                latch.countDown(); // 시도할때마다 래치 감소
                throw new Exception("reconnect 테스트 실패");
            }
        };

        long startTime = System.currentTimeMillis();
        reconnectNode.initialize();

        // 모든 재시도가 끝날때까지 최대 1초 대기 (100Ms * 3번 = 약 300ms)
        boolean allCallsCompleted = latch.await(1000, TimeUnit.MILLISECONDS);
        long duration = System.currentTimeMillis() - startTime;

        // 강제 연결 해제 시나리오 실행
        // 상태가 ERROR가 될 때까지 잠시 대기
        for(int i=0; i<10; i++) {
            if(reconnectNode.getConnectionState() == ProtocolNode.ConnectionState.ERROR) break;
            Thread.sleep(100);
        }

        // 시간 간격 -> 100ms씩 최소 3번 쉬었으니까 300ms보단 더 걸려야 함
        assertTrue(duration >= 300);

        // 호출 횟수 -> 최초 1 + 재시도 3 = 4
        assertEquals(4, reconnectNode.connectCount.get());

        // 상태 -> 실패했으니까 ERROR
        assertEquals(ProtocolNode.ConnectionState.ERROR, reconnectNode.getConnectionState());

        reconnectNode.shutdown(); // 정리
    }
}