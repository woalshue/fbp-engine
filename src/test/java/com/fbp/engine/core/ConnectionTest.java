package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ConnectionTest {

    private Connection connection;
//    private List<Message> receiveMessages;
//    private InputPort mockInputPort;

    @BeforeEach
    void setUp() {
        this.connection = new Connection("test-conn", 100); // 버퍼 100
//        this.receiveMessages = new ArrayList<>();
//
//        // 테스트용 익명 InputPort (수신된 메시지 리스트에 저장)
//        this.mockInputPort = new InputPort() {
//            @Override
//            public String getName() {
//                return "mock-in";
//            }
//
//            @Override
//            public void receive(Message message) {
//                receiveMessages.add(message);
//            }
//        };
    }

    // BlockingQueue 이전 테스트코드
//    @Test
//    @DisplayName("deliver 후 target 수신")
//    void receiveTargetAfterDeliverTest() {
//
//        // deliver()한 메시지가 target InputPort의 receive()를 통해 노드에 전달됨
//        this.connection.setTarget(this.mockInputPort);
//
//        Map<String, Object> payload = new HashMap<>();
//        payload.put("temperature", 25.5);
//        Message message = new Message(payload);
//
//        this.connection.deliver(message);
//
//        assertEquals(1, this.receiveMessages.size()); // 메시지 1개 수신되어야 함
//        assertEquals(message.getId(), this.receiveMessages.getFirst().getId()); // 보낸 메시지와 받은 메시지의 ID가 일치해야함
//        assertTrue(this.receiveMessages.contains(message)); // 리스트에 보낸 메시지가 들어가야 함
//    }

    @Test
    @DisplayName("target 미설정 시 동작")
    void doNotSetTargetTest() {

        // target이 null인 상태에서 deliver()해도 예외가 발생하지 않음
        Map<String, Object> payload = new HashMap<>();
        payload.put("temperature", 25.5);
        Message message = new Message(payload);

        assertDoesNotThrow(() -> this.connection.deliver(message));
        assertEquals(1, this.connection.getBufferSize()); // 전달되지 못한 메시지는 버퍼에 남아있어야 함
    }

    @Test
    @DisplayName("버퍼 크기 확인")
    void getBufferSizeTest() {

        Message message1 = new Message(new HashMap<>());
        Message message2 = new Message(new HashMap<>());

        this.connection.deliver(message1);
        this.connection.deliver(message2);

        // target(InputPort) 이 널인 상태이므로(설정 안 함) 전달되지 못한 메시지 두 개 버퍼에 남아있어야 함
        assertEquals(2, this.connection.getBufferSize());
    }

    // BlockingQueue 이전 테스트코드
//    @Test
//    @DisplayName("다수 메시지 순서 보장")
//    void sequenceWhenDeliverTest() {
//
//        // 여러 메시지를 deliver()하면 전달 순서가 보장됨
//        this.connection.setTarget(this.mockInputPort);
//
//        Message message1 = new Message(new HashMap<>(Map.of("seq", 1)));
//        Message message2 = new Message(new HashMap<>(Map.of("seq", 2)));
//        Message message3 = new Message(new HashMap<>(Map.of("seq", 3)));
//
//        this.connection.deliver(message1);
//        this.connection.deliver(message2);
//        this.connection.deliver(message3);
//
//        assertEquals(3, this.receiveMessages.size());
//        assertEquals(1, (Integer) this.receiveMessages.get(0).get("seq"));
//        assertEquals(2, (Integer) this.receiveMessages.get(1).get("seq"));
//        assertEquals(3, (Integer) this.receiveMessages.get(2).get("seq"));
//    }

    @Test
    @DisplayName("deliver-poll 기본 동작")
    void deliverPollTest() {

        // deliver() 해서 넣은 메시지를 poll()로 꺼낼 수 있는지
        Message message = new Message(new HashMap<>(Map.of("data", "hello")));

        this.connection.deliver(message); // 버퍼에 넣음
        Message receiveMessage = this.connection.poll(); // 버퍼에서 꺼냄

        assertNotNull(receiveMessage);
        assertEquals(message.getId(), receiveMessage.getId());
    }

    @Test
    @DisplayName("메시지 순서 보장")
    void messageSequenceTest() {

        // 3개 메시지 deliver() 하면 poll() 순서가 FIFO
        Message m1 = new Message(new HashMap<>(Map.of("seq", 1)));
        Message m2 = new Message(new HashMap<>(Map.of("seq", 2)));
        Message m3 = new Message(new HashMap<>(Map.of("seq", 3)));

        this.connection.deliver(m1);
        this.connection.deliver(m2);
        this.connection.deliver(m3);

        assertEquals(1, (Integer) this.connection.poll().get("seq"));
        assertEquals(2, (Integer) this.connection.poll().get("seq"));
        assertEquals(3, (Integer) this.connection.poll().get("seq"));
    }

    @Test
    @DisplayName("멀티스레드 deliver - poll")
    void multiThreadDeliverPollTest() throws InterruptedException {

        // 별도 스레드에서 deliver하고, 다른 스레드에서 poll하여 수신 성공 (CountDownLatch 활용)
        Message message = new Message(new HashMap<>(Map.of("type", "async")));

        // 숫자를 정해놓고 그 숫자가 0이 될 때까지 기다리게 만드는 것
        // await() : 숫자가 0이 될 떄까지 여기서 대기
        // countDown() : 숫자를 1 줄여라
        CountDownLatch countDownLatch = new CountDownLatch(1);

        // 여러 스레드가 동시에 접근해도 안전하게 객체 담을 수 있음
        // 스레드에게 여기에 담아오라는 것임
        AtomicReference<Message> result = new AtomicReference<>();

        // 소비자 스레드 -> poll 대기
        new Thread(() -> {
            result.set(this.connection.poll()); // 실행하자마자 데이터 없으니 여기서 대기
            countDownLatch.countDown(); // 데이터 들어오면 깨어나서 result에 담고 숫자 1 줄임
        }).start();

        // 생산자 -> 0.5초 뒤 deliver
        Thread.sleep(500); // 메인스레드가 일부러 0.5초 동안 잠
        this.connection.deliver(message); // 메시지를 버퍼로 넣음 -> 소비자 스레드 poll에서 깨어남

        // 메인스레드는 여기서 최대 2초간 기다림 (countDownLatch가 0이 될 때까지)
        // 만약 2초가 지나도 0이 안 되면 실패 리턴 (false)
        assertTrue(countDownLatch.await(2, TimeUnit.SECONDS));

        // 0이 되어 꺠어났다면, result를 까봐서 message와 아이디 일치하는지 검증
        assertEquals(message.getId(), result.get().getId());
    }

    @Test
    @DisplayName("poll 대기 동작")
    void pollWaitActionTest() throws InterruptedException {

        // deliver 전에 poll()을 호출한 스레드가 메시지 도착까지 블로킹됨 (타임아웃 내 수신 확인)
        CountDownLatch countDownLatch = new CountDownLatch(1);

        long startTime = System.currentTimeMillis();

        new Thread(() -> {
            this.connection.poll(); // 데이터 없으므로 여기서 대기
            countDownLatch.countDown(); // 데이터 들어오면 깨어나서 숫자 1 줄임
        }).start();

        // 1초 뒤에 데이터 넣어줌
        Thread.sleep(1000);
        this.connection.deliver(new Message(new HashMap<>(Map.of("key", "value"))));

        // 메인스레드 여기서 최대 2초간 기다림 (countDownLatch가 0 될 떄까지)
        countDownLatch.await(2, TimeUnit.SECONDS);

        long duration = System.currentTimeMillis() - startTime;

        // 최소 1초 이상 걸렸어야 함 (블로킹 되었다는 증거)
        assertTrue(duration >= 1000);
    }

    // 여기서부터 공부
    @Test
    @DisplayName("버퍼 크기 제한")
    void bufferSizeLimitTest() throws InterruptedException {

        // 버퍼 크기 2로 생성한 Connection에 3개 deliver 시도 → 3번째가 블로킹됨 (별도 스레드에서 확인)

        // 2개의 메시지만 담을 수 있는 작은 버퍼 가진 커넥션 생성
        Connection smallConn = new Connection("small", 2);

        CountDownLatch latch = new CountDownLatch(1);

        smallConn.deliver(new Message(new HashMap<>(Map.of("data", "hello1")))); // 1개
        smallConn.deliver(new Message(new HashMap<>(Map.of("data", "hello2")))); // 2개 (꽉 참)

        // 3번째 (멀티스레드)
        Thread producer = new Thread(() -> {
            smallConn.deliver(new Message(new HashMap<>(Map.of("data", "hello3")))); // 3개째 시도 -> 여기서 대기
            latch.countDown(); // 깨어나서 여기로 오면 1 줄임
        });

        producer.start();

        // 1초 동안은 latch가 줄어들지 않아야 함 (블로킹 상태니까)
        assertFalse(latch.await(1, TimeUnit.SECONDS));

        smallConn.poll(); // 하나 꺼내주기
        assertTrue(latch.await(1, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("버퍼 크기 조회")
    void bufferSizeViewTest() {

        // deliver() 후 getBufferSize()가 예상 값과 일치
        assertEquals(0, this.connection.getBufferSize());

        this.connection.deliver(new Message(new HashMap<>(Map.of("data", "hello1"))));
        this.connection.deliver(new Message(new HashMap<>(Map.of("data", "hello2"))));

        assertEquals(2, this.connection.getBufferSize());

        this.connection.poll();
        assertEquals(1, this.connection.getBufferSize());
    }
}