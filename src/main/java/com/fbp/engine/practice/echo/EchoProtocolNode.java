package com.fbp.engine.practice.echo;

import com.fbp.engine.core.ProtocolNode;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class EchoProtocolNode extends ProtocolNode {

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private Thread receiverThread;

    public EchoProtocolNode(String id, Map<String, Object> config) {
        super(id, config);
    }

    @Override
    public void connect() throws Exception {

        // config에서 host, port 읽고 없으면 기본값으로
        String host = (String) config.getOrDefault("host", "localhost");
        int port = (int) config.getOrDefault("port", 8888);

        // 소켓 연결, 스트림 초기화
        this.socket = new Socket(host, port);
        this.out = new PrintWriter(socket.getOutputStream(), true);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

        // 서버 응답 비동기로 읽기 위한 수신 전용 스레드 시작
        this.receiverThread = new Thread(() -> {

            try {
                String line;

                // in.readLine() 은 데이터 올 때까지 스레드를 블로킹시킴
                while(!Thread.currentThread().isInterrupted() && Objects.nonNull(line = in.readLine())) {
                    log.info("[{}] 에코 서버 응답 수신: {}", getId(), line);
                }
            } catch (Exception e) {

                // 정상 종료(disconnect) 시 소켓이 닫히면서 발생하는 예외는 무시
                if(Objects.nonNull(this.socket) && !this.socket.isClosed()) {
                    log.error("[{}] 데이터 수신 중 오류: {}", getId(), e.getMessage());
                }
            }
        }, "EchoReceiver-" + getId());

        this.receiverThread.start();
    }

    @Override
    public void disconnect() throws Exception {

        // 수신 스레드 정지
        if(Objects.nonNull(this.receiverThread)) {
            this.receiverThread.interrupt();
        }

        // 스트림, 소켓 닫기
        if(Objects.nonNull(this.socket) && !this.socket.isClosed()) {
            this.socket.close(); // 스트림보다 소켓을 먼저 닫으면, 여기서 readLine()의 대기가 풀림 -> 스레드 종료됨
        }
        if(Objects.nonNull(this.in)) {
            this.in.close();
        }
        if(Objects.nonNull(this.out)) {
            this.out.close();
        }
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        // 엔진으로부터 메시지 들어오면 소켓 통해 서버로 전송
        if(isConnected() && Objects.nonNull(this.out)) {

            Object payload = message.get("payload");

            if(Objects.nonNull(payload)) {
                log.info("[{}] 서버로 메시지 전송: {}", getId(), payload);
                out.println(payload.toString());
            }
        } else {
            log.error("[{}] 현재 연결되지 않은 상태입니다.", getId());
        }
    }
}