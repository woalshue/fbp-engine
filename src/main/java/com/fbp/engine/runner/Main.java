package com.fbp.engine.runner;

import com.fbp.engine.core.*;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.*;
//import com.fbp.engine.node.GeneratorNode;
import com.fbp.engine.protocol.ModbusException;
import com.fbp.engine.protocol.ModbusTcpClient;
import com.fbp.engine.protocol.ModbusTcpSimulator;
import lombok.extern.java.Log;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.mqttv5.client.MqttClient;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttMessage;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// main 메서드에서 Message를 생성하고, PrintNode로 처리하는 코드를 작성하여 동작을 확인
@Slf4j
public class Main {

    // 모든 스레드가 공유하는 종료 플래그 (4-5에서 사용)
    private static volatile boolean running = true;

    // 8-5에서 사용 - CLI에서 특정 플로우를 stop 했을 때, 해당 스레드들을 끄기 위해 추적하는 맵
    private static final Map<String, List<Thread>> flowWorkers = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception, InterruptedException, IOException {

//        System.out.println("=== FBP Engine step 2-5 ===");
//        // 페이로드 생성
//        Map<String, Object> payload = new HashMap<>();
//        payload.put("temperature", 23.5);
//        payload.put("humidity", 60);
//        payload.put("location", "Room 101");
//
//        // Message 객체 생성 (UUID, 타임스탬프 자동으로 찍힘)
//        Message message = new Message(payload);
//
//        // 인터페이스 타입으로 선언 (다형성)
//        Node printerNode = new PrintNode("printer-001");
//
//        // 노드 실행
//        System.out.println("=== TEST ===");
//        printerNode.process(message);
//
//        // 불변성, withEntry 검증
//        Message updateMessage = message.withEntry("status", "NORMAL");
//
//        System.out.println("\n=== Updated Message ===");
//        printerNode.process(updateMessage);
//
//        System.out.println("\n=== Original Message ===");
//        printerNode.process(message);


//        System.out.println("=== FBP Engine Step 3-7 ===");
//
//        // 노드 생성
//        GeneratorNode generator = new GeneratorNode("temp-sensor");
//        PrintNode printer = new PrintNode("terminal-display");
//
//        // Connection 생성 (이 커넥션은 generatorNode와 printNode 사이를 잇는 통로가 됨)
//        Connection connection = new Connection("connection-1");
//
//        // connection의 목적지를 printNode의 입력 포트로 설정
//        connection.setTarget(printer.getInputPort());
//
//        // generatorNode의 출력 포트에 이 connection을 연결
//        generator.getOutputPort().connect(connection);
//
//        // 데이터 발생 / 흐름 확인
//        System.out.println("메시지 전송 시작...");
//
//        // generatorNode가 데이터를 만들어서 쏘면
//        // Generator -> OutputPort -> Connection -> InputPort -> PrintNode.process()
//        generator.generate("temperature", 25.5);
//        generator.generate("humidity", 60.5);
//
//        System.out.println("메시지 전송 완료.");


//        System.out.println("=== FBP Engine Step 3-8 ===\n");
//
//        // 노드 생성 (1개의 생성자, 2개의 출력기)
//        GeneratorNode generator = new GeneratorNode("sensor-01");
//        PrintNode printerA = new PrintNode("display-A");
//        PrintNode printerB = new PrintNode("display-B");
//
//        // Connection 2개 생성
//        Connection connectionA = new Connection("link-A");
//        Connection connectionB = new Connection("link-B");
//
//        // 첫 번째 경로 연결 (Generator -> PrinterA)
//        connectionA.setTarget(printerA.getInputPort());
//        generator.getOutputPort().connect(connectionA);
//
//        // 두 번째 경로 연결 (Generator -> PrinterB)
//        connectionB.setTarget(printerB.getInputPort());
//        generator.getOutputPort().connect(connectionB);
//
//        // 데이터 발생
//        System.out.println("데이터 한 번 전송으로 두 노드에 전달되는지 확인...");
//        generator.generate("alert", "Critical Temperature!");


//        System.out.println("=== FBP Engine step 3-10 ===\n");
//
//        // 노드 생성 (임계값 30.0 설정)
//        GeneratorNode generator = new GeneratorNode("temp-sensor");
//        FilterNode filter = new FilterNode("high-temp-filter", "temp", 30.0);
//        PrintNode printer = new PrintNode("alarm-display");
//
//        // Connection 생성 (연결선 2개 필요)
//        Connection conn1 = new Connection("link-1"); // generator -> filter
//        Connection conn2 = new Connection("link-2"); // filter -> printer
//
//        // generator -> out -> conn1 -> in -> filter
//        conn1.setTarget(filter.getInputPort());
//        generator.getOutputPort().connect(conn1);
//
//        // filter -> out -> conn2 -> in -> printer
//        conn2.setTarget(printer.getInputPort());
//        filter.getOutputPort().connect(conn2);
//
//        System.out.println("시나리오1 : 온도 25.0 (실패 예상)");
//        generator.generate("temp", 25.0);
//
//        System.out.println("\n시나리오2 : 온도 35.0 (성공 예상)");
//        generator.generate("temp", 35.0);


//        System.out.println("=== FBP Engine step 4-1 ===");
//
//        // 공유 버퍼 (스레드 세이프티 하지 않은 배열리스트)
//        List<String> buffer = new ArrayList<>();
//
//        // 생산자 스레드
//        Thread producer = new Thread(() -> {
//            for(int i = 0; i < 100; i++) {
//                try {
//                    Thread.sleep(100); // 0.1초 간격
//                    String msg = "메시지-" + i;
//                    buffer.add(msg);
//                    System.out.println("[생산] " + msg);
//                } catch (InterruptedException e) {
//                    Thread.currentThread().interrupt();
//                }
//            }
//            System.out.println("=== 생산 완료 ===");
//        });
//
//        // 소비자 스레드
//        Thread consumer = new Thread(() -> {
//            while(true) {
//                // busy waiting (CPU 계속 쓰면서 체크함)
//                if(!buffer.isEmpty()) {
//                    try {
//                        // 첫 번째 요소 꺼내기
//                        String msg = buffer.remove(0);
//                        System.out.println("[소비] " + msg);
//                    } catch (Exception e) {
//                        System.out.println("[에러 발생] " + e.getClass().getSimpleName() + ": " + e.getMessage());
//                        break; // 에러 발생 시 중단
//                    }
//                }
//
//                // 생산자가 종료되었고 버퍼도 비었다면 종료
//                if(!producer.isAlive() && buffer.isEmpty()) {
//                    break;
//                }
//            }
//            System.out.println("=== 소비 종료 ===");
//        });
//
//        producer.start();
//        consumer.start();


//        System.out.println("=== FBP Engine step 4-2-synchronized ===");
//
//        // 공유 버퍼 (스레드 세이프티 하지 않은 배열리스트)
//        List<String> buffer = new ArrayList<>();
//
//        // 생산자 스레드
//        Thread producer = new Thread(() -> {
//            for (int i = 0; i < 100; i++) {
//                synchronized (buffer) {
//                    buffer.add("메시지-" + i);
//                    System.out.println("[생산] 메시지-" + i);
//                }
//                try {
//                    Thread.sleep(100); // 0.1초 간격
//                } catch (InterruptedException e) {
//                    break;
//                }
//            }
//            synchronized (buffer) {
//                buffer.add("END"); // 종료 신호
//                buffer.notify();
//            }
//        });
//
//        // 소비자 스레드
//        Thread consumer = new Thread(() -> {
//            while (true) {
//                synchronized (buffer) {
//                    // 버퍼가 비어있으면 대기
//                    while (buffer.isEmpty()) {
//                        try {
//                            buffer.wait();
//                        } catch (InterruptedException e) {
//                            break;
//                        }
//                    }
//                }
//
//                String msg = buffer.remove(0);
//
//                // 종료 신호 확인 시 루프 탈출
//                if("END".equals(msg)) {
//                    break;
//                }
//
//                System.out.println("[소비] " + msg);
//            }
//
//            System.out.println("=== 소비 종료 ===");
//        });
//
//        producer.start();
//        consumer.start();


//        System.out.println("=== FBP Engine step 4-2-BlockingQueue ===");
//
//        // 내부적으로 synchronized와 wait, notify 이미 구현돼있음
//        BlockingQueue<String> queue = new LinkedBlockingQueue<>(10); // 크기 제한 10으로 걸음 -> 생산자가 너무 빠를 때 put()에서 자동으로 멈춤
//
//        Thread producer = new Thread(() -> {
//            try {
//                for(int i = 0; i < 100; i++) {
//                    queue.put("메시지-" + i); // 큐가 가득 차면 자동 대기
//                    System.out.println("[생산] 메시지-" + i);
//                    Thread.sleep(10);
//                }
//
//                queue.put("END");
//            } catch (InterruptedException e) {
//                Thread.currentThread().interrupt();
//            }
//        });
//
//        Thread consumer = new Thread(() -> {
//            try {
//                while(true) {
//                    String msg = queue.take(); // 큐가 비어있으면 데이터가 올 때까지 자동 대기
//
//                    if("END".equals(msg)) {
//                        break;
//                    }
//
//                    System.out.println("[소비] " + msg);
//                }
//            } catch (InterruptedException e) {
//                Thread.currentThread().interrupt();
//            }
//
//            System.out.println("=== 소비 종료 ===");
//        });
//
//        producer.start();
//        consumer.start();


//        System.out.println("=== FBP Engine step 4-4 ===");
//
//        // 노드 설정
//        GeneratorNode generator = new GeneratorNode("gen-1");
//        PrintNode printer = new PrintNode("print-1");
//
//        // 커넥션 설정 (버퍼 크기 10 설정)
//        Connection connection = new Connection("conn-1", 10);
//
//        // 출력포트에 커넥션 연결
//        generator.getOutputPort().connect(connection);
//
//        // 생산자 스레드
//        Thread producer = new Thread(() -> {
//            System.out.println("생산자 스레드 시작");
//            for(int i = 1; i <= 5; i++) {
//                try {
//                    Thread.sleep(1000); // 1초 간격
//
//                    // 내부적으로 connection.deliver(message) 호출됨 -> buffer.put(message) 호출됨
//                    generator.generate("count", i);
//                } catch (InterruptedException e) {
//                    Thread.currentThread().interrupt();
//                    break;
//                }
//            }
//
//            System.out.println("생산자 모든 데이터 생성 완료");
//        }, "Producer-Thread");
//
//        Thread consumer = new Thread(() -> {
//            System.out.println("소비자 스레드 시작 (데이터 대기 중...)");
//
//            while(true) {
//                // 내부적으로 buffer.take()에서 데이터 올때까지 대기
//                Message message = connection.poll();
//
//                // 데이터가 오면
//                if(Objects.nonNull(message)) {
//                    printer.process(message);
//                }
//
//                // 인터럽트 발생 시 종료
//                if(Thread.currentThread().isInterrupted()) {
//                    break;
//                }
//            }
//        }, "Consumer-Thread");
//
//        producer.start();
//        consumer.start();


//        System.out.println("=== FBP Engine step 4-5 ===");
//
//        // 노드 초기화
//        GeneratorNode generator = new GeneratorNode("gen");
//        FilterNode filter = new FilterNode("filter", "value", 50.0); // "value" 키의 값이 50.0 이상인 메시지만 통과시키는 필터
//        PrintNode printer = new PrintNode("print");
//
//        // 커넥션 초기화
//        Connection conn1 = new Connection("conn-1", 10);
//        Connection conn2 = new Connection("conn-2", 10);
//
//        generator.getOutputPort().connect(conn1);
//        filter.getOutputPort().connect(conn2);
//        // 각 노드의 스레드 루프에서 conn.poll() 호출할 것이므로 Connection의 target 설정은 여기서 필수는 아님
//
//        // 생산자 (0.5초 간격으로 랜덤 숫자 10개 생성)
//        Thread generatorThread = new Thread(() -> {
//            for(int i = 0; i < 10; i++) {
//                double randomValue = Math.random() * 100; // 0 ~ 100 사이
//
//                generator.generate("value", randomValue);
//
//                try {
//                    Thread.sleep(500);
//                } catch (InterruptedException e) {
//                    break;
//                }
//            }
//
//            System.out.println("Generator 생산 완료");
//        }, "Generator-Thread");
//
//        // 필터 (conn1에서 꺼내서 검사 후 conn2로 전달)
//        Thread filterThread = new Thread(() -> {
//            while(running) {
//                Message message = conn1.poll(); // 데이터 올 때까지 대기
//
//                if(Objects.nonNull(message)) {
//                    System.out.println("[Filter] 검사 중: " + message.getPayload());
//                    filter.process(message); // 조건 맞으면 내부에서 conn2.deliver() 호출
//                }
//            }
//
//            System.out.println("Filter 스레드 종료");
//        }, "Filter-Thread");
//
//        // 소비자 (conn2에서 꺼내서 출력)
//        Thread printerThread = new Thread(() -> {
//            while(running) {
//                Message message = conn2.poll(); // 데이터 올 떄까지 대기
//
//                if(Objects.nonNull(message)) {
//                    printer.process(message);
//                }
//            }
//
//            System.out.println("Printer 스레드 종료");
//        }, "Printer-Thread");
//
//        generatorThread.start();
//        filterThread.start();
//        printerThread.start();
//
//        Thread.sleep(8000); // 8초 후 안전하게 종료 시도
//        running = false;
//
//        // Blocking 상태(poll)에 있는 스레드들 깨워서 종료시킴
//        generatorThread.interrupt();
//        filterThread.interrupt();
//        printerThread.interrupt();


//        System.out.println("=== FBP Engine step 4-6 ===");
//
//        // 노드 초기화
//        GeneratorNode generator = new GeneratorNode("gen");
//        FilterNode filter = new FilterNode("filter", "value", 50.0); // "value" 키의 값이 50.0 이상인 메시지만 통과시키는 필터
//        PrintNode printer = new PrintNode("print");
//
//        // 커넥션 초기화
//        Connection conn1 = new Connection("conn-1", 10);
//        Connection conn2 = new Connection("conn-2", 10);
//
//        generator.getOutputPort().connect(conn1);
//        filter.getOutputPort().connect(conn2);
//        // 각 노드의 스레드 루프에서 conn.poll() 호출할 것이므로 Connection의 target 설정은 여기서 필수는 아님
//
//        // 생산자 (0.5초 간격으로 랜덤 숫자 10개 생성)
//        Thread generatorThread = new Thread(() -> {
//            for(int i = 0; i < 10; i++) {
//                double randomValue = Math.random() * 100; // 0 ~ 100 사이
//
//                generator.generate("value", randomValue);
//                System.out.println("[Generator] 생산완료 (" + i + ") | 현재 버퍼 크기: " + conn1.getBufferSize());
//
//                try {
//                    Thread.sleep(100); // 0.1초 간격
//                } catch (InterruptedException e) {
//                    break;
//                }
//            }
//
//            System.out.println("Generator 총 생산 완료");
//        }, "Generator-Thread");
//
//        // 필터 (conn1에서 꺼내서 검사 후 conn2로 전달)
//        Thread filterThread = new Thread(() -> {
//            while(running) {
//                Message message = conn1.poll(); // 데이터 올 때까지 대기
//
//                if(Objects.nonNull(message)) {
//                    try {
//                        Thread.sleep(1000); // 1초 간격
//                    } catch (InterruptedException e) {
//                        break;
//                    }
//
//                    System.out.println("[Filter] 검사 중: " + message.getPayload());
//                    filter.process(message); // 조건 맞으면 내부에서 conn2.deliver() 호출
//                }
//            }
//
//            System.out.println("Filter 스레드 종료");
//        }, "Filter-Thread");
//
//        // 소비자 (conn2에서 꺼내서 출력)
//        Thread printerThread = new Thread(() -> {
//            while(running) {
//                Message message = conn2.poll(); // 데이터 올 떄까지 대기
//
//                if(Objects.nonNull(message)) {
//                    try {
//                        Thread.sleep(1000); // 1초 간격
//                    } catch (InterruptedException e) {
//                        break;
//                    }
//
//                    printer.process(message);
//                }
//            }
//
//            System.out.println("Printer 스레드 종료");
//        }, "Printer-Thread");
//
//        generatorThread.start();
//        filterThread.start();
//        printerThread.start();
//
//        Thread.sleep(15000); // 관찰 위해 15초 대기
//        running = false;
//
//        // Blocking 상태(poll)에 있는 스레드들 깨워서 종료시킴
//        generatorThread.interrupt();
//        filterThread.interrupt();
//        printerThread.interrupt();


//        System.out.println("=== FBP Engine step 5-6 ===");
//        // 타이머 -> 커넥션1 -> 필터 -> 커넥션2 -> 프린터
//        TimerNode timer = new TimerNode("timer", 500); // 0.5초 주기
//        FilterNode filter = new FilterNode("filter", "tick", 3.0); // tick >= 3
//        PrintNode printer = new PrintNode("printer");
//
//        Connection conn1 = new Connection("conn1");
//        timer.getOutputPort("out").connect(conn1);
//        conn1.setTarget(filter.getInputPort("in"));
//
//        Connection conn2 = new Connection("conn2");
//        filter.getOutputPort("out").connect(conn2);
//        conn2.setTarget(printer.getInputPort("in"));
//
//        log.info("=== initialize ===");
//        timer.initialize();
//        filter.initialize();
//        printer.initialize();
//
//        // FilterNode 스레드 -> conn1에서 꺼내서 filter에게 전달
//        Thread filterThread = new Thread(() -> {
//            while (!Thread.currentThread().isInterrupted()) {
//                Message msg = conn1.poll(); // 메시지 올 때까지 대기
//                if (msg != null) {
//                    filter.process(msg);
//                }
//            }
//        }, "Filter-Worker");
//
//        // PrintNode 스레드 -> conn2에서 꺼내서 printer에게 전달
//        Thread printerThread = new Thread(() -> {
//            while (!Thread.currentThread().isInterrupted()) {
//                Message msg = conn2.poll(); // 메시지 올 때까지 대기
//                if (msg != null) {
//                    printer.process(msg);
//                }
//            }
//        }, "Printer-Worker");
//
//        filterThread.start();
//        printerThread.start();
//
//        try {
//            Thread.sleep(3000); // 3초 동안 데이터 흐름 보기위해
//            // 0.5초 주기에 3초 대기니까 약 6개의 tick 발생할듯 (0, 1, 2, 3, 4, 5)
//        } catch (InterruptedException e) {
//            Thread.currentThread().interrupt();
//        }
//
//        log.info("=== shutdown start ===");
//        timer.shutdown();
//        filter.shutdown();
//        printer.shutdown();
//        filterThread.interrupt();
//        printerThread.interrupt();
//        log.info("=== shutdown finish ===");


        // GeneratorNode(화씨 온도 생성) → TransformNode(F→C 변환) → PrintNode
        // generator -> conn1 -> transform -> conn2 -> printer
//        System.out.println("=== FBP Engine step 6-2 ===");
//
//        // 노드
//        GeneratorNode generatorNode = new GeneratorNode("generator");
//        TransformNode f2cTransformNode = new TransformNode("f2c", msg -> {
//            Double fahrenheit = msg.get("temperature");
//            double celsius = (fahrenheit - 32) * 5.0 / 9.0;
//
//            return msg.withEntry("temperature", celsius);
//        });
//        PrintNode printNode = new PrintNode("printer");
//
//        // 커넥션
//        Connection conn1 = new Connection("conn1");
//        Connection conn2 = new Connection("conn2");
//
//        // 연결
//        generatorNode.getOutputPort("out").connect(conn1);
//        conn1.setTarget(f2cTransformNode.getInputPort("in"));
//        f2cTransformNode.getOutputPort("out").connect(conn2);
//        conn2.setTarget(printNode.getInputPort("in"));
//
//        // 비동기 처리 위한 워커스레드
//        Thread f2cWorker = new Thread(() -> {
//
//            while (!Thread.currentThread().isInterrupted()) {
//
//                Message msg = conn1.poll();
//
//                if (Objects.nonNull(msg)) {
//                    f2cTransformNode.process(msg);
//                }
//            }
//        }, "F2C-Worker");
//
//        Thread printWorker = new Thread(() -> {
//
//            while (!Thread.currentThread().isInterrupted()) {
//
//                Message msg = conn2.poll();
//
//                if (Objects.nonNull(msg)) {
//                    printNode.process(msg);
//                }
//            }
//        }, "Print-Worker");
//
//        f2cWorker.start();
//        printWorker.start();
//
//        // 데이터 생성 / 실행
//        log.info("=== Data Generation Start ===");
//
//        double[] temps = {100.0, 90.0, 80.0, 70.0}; // 화씨 100도 ~ 70도 데이터
//        for (double temp : temps) {
//            System.out.println();
//            log.info("[Main] Generating temperature : {}°F", temp);
//            generatorNode.generate("temperature", temp);
//            Thread.sleep(500); // 데이터 흐름 관찰 위해
//        }
//
//        // 종료
//        Thread.sleep(1000); // 마지막 데이터 처리 대기
//        System.out.println();
//        log.info("=== Shutting down ===");
//        f2cWorker.interrupt();
//        printWorker.interrupt();
//        log.info("=== Flow Finished ===");


        // SplitNode 사용한 분기 플로우
        // TimerNode -> SplitNode -> match -> PrintNode("경고")
        //                        -> mismatch -> PrintNode("정상")
        // SplitNode는 tick 값이 3 이상이면 match / 미만이면 mismatch 로 분기
        // 양쪽 PrintNode에서 각각 출력되는지 확인
//        System.out.println("=== FBP Engine step 6-4 ===");
//
//        TimerNode timer = new TimerNode("timer", 500); // 500ms마다 tick 생성
//
//        SplitNode splitter = new SplitNode("splitter", "tick", 3.0); // tick이 3.0 이상이면 match / 아니면 mismatch로 분기
//
//        PrintNode warnPrinter = new PrintNode("경고");
//        PrintNode normalPrinter = new PrintNode("정상");
//
//        // timer -> splitter -> {warn/normal} printer
//        Connection connIn = new Connection("conn-in");
//        Connection connMatch = new Connection("conn-match");
//        Connection connMismatch = new Connection("conn-mismatch");
//
//        // timer -> connIn -> splitter
//        timer.getOutputPort("out").connect(connIn);
//        connIn.setTarget(splitter.getInputPort("in"));
//
//        // splitter -> connMatch -> warnPrinter
//        splitter.getOutputPort("match").connect(connMatch);
//        connMatch.setTarget(warnPrinter.getInputPort("in"));
//
//        // splitter -> connMismatch -> normalPrinter
//        splitter.getOutputPort("mismatch").connect(connMismatch);
//        connMismatch.setTarget(normalPrinter.getInputPort("in"));
//
//        // splitter
//        Thread splitWorker = new Thread(() -> {
//            while(!Thread.currentThread().isInterrupted()) {
//                Message msg = connIn.poll();
//                if(Objects.nonNull(msg)) {
//                    splitter.process(msg);
//                }
//            }
//        }, "Split-Worker");
//
//        // warnPrinter
//        Thread warnWorker = new Thread(() -> {
//            while(!Thread.currentThread().isInterrupted()) {
//                Message msg = connMatch.poll();
//                if(Objects.nonNull(msg)) {
//                    warnPrinter.process(msg);
//                }
//            }
//        }, "Warn-Worker");
//
//        // normalPrinter
//        Thread normalWorker = new Thread(() -> {
//            while(!Thread.currentThread().isInterrupted()) {
//                Message msg = connMismatch.poll();
//                if(Objects.nonNull(msg)) {
//                    normalPrinter.process(msg);
//                }
//            }
//        }, "Normal-Worker");
//
//        splitWorker.start();
//        warnWorker.start();
//        normalWorker.start();
//
//        timer.initialize();
//        splitter.initialize();
//        warnPrinter.initialize();
//        normalPrinter.initialize();
//
//        Thread.sleep(3000); // 3초 (tick 0 ~ 5 생성 예상)
//
//        log.info("=== Shut Down ===");
//        timer.shutdown();
//        splitter.shutdown();
//        warnPrinter.shutdown();
//        normalPrinter.shutdown();
//        splitWorker.interrupt();
//        warnWorker.interrupt();
//        normalWorker.interrupt();


        // 4노드 파이프라인
        // TimerNode -> LogNode -> FilterNode(tick >= 3) -> PrintNode
        // 모든 노드에 initialize() 호출, 7초 후 shutdown()
        // LogNode에서는 모든 메시지 출력되고, PrintNode에서는 tick >= 3만 출력되는지 확인
//        System.out.println("=== FBP Engine step 6-5 ===");
//
//        TimerNode timer = new TimerNode("timer", 1000); // 1초
//        LogNode logger = new LogNode("logger");
//        FilterNode filter = new FilterNode("filter", "tick", 3.0); // 3 이상만 통과
//        PrintNode printer = new PrintNode("printer");
//
//        // timer -> conn1 -> -> logger -> conn2 -> filter -> conn3 -> printer
//        Connection conn1 = new Connection("c1");
//        Connection conn2 = new Connection("c2");
//        Connection conn3 = new Connection("c3");
//
//        timer.getOutputPort("out").connect(conn1);
//        conn1.setTarget(logger.getInputPort("in"));
//
//        logger.getOutputPort("out").connect(conn2);
//        conn2.setTarget(filter.getInputPort("in"));
//
//        filter.getOutputPort("out").connect(conn3);
//        conn3.setTarget(printer.getInputPort("in"));
//
//        Thread logWorker = createWorker(conn1, logger, "Log-Worker");
//        Thread filterWorker = createWorker(conn2, filter, "Filter-Worker");
//        Thread printWorker = createWorker(conn3, printer, "Print-Worker");
//
//        logWorker.start();
//        filterWorker.start();
//        printWorker.start();
//
//        timer.initialize();
//        logger.initialize();
//        filter.initialize();
//        printer.initialize();
//
//        log.info("=== 관촬을 위해 7초간 잠듭니다 ===");
//        Thread.sleep(7000);
//
//        log.info("=== Shut Down ===");
//        timer.shutdown();
//        logger.shutdown();
//        filter.shutdown();
//        printer.shutdown();
//
//        logWorker.interrupt();
//        filterWorker.interrupt();
//        printWorker.interrupt();


//        System.out.println("=== FBP Engine step 7-2 ===");
//
//        TimerNode timer = new TimerNode("timer", 1000);
//        LogNode logger = new LogNode("logger");
//        FilterNode filter = new FilterNode("filter", "tick", 3.0);
//        PrintNode printer = new PrintNode("printer");
//
//        // Flow 구성
//        Flow flow = new Flow("4-node-pipeline")
//                .addNode(timer).addNode(logger).addNode(filter).addNode(printer)
//                .connect("timer", "out", "logger", "in")     // conn index 0
//                .connect("logger", "out", "filter", "in")    // conn index 1
//                .connect("filter", "out", "printer", "in");  // conn index 2
//
//        // 워커 생성 (flow에서 생성된 커넥션을 순서대로 꺼내 사용)
//        List<Connection> conns = flow.getConnections();
//
//        Thread logWorker = createWorker(conns.get(0), logger, "Log-Worker");
//        Thread filterWorker = createWorker(conns.get(1), filter, "Filter-Worker");
//        Thread printWorker = createWorker(conns.get(2), printer, "Print-Worker");
//
//        logWorker.start();
//        filterWorker.start();
//        printWorker.start();
//
//        // 실행 및 종료
//        flow.initialize();
//
//        log.info("=== 관찰을 위해 7초간 잠듭니다 ===");
//        Thread.sleep(7000);
//
//        log.info("=== Shut Down ===");
//        flow.shutdown();
//
//        logWorker.interrupt();
//        filterWorker.interrupt();
//        printWorker.interrupt();


//        System.out.println("=== FBP Engine step 7-3 ===");
//
//        TimerNode timer = new TimerNode("timer", 500); // 500ms
//        SplitNode splitter = new SplitNode("splitter", "tick", 3.0);
//        PrintNode warnPrinter = new PrintNode("경고");
//        PrintNode normalPrinter = new PrintNode("정상");
//
//        // Flow 구성
//        Flow flow = new Flow("branching-pipeline")
//                .addNode(timer).addNode(splitter).addNode(warnPrinter).addNode(normalPrinter)
//                .connect("timer", "out", "splitter", "in")          // index 0: 입력선
//                .connect("splitter", "match", "경고", "in")          // index 1: 3 이상(경고)
//                .connect("splitter", "mismatch", "정상", "in");      // index 2: 3 미만(정상)
//
//        // 워커 스레드 생성 (flow에서 생성된 커넥션을 순서대로 꺼내 노드와 매칭)
//        List<Connection> conns = flow.getConnections();
//
//        // splitter 워커: 입력선(0)에서 데이터를 꺼내 splitter로 전달
//        Thread splitWorker = createWorker(conns.get(0), splitter, "Split-Worker");
//        // warn 워커: 매치선(1)에서 데이터를 꺼내 warnPrinter로 전달
//        Thread warnWorker = createWorker(conns.get(1), warnPrinter, "Warn-Worker");
//        // normal 워커: 미스매치선(2)에서 데이터를 꺼내 normalPrinter로 전달
//        Thread normalWorker = createWorker(conns.get(2), normalPrinter, "Normal-Worker");
//
//        splitWorker.start();
//        warnWorker.start();
//        normalWorker.start();
//
//        // 실행
//        flow.initialize();
//
//        log.info("=== 3초간 관찰 (tick 0~5 예상) ===");
//        Thread.sleep(3000);
//
//        // 종료
//        log.info("=== Shut Down ===");
//        flow.shutdown();
//
//        splitWorker.interrupt();
//        warnWorker.interrupt();
//        normalWorker.interrupt();


//        System.out.println("=== FBP Engine step 8-2 ===");
//        // 엔진
//        FlowEngine engine = new FlowEngine();
//
//        // 노드 생성
//        TimerNode timer = new TimerNode("timer", 1000);
//        LogNode logger = new LogNode("logger");
//
//        FilterNode filter = new FilterNode("filter", "tick", 3.0);
//        PrintNode printer = new PrintNode("printer");
//
//        Flow flow = new Flow("monitoring");
//        flow.addNode(timer).addNode(logger).addNode(filter).addNode(printer)
//                .connect("timer", "out", "logger", "in")
//                .connect("logger", "out", "filter", "in")
//                .connect("filter", "out", "printer", "in");
//
//        engine.register(flow);
//
//        engine.startFlow("monitoring");
//
//        List<Connection> conns = flow.getConnections();
//
//        Thread logWorker = createWorker(conns.get(0), logger, "Log-Worker");
//        Thread filterWorker = createWorker(conns.get(1), filter, "Filter-Worker");
//        Thread printWorker = createWorker(conns.get(2), printer, "Print-Worker");
//
//        logWorker.start();
//        filterWorker.start();
//        printWorker.start();
//
//        // 5초간 관찰
//        System.out.println("=== FlowEngine 기반 모니터링 중 (5초) ===");
//        Thread.sleep(5000);
//
//        engine.shutdown();
//
//        // 워커 스레드 중단
//        logWorker.interrupt();
//        filterWorker.interrupt();
//        printWorker.interrupt();


//        System.out.println("=== FBP Engine step 8-3 ===");
//        FlowEngine engine = new FlowEngine();
//
//        // 0.5초 주기
//        TimerNode timerA = new TimerNode("timerA", 500);
//        PrintNode printerA = new PrintNode("Printer-A");
//        Flow flowA = new Flow("flow-A");
//        flowA.addNode(timerA).addNode(printerA)
//                .connect("timerA", "out", "Printer-A", "in");
//
//        // 1.0초 주기
//        TimerNode timerB = new TimerNode("timerB", 1000);
//        PrintNode printerB = new PrintNode("Printer-B");
//        Flow flowB = new Flow("flow-B");
//        flowB.addNode(timerB).addNode(printerB)
//                .connect("timerB", "out", "Printer-B", "in");
//
//        // 엔진에 두 플로우 모두 등록, 시작
//        engine.register(flowA);
//        engine.register(flowB);
//
//        engine.startFlow("flow-A");
//        engine.startFlow("flow-B");
//
//        // 각각의 워커 스레드 생성 및 실행
//        // Flow A 워커
//        Thread workerA = createWorker(flowA.getConnections().getFirst(), printerA, "Worker-A");
//        // Flow B 워커
//        Thread workerB = createWorker(flowB.getConnections().getFirst(), printerB, "Worker-B");
//
//        workerA.start();
//        workerB.start();
//
//        System.out.println("=== 두 개의 플로우가 독립적으로 실행 중입니다 (5초) ===");
//        Thread.sleep(5000);
//
//        // 전체 종료
//        System.out.println("=== 전체 종료 ===");
//        engine.shutdown(); // 모든 등록된 플로우의 노드들을 정지시킴
//
//        workerA.interrupt();
//        workerB.interrupt();


//        System.out.println("=== FBP Engine step 8-4 ===");
//        FlowEngine engine = new FlowEngine();
//
//        // 0.5초 주기
//        TimerNode timerA = new TimerNode("timerA", 500);
//        PrintNode printerA = new PrintNode("Printer-A");
//        Flow flowA = new Flow("flow-A");
//        flowA.addNode(timerA).addNode(printerA)
//                .connect("timerA", "out", "Printer-A", "in");
//
//        // 1.0초 주기
//        TimerNode timerB = new TimerNode("timerB", 1000);
//        PrintNode printerB = new PrintNode("Printer-B");
//        Flow flowB = new Flow("flow-B");
//        flowB.addNode(timerB).addNode(printerB)
//                .connect("timerB", "out", "Printer-B", "in");
//
//        // 엔진에 두 플로우 모두 등록, 시작
//        engine.register(flowA);
//        engine.register(flowB);
//
//        engine.listFlows(); // 초기 리스트 확인
//
//        engine.startFlow("flow-A");
//        engine.startFlow("flow-B");
//
//        engine.listFlows(); // 상태 확인
//
//        // 각각의 워커 스레드 생성 및 실행
//        // Flow A 워커
//        Thread workerA = createWorker(flowA.getConnections().getFirst(), printerA, "Worker-A");
//        // Flow B 워커
//        Thread workerB = createWorker(flowB.getConnections().getFirst(), printerB, "Worker-B");
//
//        workerA.start();
//        workerB.start();
//
//        System.out.println("=== 두 개의 플로우가 독립적으로 실행 중입니다 (5초) ===");
//        Thread.sleep(5000);
//
//        log.info("=== flow-A 만 정지 시도");
//        engine.stopFlow("flow-A");
//        engine.listFlows(); // flow-A는 STOPPED, flow-B는 RUNNING이어야 함
//
//        // 전체 종료
//        System.out.println("=== 전체 종료 ===");
//        engine.shutdown(); // 모든 등록된 플로우의 노드들을 정지시킴
//
//        workerA.interrupt();
//        workerB.interrupt();


//        System.out.println("=== FBP Engine step 8-5 ===");
//        FlowEngine engine = new FlowEngine();
//
//        TimerNode timerA = new TimerNode("timerA", 3500);
//        PrintNode printerA = new PrintNode("Printer-A");
//        Flow flowA = new Flow("flow-A");
//        flowA.addNode(timerA).addNode(printerA)
//                .connect("timerA", "out", "Printer-A", "in");
//
//        TimerNode timerB = new TimerNode("timerB", 3500);
//        PrintNode printerB = new PrintNode("Printer-B");
//        Flow flowB = new Flow("flow-B");
//        flowB.addNode(timerB).addNode(printerB)
//                .connect("timerB", "out", "Printer-B", "in");
//
//        // 엔진에 두 플로우 모두 등록, 시작
//        engine.register(flowA);
//        engine.register(flowB);
//
//        Scanner scanner = new Scanner(System.in);
//        System.out.println("=== FBP Engine CLI 시작 ===");
//
//        // 명령어 루프
//        while (true) {
//            System.out.print("fbp> ");
//            String input = scanner.nextLine().trim();
//
//            if (input.isEmpty()) {
//                continue;
//            }
//
//            String[] tokens = input.split("\\s+"); // 개행 써서 공백 기준으로 잘르기
//            String command = tokens[0];
//
//            try {
//                if (command.equals("list")) {
//                    engine.listFlows();
//
//                } else if (command.equals("start")) {
//                    if (tokens.length < 2) {
//                        System.out.println("사용법: start <플로우ID>");
//                        continue;
//                    }
//                    String flowId = tokens[1];
//
//                    // 엔진 상태 RUNNING으로 변경
//                    engine.startFlow(flowId);
//
//                    // 실제 일할 스레드(워커) 생성 및 시작
//                    if (flowId.equals("flow-A") && !flowWorkers.containsKey("flow-A")) {
//                        Thread workerA = createWorker(flowA.getConnections().getFirst(), printerA, "Worker-A");
//                        flowWorkers.put("flow-A", List.of(workerA));
//                        workerA.start();
//                    } else if (flowId.equals("flow-B") && !flowWorkers.containsKey("flow-B")) {
//                        Thread workerB = createWorker(flowB.getConnections().getFirst(), printerB, "Worker-B");
//                        flowWorkers.put("flow-B", List.of(workerB));
//                        workerB.start();
//                    }
//
//                } else if (command.equals("stop")) {
//                    if (tokens.length < 2) {
//                        System.out.println("사용법: stop <플로우ID>");
//                        continue;
//                    }
//                    String flowId = tokens[1];
//
//                    // 엔진 상태 STOPPED로 변경 및 노드 shutdown 호출
//                    engine.stopFlow(flowId);
//
//                    // 해당 플로우의 스레드 강제 중단
//                    List<Thread> workers = flowWorkers.get(flowId);
//                    if (workers != null) {
//                        for (Thread w : workers) {
//                            w.interrupt();
//                        }
//                        flowWorkers.remove(flowId); // 맵에서 제거
//                    }
//
//                } else if (command.equals("exit")) {
//                    engine.shutdown();
//
//                    // 살아있는 모든 스레드 종료
//                    for (List<Thread> workers : flowWorkers.values()) {
//                        for (Thread w : workers) {
//                            w.interrupt();
//                        }
//                    }
//                    System.out.println("[Engine] 엔진 종료됨");
//                    break;
//
//                } else {
//                    System.out.println("알 수 없는 명령어입니다. (list, start, stop, exit)");
//                }
//            } catch (Exception e) {
//                System.out.println("Error: " + e.getMessage());
//            }
//        }
//
//        scanner.close();


//        System.out.println("=== FBP Engine step 9-4 ===");
//
//        TimerNode timer = new TimerNode("timer", 1000);
//        TemperatureSensorNode sensor = new TemperatureSensorNode("sensor", 15.0, 45.0);
//        ThresholdFilterNode filter = new ThresholdFilterNode("filter", "temperature", 30.0);
//        AlertNode alertNode = new AlertNode("alertNode");
//        LogNode logNode = new LogNode("logNode");
//
//        Flow flow = new Flow("monitoringFlow");
//        flow.addNode(timer)
//                .addNode(sensor)
//                .addNode(filter)
//                .addNode(alertNode)
//                .addNode(logNode)
//                .connect("timer", "out", "sensor", "trigger")
//                .connect("sensor", "out", "filter", "in")
//                .connect("filter", "alert", "alertNode", "in")
//                .connect("filter", "normal", "logNode", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("monitoringFlow");
//
//        List<Thread> workers = new ArrayList<>();
//
//        // 각각의 커넥션에 대해 워커 생성 및 실행
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            // 어떤 입력 포트로 들어가는 커넥션인지 확인
//            if (targetPort == sensor.getInputPort("trigger")) {
//                targetNode = sensor;
//            } else if (targetPort == filter.getInputPort("in")) {
//                targetNode = filter;
//            } else if (targetPort == alertNode.getInputPort("in")) {
//                targetNode = alertNode;
//            } else if (targetPort == logNode.getInputPort("in")) {
//                targetNode = logNode;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println("=== 모니터링 시스템이 가동 중입니다 (10초) ===");
//        Thread.sleep(10000);
//
//        // 전체 종료
//        System.out.println("=== 10초 경과: 시스템 전체 종료 ===");
//        engine.shutdown(); // 모든 노드 정지 상태로 변경 및 shutdown 호출
//
//        // 모든 워커 인터럽트
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }


//        System.out.println("=== FBP Engine step 9-5 ===");
//
//        List<Thread> workers = new ArrayList<>();
//
//        TimerNode timer = new TimerNode("timer", 1000);
//
//        TemperatureSensorNode tempSensor = new TemperatureSensorNode("tempSensor", 15.0, 45.0);
//        ThresholdFilterNode tempFilter = new ThresholdFilterNode("tempFilter", "temperature", 30.0);
//        AlertNode tempAlert = new AlertNode("tempAlert");
//
//        HumiditySensorNode humSensor = new HumiditySensorNode("humSensor", 30.0, 90.0);
//        ThresholdFilterNode humFilter = new ThresholdFilterNode("humFilter", "humidity", 70.0);
//        AlertNode humAlert = new AlertNode("humAlert");
//
//        LogNode logNode = new LogNode("logNode");
//
//        Flow flow = new Flow("totalMonitoringFlow");
//        flow.addNode(timer)
//                .addNode(tempSensor).addNode(tempFilter).addNode(tempAlert)
//                .addNode(humSensor).addNode(humFilter).addNode(humAlert)
//                .addNode(logNode);
//
//        flow.connect("timer", "out", "tempSensor", "trigger") // 타이머 하나가
//                .connect("timer", "out", "humSensor", "trigger")  // 두 센서를 동시에 트리거
//
//                .connect("tempSensor", "out", "tempFilter", "in")
//                .connect("tempFilter", "alert", "tempAlert", "in")
//                .connect("tempFilter", "normal", "logNode", "in")
//
//                .connect("humSensor", "out", "humFilter", "in")
//                .connect("humFilter", "alert", "humAlert", "in")
//                .connect("humFilter", "normal", "logNode", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("totalMonitoringFlow");
//
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            // 목적지 노드 판별
//            if (targetPort == tempSensor.getInputPort("trigger")) {
//                targetNode = tempSensor;
//            } else if (targetPort == humSensor.getInputPort("trigger")) {
//                targetNode = humSensor;
//            } else if (targetPort == tempFilter.getInputPort("in")) {
//                targetNode = tempFilter;
//            } else if (targetPort == humFilter.getInputPort("in")) {
//                targetNode = humFilter;
//            } else if (targetPort == tempAlert.getInputPort("in")) {
//                targetNode = tempAlert;
//            } else if (targetPort == humAlert.getInputPort("in")) {
//                targetNode = humAlert;
//            } else if (targetPort == logNode.getInputPort("in")) {
//                targetNode = logNode;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println(">>> [Engine] 온습도 통합 모니터링 가동 중 (10초)...");
//        Thread.sleep(10000);
//
//        System.out.println(">>> [Engine] 10초 경과: 시스템 종료");
//        engine.shutdown();
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }


//        System.out.println("=== FBP Engine step 9-6 ===");
//        List<Thread> workers = new ArrayList<>();
//
//        TimerNode timer = new TimerNode("timer", 1000);
//
//        TemperatureSensorNode tempSensor = new TemperatureSensorNode("tempSensor", 15.0, 45.0);
//        ThresholdFilterNode tempFilter = new ThresholdFilterNode("tempFilter", "temperature", 30.0);
//        AlertNode tempAlert = new AlertNode("tempAlert");
//
//        String projectPath = System.getProperty("user.dir");
//        String resourcePath = projectPath + "/src/main/resources/normal_temperature.txt";
//        FileWriterNode tempFileWriter = new FileWriterNode("tempFileWriter", resourcePath);
//
//        HumiditySensorNode humSensor = new HumiditySensorNode("humSensor", 30.0, 90.0);
//        ThresholdFilterNode humFilter = new ThresholdFilterNode("humFilter", "humidity", 70.0);
//        AlertNode humAlert = new AlertNode("humAlert");
//
//        LogNode logNode = new LogNode("logNode");
//
//        Flow flow = new Flow("totalMonitoringFlow");
//        flow.addNode(timer)
//                .addNode(tempSensor).addNode(tempFilter).addNode(tempAlert).addNode(tempFileWriter) // FileWriter 추가
//                .addNode(humSensor).addNode(humFilter).addNode(humAlert)
//                .addNode(logNode);
//
//        flow.connect("timer", "out", "tempSensor", "trigger")
//                .connect("timer", "out", "humSensor", "trigger")
//
//                .connect("tempSensor", "out", "tempFilter", "in")
//                .connect("tempFilter", "alert", "tempAlert", "in")
//                .connect("tempFilter", "normal", "logNode", "in")
//                .connect("tempFilter", "normal", "tempFileWriter", "in")
//
//                .connect("humSensor", "out", "humFilter", "in")
//                .connect("humFilter", "alert", "humAlert", "in")
//                .connect("humFilter", "normal", "logNode", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("totalMonitoringFlow");
//
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            // 목적지 노드 판별
//            if (targetPort == tempSensor.getInputPort("trigger")) {
//                targetNode = tempSensor;
//            } else if (targetPort == humSensor.getInputPort("trigger")) {
//                targetNode = humSensor;
//            } else if (targetPort == tempFilter.getInputPort("in")) {
//                targetNode = tempFilter;
//            } else if (targetPort == humFilter.getInputPort("in")) {
//                targetNode = humFilter;
//            } else if (targetPort == tempAlert.getInputPort("in")) {
//                targetNode = tempAlert;
//            } else if (targetPort == humAlert.getInputPort("in")) {
//                targetNode = humAlert;
//            } else if (targetPort == logNode.getInputPort("in")) {
//                targetNode = logNode;
//            } else if (targetPort == tempFileWriter.getInputPort("in")) { // [추가] FileWriter 노드 워커 할당
//                targetNode = tempFileWriter;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println(">>> [Engine] 온습도 통합 모니터링 가동 중 (정상 온도 파일 저장 포함)...");
//        Thread.sleep(10000);
//
//        System.out.println(">>> [Engine] 10초 경과: 시스템 종료");
//        engine.shutdown();
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }


//        System.out.println("=== FBP Engine step 10-5 ===");
//
//        // 파일 경로 설정, 이전 기록 삭제
//        String projectPath = System.getProperty("user.dir");
//        String resourcePath = projectPath + "/src/main/resources/normal_temperature.txt";
//        Files.deleteIfExists(Path.of(resourcePath));
//
//        TimerNode timer = new TimerNode("timer", 1000);
//        TemperatureSensorNode sensor = new TemperatureSensorNode("sensor", 15.0, 45.0);
//        ThresholdFilterNode filter = new ThresholdFilterNode("filter", "temperature", 30.0);
//        AlertNode alerter = new AlertNode("alerter");
//        LogNode logger = new LogNode("logger");
//        FileWriterNode fileWriter = new FileWriterNode("fileWriter", resourcePath);
//
//        Flow flow = new Flow("finalIntegration");
//        flow.addNode(timer)
//                .addNode(sensor)
//                .addNode(filter)
//                .addNode(alerter)
//                .addNode(logger)
//                .addNode(fileWriter)
//                .connect("timer", "out", "sensor", "trigger")
//                .connect("sensor", "out", "filter", "in")
//                .connect("filter", "alert", "alerter", "in")
//                .connect("filter", "normal", "logger", "in")
//                .connect("logger", "out", "fileWriter", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("finalIntegration");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            if (targetPort == sensor.getInputPort("trigger")) {
//                targetNode = sensor;
//            } else if (targetPort == filter.getInputPort("in")) {
//                targetNode = filter;
//            } else if (targetPort == alerter.getInputPort("in")) {
//                targetNode = alerter;
//            } else if (targetPort == logger.getInputPort("in")) {
//                targetNode = logger;
//            } else if (targetPort == fileWriter.getInputPort("in")) {
//                targetNode = fileWriter;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println("시스템 가동 중... (10초)");
//        Thread.sleep(10000);
//
//        System.out.println("10초 경과: 시스템 종료");
//        engine.shutdown();
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }


        // MqttSubscriberNode → PrintNode 플로우를 구성하고, 외부에서 mosquitto_pub로 메시지를 발행하면 PrintNode에서 출력되는지 확인하라.
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "mqtt/test" -m '{"user":"jaemin", "msg":"Anywhere is okay!"}'
//        System.out.println("=== FBP Engine step 2-5 ===");
//
//        Map<String, Object> mqttConfig = new HashMap<>();
//        mqttConfig.put("brokerUrl", "tcp://localhost:1883");
//        mqttConfig.put("clientId", "jaemin-subscriber");
//        mqttConfig.put("topic", "mqtt/test");
//        mqttConfig.put("qos", 1);
//
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", mqttConfig);
//        PrintNode printer = new PrintNode("print-node");
//
//        Flow flow = new Flow("mqttTestFlow");
//        flow.addNode(subscriber)
//                .addNode(printer)
//                .connect("sub-node", "out", "print-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//
////        subscriber.connect(); -> 호출하면 안 됨.
//        engine.startFlow("mqttTestFlow");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            // Printer 노드로 향하는 연결에 워커 할당
//            if (targetPort == printer.getInputPort("in")) {
//                targetNode = printer;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println("MQTT 메시지 대기 중...");
//
//        Thread.sleep(30000);
//
//        System.out.println("테스트 종료");
//        subscriber.disconnect();
//        engine.shutdown();
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }





        // MqttPublisherNode를 사용하여, GeneratorNode가 생성한 메시지를 MQTT Broker에 발행하고, mosquitto_sub로 수신되는지 확인하라.
        // '''자바 실행 전''' 다른 터미널에서 실행
        // docker exec -it iot-mosquitto mosquitto_sub -h localhost -t "mqtt/output" -v
//        System.out.println("=== FBP Engine step 2-6 ===");
//
//        GeneratorNode generator = new GeneratorNode("gen-node");
//
//        Map<String, Object> mqttConfig = new HashMap<>();
//        mqttConfig.put("brokerUrl", "tcp://localhost:1883");
//        mqttConfig.put("clientId", "jaemin-publisher");
//        mqttConfig.put("topic", "mqtt/output");
//        mqttConfig.put("qos", 1);
//        mqttConfig.put("retained", false);
//
//        MqttPublisherNode publisher = new MqttPublisherNode("pub-node", mqttConfig);
//
//        Flow flow = new Flow("mqttPubFlow");
//        flow.addNode(generator)
//                .addNode(publisher)
//                .connect("gen-node", "out", "pub-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("mqttPubFlow");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            if (conn.getTarget() == publisher.getInputPort("in")) {
//                Thread worker = createWorker(conn, publisher, "Worker-Publisher");
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println("MQTT 발행 시작");
//
//        generator.generate("name", "Jiwon");
//
//        Thread.sleep(20000);
//
//        System.out.println("테스트 종료");
//        engine.shutdown(); // 내부에서 publisher.disconnect() 호출됨
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }




        // 양방향 MQTT 플로우를 구성하라.
        /*
        [MqttSubscriberNode("sensor/temp")] → [FilterNode(temperature > 30)]
                                           ↓
                                    [MqttPublisherNode("alert/temp")]
         */
        // 자바 먼저 실행하고, 순서대로 실행
        // 터미널 A - 감시용
        // docker exec -it iot-mosquitto mosquitto_sub -h localhost -t "alert/temp" -v
        // 터미널 B - 전송용 (필터 통과 30도 초과)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 35.0}'
        // 터미널 B - 전송용 (필터 차단 30도 이하)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 20.0}'
//        System.out.println("=== FBP Engine step 2-7 ===");
//
//        Map<String, Object> subconfig = new HashMap<>();
//        subconfig.put("brokerUrl", "tcp://localhost:1883");
//        subconfig.put("clientId", "jaemin-subscriber");
//        subconfig.put("topic", "sensor/temp");
//        subconfig.put("qos", 1);
//
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subconfig);
//
//        FilterNode filter = new FilterNode("filter-node", "temperature", 30.0);
//
//        Map<String, Object> pubConfig = new HashMap<>();
//        pubConfig.put("brokerUrl", "tcp://localhost:1883");
//        pubConfig.put("clientId", "jaemin-publisher");
//        pubConfig.put("topic", "alert/temp");
//        pubConfig.put("qos", 1);
//        pubConfig.put("retained", false);
//
//        MqttPublisherNode publisher = new MqttPublisherNode("pub-node", pubConfig);
//
//        Flow flow = new Flow("mqttFlow");
//        flow.addNode(subscriber)
//                .addNode(filter)
//                .addNode(publisher)
//                .connect("sub-node", "out", "filter-node", "in")
//                .connect("filter-node", "out", "pub-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("mqttFlow");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            InputPort targetPort = conn.getTarget();
//
//            // FilterNode로 향하는 연결 확인
//            if (targetPort == filter.getInputPort("in")) {
//                targetNode = filter;
//            }
//            // MqttPublisherNode로 향하는 연결 확인
//            else if (targetPort == publisher.getInputPort("in")) {
//                targetNode = publisher;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        System.out.println("[sensor/temp] -> [Filter(>30)] -> [alert/temp] 가동 중");
//
//        Thread.sleep(60000); // 1분간 테스트 유지
//
//        engine.shutdown();
//        for (Thread worker : workers) {
//            worker.interrupt();
//        }




        /*
        과제 3-5: 과제 3-2의 ModbusTcpClient와 과제 3-4의 ModbusTcpSimulator를 조합하여 독립 테스트 프로그램을 작성하라.
        시뮬레이터: 포트 5020에서 동작. 레지스터 10개. 초기값: [250, 600, 1, 0, 0, 0, 0, 0, 0, 0]
        클라이언트: 시뮬레이터에 연결하여 주소 0~2 레지스터 읽기 → 출력 → 주소 2에 값 100 쓰기 → 다시 읽어서 변경 확인
         */
//        System.out.println("=== FBP Engine step 3-5 ===");
//        int port = 5020;
//
//        // 시뮬레이터 설정
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(port, 10);
//
//        // 초기값 설정
//        simulator.setRegister(0, 250);
//        simulator.setRegister(1, 600);
//        simulator.setRegister(2, 1);
//
//        try {
//            // 시뮬레이터 시작
//            simulator.start();
//
//            // 시뮬레이터 스레드가 뜰 때까지 잠시 대기
//            Thread.sleep(500);
//
//            // 클라 생성, 연결
//            ModbusTcpClient client = new ModbusTcpClient("localhost", port);
//            client.connect();
//
//            log.info("[Test 1] 초기 레지스터 (0 ~ 2) 읽기 시작");
//            // 주소 0번부터 3개 읽기
//            int[] initialValues = client.readHoldingRegisters(1, 0, 3);
//            log.info("읽기 결과 : {}", Arrays.toString(initialValues));
//
//            // 검증
//            if(initialValues[0] == 250 && initialValues[1] == 600 && initialValues[2] == 1) {
//                log.info("초기 데이터 검증 성공");
//            }
//
//            log.info("[Test 2] 주소 2번에 값 100 쓰기 (FC 06)");
//            client.writeSingleRegister(1, 2, 100);
//            log.info("쓰기 완료");
//
//            log.info("[Test 3] 쓰기 이후 다시 읽어서 변경 확인");
//            int[] afterValues = client.readHoldingRegisters(1, 0, 3);
//            log.info("다시 읽기 결과 : {}", Arrays.toString(afterValues));
//
//            // 검증
//            if(afterValues[2] == 100) {
//                log.info("데이터 쓰기 및 변경 확인 성공");
//            }
//
//            // 예외 처리 테스트 (존재하지 않는 주소 접근)
//            log.info("[Test 4] 에러 응답 테스트 (없는 주소 15번 읽기)");
//            try {
//                client.readHoldingRegisters(1, 15, 1); // 주소 15번부터 1개 읽기
//            } catch (ModbusException e) {
//                log.info("예상된 에러 발생 : {}", e.getMessage());
//            }
//
//            // 종료
//            client.disconnect();
//            simulator.start();
//            log.info("테스트 종료, 자원 해제 완료");
//        } catch (Exception e) {
//            String errorMsg = Objects.nonNull(e.getMessage()) ? e.getMessage() : e.getClass().getSimpleName();
//            log.error("[Main] 테스트 중 예상치 못한 오류 발생 : {}", errorMsg);
//        }





        // 과제 3-8: TimerNode → ModbusReaderNode → PrintNode 플로우를 구성하고, 시뮬레이터에서 레지스터 값을 주기적으로 읽어 출력하라.
//        System.out.println("=== FBP Engine step 3-8 ===");
//
//        // 시뮬레이터
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 250); // 온도 25.0
//        simulator.setRegister(1, 600); // 습도 60.0
//        simulator.setRegister(2, 1); // 상태
//        simulator.start();
//
//        // 타이머
//        TimerNode timer = new TimerNode("timer-node", 2000); // 2초마다 트리거
//
//        // ModbusReaderNode 컨피그
//        Map<String, Object> readerConfig = new HashMap<>();
//        readerConfig.put("host", "localhost");
//        readerConfig.put("port", 5020);
//        readerConfig.put("slaveId", 1);
//        readerConfig.put("startAddress", 0);
//        readerConfig.put("count", 3);
//
//        // registerMapping
//        // 온도
//        Map<String, Object> tempMapping = new HashMap<>();
//        tempMapping.put("name", "temperature");
//        tempMapping.put("scale", 0.1);
//
//        // 습도
//        Map<String, Object> humidityMapping = new HashMap<>();
//        humidityMapping.put("name", "humidity");
//        humidityMapping.put("scale", 0.1);
//
//        // 상태
//        Map<String, Object> statusMapping = new HashMap<>();
//        statusMapping.put("name", "status");
//
//        // registerMapping 에다가 인덱스 주소와 함께 각각의 매핑들 넣어줌
//        Map<String, Object> registerMapping = new HashMap<>();
//        registerMapping.put("0", tempMapping);
//        registerMapping.put("1", humidityMapping);
//        registerMapping.put("2", statusMapping);
//
//        // readerConfig에 registerMapping 넣어줌
//        readerConfig.put("registerMapping", registerMapping);
//
//        ModbusReaderNode reader = new ModbusReaderNode("reader-node", readerConfig);
//        PrintNode printer = new PrintNode("print-node");
//
//        // 플로우
//        Flow flow = new Flow("modbusFlow")
//                .addNode(timer)
//                .addNode(reader)
//                .addNode(printer)
//                .connect("timer-node", "out", "reader-node", "trigger")
//                .connect("reader-node", "out", "print-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("modbusFlow");
//
//        // 워커스레드
//        List<Thread> workers = new ArrayList<>();
//        for(Connection conn : flow.getConnections()) {
//            InputPort targetPort = conn.getTarget();
//            Node targetNode = null;
//
//            if(targetPort.equals(reader.getInputPort("trigger"))) {
//                targetNode = reader;
//            } else if(targetPort.equals(printer.getInputPort("in"))) {
//                targetNode = printer;
//            }
//
//            if(Objects.nonNull(targetNode)) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        log.info("시뮬레이터 시작 (2초 간격)");
//        Thread.sleep(10000); // 10초 동작
//
//        log.info("종료");
//        engine.shutdown();
//        simulator.start();
//        for(Thread worker : workers) {
//            worker.interrupt();
//        }





        /*
        과제 3-9: ModbusReaderNode → ThresholdFilterNode → ModbusWriterNode 플로우를 구성하라.
        ReaderNode는 온도 레지스터(주소 0)를 읽고
        ThresholdFilterNode는 임계값 이상이면 통과시키고
        WriterNode는 제어 레지스터(주소 2)에 알림 코드(1)를 기록
        시뮬레이터에서 주소 2의 값이 변경되었는지 getRegister(2)로 확인
         */
//        System.out.println("=== FBP Engine step 3-9 ===");
//
//        // 시뮬레이터
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 350); // 온도 35.0 -> 임계값 초과
//        simulator.setRegister(2, 0); // 제어 레지스터 초기값 0
//        simulator.start();
//
//        // ModbusReaderNode
//        Map<String, Object> readerConfig = new HashMap<>();
//        readerConfig.put("host", "localhost");
//        readerConfig.put("port", 5020);
//        readerConfig.put("slaveId", 1);
//        readerConfig.put("startAddress", 0);
//        readerConfig.put("count", 1); // 읽을 레지스터 개수 -> 온도 레지스터 하나만 읽으면 되므로
//
//        Map<String, Object> tempMapping = new HashMap<>();
//        tempMapping.put("name", "temperature");
//        tempMapping.put("scale", 0.1);
//
//        Map<String, Object> registerMapping = new HashMap<>();
//        registerMapping.put("0", tempMapping);
//
//        readerConfig.put("registerMapping", registerMapping);
//
//        ModbusReaderNode reader = new ModbusReaderNode("reader-node", readerConfig);
//
//        // ThresholdFilterNode -> 30.0 초과 시 alert
//        ThresholdFilterNode filter = new ThresholdFilterNode("filter-node", "temperature", 30.0);
//
//        // ModbusWriterNode -> 주소 2에 알림 코드(1) 기록
//        Map<String, Object> writerConfig = new HashMap<>();
//        writerConfig.put("host", "localhost");
//        writerConfig.put("port", 5020);
//        writerConfig.put("slaveId", 1);
//        writerConfig.put("registerAddress", 2); // 주소 2에 기록
//        writerConfig.put("valueField", "temperature"); // valueFiled를 "temperature"로 설정하고 스케일로 변환
//        writerConfig.put("scale", 10.0); // 35.0 * 10 = 350 -> 레지스터에 350 기록
//
//        ModbusWriterNode writer = new ModbusWriterNode("writer-node", writerConfig);
//
//        // Timer -> 2초마다 트리거
//        TimerNode timer = new TimerNode("timer-node", 2000);
//
//        // 플로우
//        Flow flow = new Flow("thresholdFlow");
//        flow.addNode(timer)
//                .addNode(reader)
//                .addNode(filter)
//                .addNode(writer)
//                .connect("timer-node", "out", "reader-node", "trigger")
//                .connect("reader-node", "out", "filter-node", "in")
//                .connect("filter-node", "alert", "writer-node", "in");
//        // normal 포트는 연결 안 함. 임계값 이하면 그냥 버림
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("thresholdFlow");
//
//        // 워커
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            InputPort targetPort = conn.getTarget();
//            Node targetNode = null;
//
//            if (targetPort == reader.getInputPort("trigger")) {
//                targetNode = reader;
//            } else if (targetPort == filter.getInputPort("in")) {
//                targetNode = filter;
//            } else if (targetPort == writer.getInputPort("in")) {
//                targetNode = writer;
//            }
//
//            if (targetNode != null) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        log.info("온도 모니터링 시작 (임계값 30.0도)");
//        log.info("초기 레지스터[2] = {}", simulator.getRegister(2));
//
//        Thread.sleep(6000); // 6초 동작 -> 약 3회 풀링
//
//        int controlRegister = simulator.getRegister(2);
//        log.info("최종 레지스터[2] = {}", controlRegister);
//
//        engine.shutdown();
//        simulator.stop();
//        for(Thread worker : workers) {
//            worker.interrupt();
//        }






        // 과제 4-4: 4.4절의 통합 플로우를 구현하고, MQTT Broker와 MODBUS 시뮬레이터를 사용하여 End-to-End 동작을 확인하라.
        // 시나리오: 센서 데이터 수집 -> 규칙 평가 -> 장비 제어 + 알림
        // [MqttSubscriberNode]          ← MQTT Broker에서 센서 데이터 수신
        //        ↓
        // [RuleNode: temperature > 30]  ← 규칙 평가
        //    ↓match              ↓mismatch
        // [MqttPublisherNode]    [LogNode]
        //    (알림 발행)            (정상 기록)
        //    ↓
        // [ModbusWriterNode]     ← MODBUS 장비에 제어 명령 전송
        //    (팬 가동 명령)

        // 이 플로우가 동작하면:
        // 센서가 MQTT로 온도 데이터를 발행
        // MqttSubscriberNode가 수신하여 FBP 메시지로 변환
        // RuleNode가 30도 초과 여부를 판단
        // 초과 시: MQTT로 알림 발행 + MODBUS로 팬 가동 명령
        // 정상 시: 로그 기록
//        System.out.println("=== FBP Engine step 4-4 ===");
//
//        // 시뮬레이터
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 0); // 팬 제어 레지스터 초기값
//        simulator.start();
//
//        // MqttSubscriberNode
//        Map<String, Object> subConfig = new HashMap<>();
//        subConfig.put("brokerUrl", "tcp://localhost:1883");
//        subConfig.put("clientId", "subscriber");
//        subConfig.put("topic", "sensor/temp");
//        subConfig.put("qos", 1);
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);
//
//        // RuleNode (temperature > 30)
//        RuleNode rule = new RuleNode("rule-node", "temperature > 30.0");
//
//        // MqttPublisherNode (알림 발행)
//        Map<String, Object> pubConfig = new HashMap<>();
//        pubConfig.put("brokerUrl", "tcp://localhost:1883");
//        pubConfig.put("clientId", "publisher");
//        pubConfig.put("topic", "alert/temp");
//        pubConfig.put("qos", 1);
//        pubConfig.put("retained", false);
//        MqttPublisherNode publisher = new MqttPublisherNode("pub-node", pubConfig);
//
//        // LogNode (정상 온도 기록)
//        LogNode logger = new LogNode("log-node");
//
//        // ModbusWriterNode (팬 가동 명령)
//        Map<String, Object> writerConfig = new HashMap<>();
//        writerConfig.put("host", "localhost");
//        writerConfig.put("port", 5020);
//        writerConfig.put("slaveId", 1);
//        writerConfig.put("registerAddress", 0);
//        writerConfig.put("valueField", "temperature");
//        writerConfig.put("scale", 10.0);
//        ModbusWriterNode writer = new ModbusWriterNode("writer-node", writerConfig);
//
//        Flow flow = new Flow("integratedFlow");
//        flow.addNode(subscriber)
//                .addNode(rule)
//                .addNode(publisher)
//                .addNode(writer)
//                .addNode(logger)
//                .connect("sub-node", "out", "rule-node", "in")
//                .connect("rule-node", "match", "pub-node", "in")
//                .connect("rule-node", "match", "writer-node", "in") // match에서 pub이랑 writer 둘 다 연결 (병렬)
//                .connect("rule-node", "mismatch", "log-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("integratedFlow");
//
//        // 워커스레드
//        List<Thread> workers = new ArrayList<>();
//        for(Connection conn : flow.getConnections()) {
//
//            InputPort targetPort = conn.getTarget();
//            Node targetNode = null;
//
//            if(targetPort.equals(rule.getInputPort("in"))) {
//                targetNode = rule;
//            } else if(targetPort.equals(publisher.getInputPort("in"))) {
//                targetNode = publisher;
//            } else if(targetPort.equals(writer.getInputPort("in"))) {
//                targetNode = writer;
//            } else if(targetPort.equals(logger.getInputPort("in"))) {
//                targetNode = logger;
//            }
//
//            if(Objects.nonNull(targetNode)) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        log.info("플로우 가동 중 ... Mosquitto_pub으로 메시지를 발행하세요.");
//        log.info("초기 MODBUS 레지스터[0] = {}", simulator.getRegister(0));
//
//        // 테스트용 발행 명령:
//        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 35.0}'
//        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 25.0}'
//
//        Thread.sleep(30000);
//
//        log.info("최종 MODBUS 레지스터[0] = {}", simulator.getRegister(0));
//
//        engine.shutdown();
//        simulator.stop();
//        for(Thread worker : workers) {
//            worker.interrupt();
//        }





        // 시나리오 1: MQTT → Rule → MQTT (순수 MQTT)
        // Mosquitto_pub로 sensor/temp에 {"value": 35.0} 발행
        // MqttSubscriberNode가 수신
        // RuleNode(value > 30)가 match로 분기
        // MqttPublisherNode가 alert/temp에 발행
        // Mosquitto_sub로 알림 수신 확인

        // 구독 (별도 터미널)
        // docker exec -it iot-mosquitto mosquitto_sub -h localhost -t "alert/temp" -v

        // 임계값 초과 (match → alert/temp 발행)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"value": 35.0}'

        // 임계값 이하 (mismatch → log)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"value": 25.0}'
//        System.out.println("=== FBP Engine step 5-1 (5.3절 시나리오 1) ===");
//
//        // MqttSubscriberNode
//        Map<String, Object> subConfig = new HashMap<>();
//        subConfig.put("brokerUrl", "tcp://localhost:1883");
//        subConfig.put("clientId", "scenario1-subscriber");
//        subConfig.put("topic", "sensor/temp");
//        subConfig.put("qos", 1);
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);
//
//        // RuleNode (value > 30)
//        RuleNode rule = new RuleNode("rule-node", "value > 30.0");
//
//        // MqttPublisherNode
//        Map<String, Object> pubConfig = new HashMap<>();
//        pubConfig.put("brokerUrl", "tcp://localhost:1883");
//        pubConfig.put("clientId", "scenario1-publisher");
//        pubConfig.put("topic", "alert/temp");
//        pubConfig.put("qos", 1);
//        pubConfig.put("retained", false);
//        MqttPublisherNode publisher = new MqttPublisherNode("pub-node", pubConfig);
//
//        // LogNode - mismatch 시 기록
//        LogNode logger = new LogNode("log-node");
//
//        Flow flow = new Flow("scenario1");
//        flow.addNode(subscriber).addNode(rule).addNode(publisher).addNode(logger)
//                .connect("sub-node",  "out",      "rule-node", "in")
//                .connect("rule-node", "match",    "pub-node",  "in")
//                .connect("rule-node", "mismatch", "log-node",  "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("scenario1");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            if      (conn.getTarget() == rule.getInputPort("in"))      targetNode = rule;
//            else if (conn.getTarget() == publisher.getInputPort("in")) targetNode = publisher;
//            else if (conn.getTarget() == logger.getInputPort("in"))    targetNode = logger;
//
//            if (targetNode != null) {
//                Thread w = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                w.start();
//                workers.add(w);
//            }
//        }
//
//        log.info("가동 중...");
//
//        Thread.sleep(30000);
//
//        engine.shutdown();
//        workers.forEach(Thread::interrupt);






        // 시나리오 2: Timer → MODBUS Reader → Rule → MODBUS Writer
        // TimerNode가 1초마다 트리거
        // ModbusReaderNode가 시뮬레이터의 온도 레지스터를 읽음
        // RuleNode가 임계값 평가
        // ModbusWriterNode가 제어 레지스터에 명령 기록
        // 시뮬레이터에서 제어 레지스터 값 변경 확인
//        System.out.println("=== FBP Engine step 5-1 (5.3절 시나리오 2) ===");
//
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 350); // 온도 35.0 (임계값 초과)
//        simulator.start();
//
//        TimerNode timer = new TimerNode("timer-node", 1000); // 1초마다 트리거
//
//        Map<String, Object> readerConfig = new HashMap<>();
//        readerConfig.put("host", "localhost");
//        readerConfig.put("port", 5020);
//        readerConfig.put("slaveId", 1);
//        readerConfig.put("startAddress", 0);
//        readerConfig.put("count", 1);
//
//        Map<String, Object> tempMapping = new HashMap<>();
//        tempMapping.put("name", "temperature");
//        tempMapping.put("scale", 0.1);
//
//        Map<String, Object> registerMapping = new HashMap<>();
//        registerMapping.put("0", tempMapping);
//
//        readerConfig.put("registerMapping", registerMapping);
//
//        ModbusReaderNode reader = new ModbusReaderNode("reader-node", readerConfig);
//
//        RuleNode rule = new RuleNode("rule-node", "temperature > 30.0");
//
//        Map<String, Object> writerConfig = new HashMap<>();
//        writerConfig.put("host", "localhost");
//        writerConfig.put("port", 5020);
//        writerConfig.put("slaveId", 1);
//        writerConfig.put("registerAddress", 1);
//        writerConfig.put("valueField", "temperature");
//        writerConfig.put("scale", 10.0);
//
//        ModbusWriterNode writer = new ModbusWriterNode("writer-node", writerConfig);
//
//        LogNode logger = new LogNode("log-node");
//
//        Flow flow = new Flow("scenario2");
//        flow.addNode(timer)
//                .addNode(reader)
//                .addNode(rule)
//                .addNode(writer)
//                .addNode(logger)
//                .connect("timer-node", "out", "reader-node", "trigger")
//                .connect("reader-node", "out", "rule-node", "in")
//                .connect("rule-node", "match", "writer-node", "in")
//                .connect("rule-node", "mismatch", "log-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow(flow.getId());
//
//        List<Thread> workers = new ArrayList<>();
//        for(Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//
//            if      (conn.getTarget() == reader.getInputPort("trigger")) targetNode = reader;
//            else if (conn.getTarget() == rule.getInputPort("in"))        targetNode = rule;
//            else if (conn.getTarget() == writer.getInputPort("in"))      targetNode = writer;
//            else if (conn.getTarget() == logger.getInputPort("in"))      targetNode = logger;
//
//            if (targetNode != null) {
//                Thread w = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                w.start();
//                workers.add(w);
//            }
//        }
//
//        log.info("초기 제어 레지스터[1] = {}", simulator.getRegister(1));
//        Thread.sleep(10000);
//        log.info("최종 제어 레지스터[1] = {}", simulator.getRegister(1));
//
//        engine.shutdown();
//        simulator.stop();
//        workers.forEach(Thread::interrupt);





        // 시나리오 3: MQTT → Rule → MODBUS (크로스 프로토콜)
        // MQTT로 센서 데이터 수신
        // Rule 평가
        // MODBUS 장비에 제어 명령 전송

        // 임계값 초과 (match → MODBUS 레지스터에 350 기록)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 35.0}'

        // 임계값 이하 (mismatch → log)
        // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t "sensor/temp" -m '{"temperature": 25.0}'
//        System.out.println("=== FBP Engine step 5-1 (5.3절 시나리오 3) ===");
//
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 0);
//        simulator.start();
//
//        Map<String, Object> subConfig = new HashMap<>();
//        subConfig.put("brokerUrl", "tcp://localhost:1883");
//        subConfig.put("clientId", "scenario3-subscriber");
//        subConfig.put("topic", "sensor/temp");
//        subConfig.put("qos", 1);
//
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);
//
//        RuleNode rule = new RuleNode("rule-node", "temperature > 30.0");
//
//        Map<String, Object> writerConfig = new HashMap<>();
//        writerConfig.put("host", "localhost");
//        writerConfig.put("port", 5020);
//        writerConfig.put("slaveId", 1);
//        writerConfig.put("registerAddress", 0);
//        writerConfig.put("valueField", "temperature");
//        writerConfig.put("scale", 10.0);
//
//        ModbusWriterNode writer = new ModbusWriterNode("writer-node", writerConfig);
//
//        LogNode logger = new LogNode("log-node");
//
//        Flow flow = new Flow("scenario3");
//        flow.addNode(subscriber)
//                .addNode(rule)
//                .addNode(writer)
//                .addNode(logger)
//                .connect("sub-node", "out", "rule-node", "in")
//                .connect("rule-node", "match", "writer-node", "in")
//                .connect("rule-node", "mismatch", "log-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow(flow.getId());
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//
//            Node targetNode = null;
//
//            if(conn.getTarget() == rule.getInputPort("in")) {
//                targetNode = rule;
//            } else if(conn.getTarget() == writer.getInputPort("in")) {
//                targetNode = writer;
//            } else if(conn.getTarget() == logger.getInputPort("in")) {
//                targetNode = logger;
//            }
//
//            if(Objects.nonNull(targetNode)) {
//                Thread worker = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                worker.start();
//                workers.add(worker);
//            }
//        }
//
//        log.info("초기 모드버스 레지스터[0] = {}", simulator.getRegister(0));
//         // docker exec -it iot-mosquitto mosquitto_pub -h localhost -t sensor/temp -m '{{\"temperature\": 35.0}}'
//
//        Thread.sleep(30000);
//
//        log.info("최종 모드버스 레지스터[0] = {}", simulator.getRegister(0));
//
//        engine.shutdown();
//        simulator.stop();
//        workers.forEach(Thread::interrupt);





        // 과제 5-2: 5.4절의 에러 시뮬레이션을 최소 3가지 이상 수행하라. 각 에러 상황에서의 엔진 동작을 기록하고, 개선이 필요한 부분을 정리하라.
//        System.out.println("=== FBP Engine step 5-2 (에러 시뮬레이션 1: MQTT Broker 연결 끊김 ===");
//
//        Map<String, Object> subConfig = new HashMap<>();
//        subConfig.put("brokerUrl", "tcp://localhost:1883");
//        subConfig.put("clientId", "error-test-sub");
//        subConfig.put("topic", "sensor/temp");
//        subConfig.put("qos", 1);
//
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);
//
//        PrintNode printer = new PrintNode("print-node");
//
//        Flow flow = new Flow("errorFlow1");
//        flow.addNode(subscriber)
//                .addNode(printer)
//                .connect("sub-node", "out", "print-node", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow(flow.getId());
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            if (conn.getTarget() == printer.getInputPort("in")) {
//                Thread w = createWorker(conn, printer, "Worker-print");
//                w.start();
//                workers.add(w);
//            }
//        }
//
//        log.info("정상 메시지 발행 후 브로커 중지 -> 재시작 순서로 테스트");
//        log.info("1. mosquitto_pub -h localhost -t sensor/temp -m '{{\"temperature\": 25.0}}'");
//        log.info("2. docker stop iot-mosquitto");
//        log.info("3. docker start iot-mosquitto");
//        log.info("4. mosquitto_pub -h localhost -t sensor/temp -m '{{\"temperature\": 30.0}}'");
//
//        Thread.sleep(60000);
//
//        engine.shutdown();
//        workers.forEach(Thread::interrupt);






//        System.out.println("=== FBP Engine step 5-2 (에러 시뮬레이션 2: MODBUS 장비 응답 없음 ===");
//
//        ModbusTcpSimulator simulator = new ModbusTcpSimulator(5020, 10);
//        simulator.setRegister(0, 250);
//        simulator.start();
//
//        TimerNode timer = new TimerNode("timer-node", 1000);
//
//        Map<String, Object> readerConfig = new HashMap<>();
//        readerConfig.put("host", "localhost");
//        readerConfig.put("port", 5020);
//        readerConfig.put("slaveId", 1);
//        readerConfig.put("startAddress", 0);
//        readerConfig.put("count", 1);
//        ModbusReaderNode reader = new ModbusReaderNode("reader-node", readerConfig);
//
//        PrintNode printer  = new PrintNode("print-node");
//        CollectorNode errorCollector = new CollectorNode("error-collector");
//
//        Flow flow = new Flow("errorFlow2");
//        flow.addNode(timer).addNode(reader).addNode(printer).addNode(errorCollector)
//                .connect("timer-node",  "out",   "reader-node",     "trigger")
//                .connect("reader-node", "out",   "print-node",      "in")
//                .connect("reader-node", "error", "error-collector", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("errorFlow2");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            if      (conn.getTarget() == reader.getInputPort("trigger"))       targetNode = reader;
//            else if (conn.getTarget() == printer.getInputPort("in"))           targetNode = printer;
//            else if (conn.getTarget() == errorCollector.getInputPort("in"))    targetNode = errorCollector;
//
//            if (targetNode != null) {
//                Thread w = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                w.start();
//                workers.add(w);
//            }
//        }
//
//        log.info("3초 후 시뮬레이터 중지 → error 포트 동작 확인");
//        Thread.sleep(3000);
//
//        simulator.stop(); // 시뮬레이터 중지
//        log.info("시뮬레이터 중지됨");
//
//        Thread.sleep(10000);
//
//        log.info("error 포트 수신 메시지 수: {}", errorCollector.getCollected().size()); // 9개 떴음
//        engine.shutdown();
//        workers.forEach(Thread::interrupt);







//        System.out.println("=== FBP Engine step 5-2 (에러 시뮬레이션 3: 높은 메시지 빈도 ===");
//
//        Map<String, Object> subConfig = new HashMap<>();
//        subConfig.put("brokerUrl", "tcp://localhost:1883");
//        subConfig.put("clientId", "stress-subscriber");
//        subConfig.put("topic", "sensor/stress");
//        subConfig.put("qos", 1);
//        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);
//
//        RuleNode rule = new RuleNode("rule-node", "value > 30.0");
//        CollectorNode matchCollector = new CollectorNode("match-collector");
//        CollectorNode mismatchCollector = new CollectorNode("mismatch-collector");
//
//        Flow flow = new Flow("errorFlow4");
//        flow.addNode(subscriber).addNode(rule)
//                .addNode(matchCollector).addNode(mismatchCollector)
//                .connect("sub-node",  "out",      "rule-node",          "in")
//                .connect("rule-node", "match",    "match-collector",    "in")
//                .connect("rule-node", "mismatch", "mismatch-collector", "in");
//
//        FlowEngine engine = new FlowEngine();
//        engine.register(flow);
//        engine.startFlow("errorFlow4");
//
//        List<Thread> workers = new ArrayList<>();
//        for (Connection conn : flow.getConnections()) {
//            Node targetNode = null;
//            if      (conn.getTarget() == rule.getInputPort("in"))             targetNode = rule;
//            else if (conn.getTarget() == matchCollector.getInputPort("in"))   targetNode = matchCollector;
//            else if (conn.getTarget() == mismatchCollector.getInputPort("in"))targetNode = mismatchCollector;
//
//            if (targetNode != null) {
//                Thread w = createWorker(conn, targetNode, "Worker-" + targetNode.getId());
//                w.start();
//                workers.add(w);
//            }
//        }
//
//        // 100개 발행
//        log.info("100개 메시지 발행 시작");
//        long start = System.currentTimeMillis();
//
//        MqttClient stressPublisher = new MqttClient("tcp://localhost:1883", "stress-publisher", new MemoryPersistence());
//        MqttConnectionOptions opts = new MqttConnectionOptions();
//        opts.setCleanStart(true);
//        stressPublisher.connect(opts);
//
//        for (int i = 0; i < 100; i++) {
//            double value = (i % 2 == 0) ? 35.0 : 25.0; // match/mismatch 번갈아서
//            MqttMessage msg = new MqttMessage(("{\"value\": " + value + "}").getBytes());
//            msg.setQos(1);
//            stressPublisher.publish("sensor/stress", msg);
//        }
//
//        stressPublisher.disconnect();
//        stressPublisher.close();
//        log.info("발행 완료, 처리 대기 중...");
//
//        Thread.sleep(5000);
//
//        long elapsed = System.currentTimeMillis() - start;
//        int total = matchCollector.getCollected().size() + mismatchCollector.getCollected().size();
//
//        log.info("발행: 100개 / 수신: {}개 / 유실: {}개", total, 100 - total);
//        log.info("match: {}개 / mismatch: {}개", matchCollector.getCollected().size(), mismatchCollector.getCollected().size());
//        log.info("총 소요시간: {}ms", elapsed);
//
//        // <결과>
//        // 발행: 100개 / 수신: 100개 / 유실: 0개
//        // match: 50개 / mismatch: 50개
//        // 총 소요시간: 5665ms
//
//        engine.shutdown();
//        workers.forEach(Thread::interrupt);




        // 과제 5-3: 5.5절의 성능 측정을 수행하라. 초당 100건, 500건, 1000건의 메시지를 처리할 때 각각의 throughput과 latency를 측정한다.
        // 5.5 성능 측정
        // 측정 항목:
        // 초당 처리 메시지 수 (throughput)
        // 메시지 처리 지연 시간 (latency) — 수신부터 최종 출력까지
        // 메모리 사용량
        // Connection 큐 적체량
        System.out.println("=== FBP Engine step 5-3 ===");

        int[] targets = {100, 500, 1000};

        for(int target : targets) {
            runPerformanceTest(target);
            Thread.sleep(2000); // 테스트 간 간격
        }
    }

    private static Thread createWorker(Connection conn, Node node, String name) {
        return new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                Message msg = conn.poll();
                if (Objects.nonNull(msg)) {
                    node.process(msg);
                }
            }
        }, name);
    }

    // 과제 5-3 5.5절의 성능 측정 수행을 위한 헬퍼
    private static void runPerformanceTest(int messageCount) throws Exception {
        log.info("=== 성능 측정: {}건 ===", messageCount);

        // 레이턴시 측정용 - 메시지에 발행 시각 심어서 수신 시각과 비교
        List<Long> latencies = new CopyOnWriteArrayList<>();

        Map<String, Object> subConfig = new HashMap<>();
        subConfig.put("brokerUrl", "tcp://localhost:1883");
        subConfig.put("clientId", "perf-subscriber-" + messageCount);
        subConfig.put("topic", "perf/test");
        subConfig.put("qos", 1);
        MqttSubscriberNode subscriber = new MqttSubscriberNode("sub-node", subConfig);

        // 수신 시각 - 발행 시각 = latency
        RuleNode rule = new RuleNode("rule-node", msg -> {
            long sentAt = ((Number) msg.get("sentAt")).longValue();
            latencies.add(System.currentTimeMillis() - sentAt);
            return true;
        });

        CollectorNode collector = new CollectorNode("collector");

        Flow flow = new Flow("perfFlow-" + messageCount);
        flow.addNode(subscriber).addNode(rule).addNode(collector)
                .connect("sub-node",  "out",   "rule-node", "in")
                .connect("rule-node", "match", "collector", "in");

        FlowEngine engine = new FlowEngine();
        engine.register(flow);
        engine.startFlow("perfFlow-" + messageCount);

        List<Thread> workers = new ArrayList<>();
        for (Connection conn : flow.getConnections()) {
            Node targetNode = null;
            if      (conn.getTarget() == rule.getInputPort("in"))      targetNode = rule;
            else if (conn.getTarget() == collector.getInputPort("in")) targetNode = collector;

            if (targetNode != null) {
                final Node finalNode = targetNode;
                Thread w = new Thread(() -> {
                    while (!Thread.currentThread().isInterrupted()) {
                        Message msg = conn.poll();
                        if (msg != null) finalNode.process(msg);
                    }
                }, "Worker-" + finalNode.getId());
                w.setDaemon(true);
                w.start();
                workers.add(w);
            }
        }

        Thread.sleep(500); // 연결 안정화

        // 발행
        MqttClient publisher = new MqttClient(
                "tcp://localhost:1883",
                "perf-publisher-" + messageCount,
                new MemoryPersistence()
        );
        MqttConnectionOptions opts = new MqttConnectionOptions();
        opts.setCleanStart(true);
        publisher.connect(opts);

        long start = System.currentTimeMillis();

        for (int i = 0; i < messageCount; i++) {
            String payload = "{\"value\": 35.0, \"sentAt\": " + System.currentTimeMillis() + "}";
            MqttMessage msg = new MqttMessage(payload.getBytes());
            msg.setQos(1);
            publisher.publish("perf/test", msg);
        }

        publisher.disconnect();
        publisher.close();

        // 처리 완료 대기
        long timeout = System.currentTimeMillis() + 10000;
        while (collector.getCollected().size() < messageCount
                && System.currentTimeMillis() < timeout) {
            Thread.sleep(100);
        }

        long elapsed = System.currentTimeMillis() - start;
        int received = collector.getCollected().size();
        double throughput = received / (elapsed / 1000.0);
        double avgLatency = latencies.stream().mapToLong(l -> l).average().orElse(0);
        long maxLatency   = latencies.stream().mapToLong(l -> l).max().orElse(0);
        long minLatency   = latencies.stream().mapToLong(l -> l).min().orElse(0);

        log.info("[ {}건 결과 ]", messageCount);
        log.info("  발행: {}건 / 수신: {}건 / 유실: {}건", messageCount, received, messageCount - received);
        log.info("  Throughput : {:.2f} msg/s", throughput);
        log.info("  Latency 평균: {}ms / 최소: {}ms / 최대: {}ms", (long)avgLatency, minLatency, maxLatency);
        log.info("  총 소요시간: {}ms", elapsed);

        engine.shutdown();
        workers.forEach(Thread::interrupt);
    }
}