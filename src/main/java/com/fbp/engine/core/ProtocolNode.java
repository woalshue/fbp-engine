package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// 추상클래스 -> 직접 인스턴스화 불가
@Slf4j
public abstract class ProtocolNode extends AbstractNode {

    public enum ConnectionState {
        DISCONNECTED, CONNECTING, CONNECTED, ERROR
    }

    protected final Map<String, Object> config;

    @Getter
    private ConnectionState connectionState = ConnectionState.DISCONNECTED;

    private final long reconnectIntervalMs;

    // 최대 재시도 횟수
    private final int maxRetires;

    // 비동기 재연결 위한 스케줄러, 재시도 카운터
    private ScheduledExecutorService scheduler;
    private final AtomicInteger retryCount = new AtomicInteger(0);

    public ProtocolNode(String id, Map<String, Object> config) {
        super(id);
        this.config = config;

        this.reconnectIntervalMs = config.containsKey("reconnectIntervalMs")
                ? Long.parseLong(String.valueOf(config.get("reconnectIntervalMs")))
                : 5000L; // 기본값

        this.maxRetires = config.containsKey("maxRetires")
                ? Integer.parseInt(String.valueOf(config.get("maxRetires")))
                : 10; // 기본값
    }

    @Override
    public void initialize() {
        super.initialize();

        // 단일 스레드 스케줄러 생성
        this.scheduler = Executors.newSingleThreadScheduledExecutor();

        this.attemptConnection();
    }

    // 연결 시도 로직 (예외 잡아서 재연결로 넘김)
    private void attemptConnection() {

        this.connectionState = ConnectionState.CONNECTING; // connectionState를 CONNECTING으로 변경
        log.info("[{}] 연결 시도 중...", getId());

        try {
            this.connect(); // 하위 클래스의 실제 연결 로직 호출

            this.connectionState = ConnectionState.CONNECTED; // 연결 성공 시

            this.retryCount.set(0); // 연결 성공 시 카운트 초기화

            log.info("[{}] 연결 성공", getId());

        } catch (Exception e) {
            log.error("[{}] 연결 실패", getId());

            this.connectionState = ConnectionState.ERROR;

            this.reconnect(); // 실패 시 재연결 스케줄러 시작
        }
    }

    @Override
    public void shutdown() {
        super.shutdown();

        // 재연결 스케줄러 중지
        if(Objects.nonNull(this.scheduler) && !this.scheduler.isShutdown()) {
            this.scheduler.shutdownNow();
        }

        try {
            disconnect(); // 하위 클래스의 연결 해제 호출
        } catch (Exception e) {
            log.error("[{}] 연결 해제 중 오류 발생: {}", getId(), e.getMessage());
        } finally {
            this.connectionState = ConnectionState.DISCONNECTED;
            log.info("[{}] 연결이 해제되었습니다.", getId());
        }
    }

    // 하위 클래스가 구현해야 할 추상 메서드 (연결, 해제) (예외 발생 가능)
    // 네트웍 IO 예외 던질 수 있도록 throws Exception
    public abstract void connect() throws Exception;
    public abstract void disconnect() throws Exception;

    // 연결 끊김 시 호출. reconnectIntervalMs 간격으로 connect() 재시도. 최대 재시도 횟수를 config에서 읽음 (기본 10회)
    public void reconnect() {

        if(this.retryCount.incrementAndGet() > this.maxRetires) {
            log.warn("[{}] 최대 재시도 횟수({}) 초과 -> 재연결을 포기합니다", getId(), this.maxRetires);
            this.connectionState = ConnectionState.ERROR;
            return;
        }

        log.info("[{}] {}ms 후 재연결 시도... ({}/{})", getId(), this.reconnectIntervalMs, this.retryCount.get(), this.maxRetires);

        this.connectionState = ConnectionState.CONNECTING;

        // 스레드를 멈추지 않고 지정된 시간 뒤에 attemptConnection 메서드 예약 실행
        this.scheduler.schedule(this::attemptConnection, this.reconnectIntervalMs, TimeUnit.MILLISECONDS);
    }

    // config에서 값 조회
    public Object getConfig(String key) {

        if(Objects.isNull(key) || key.isBlank()) {
            throw new IllegalArgumentException("key가 널이거나 비어있을 수 없습니다");
        }

        return this.config.get(key);
    }

    public boolean isConnected() {

        return this.connectionState == ConnectionState.CONNECTED;
    }

    @Override
    protected void onProcess(Message message) {

    }
}