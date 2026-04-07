package com.fbp.engine.runner;

import com.fbp.engine.core.Connection;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.FilterNode;
import com.fbp.engine.node.GeneratorNode;
import com.fbp.engine.node.PrintNode;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

// main 메서드에서 Message를 생성하고, PrintNode로 처리하는 코드를 작성하여 동작을 확인
public class Main {

    // 모든 스레드가 공유하는 종료 플래그 (4-5에서 사용)
    private static volatile boolean running = true;

    public static void main(String[] args) throws InterruptedException {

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




        System.out.println("=== FBP Engine step 4-6 ===");

        // 노드 초기화
        GeneratorNode generator = new GeneratorNode("gen");
        FilterNode filter = new FilterNode("filter", "value", 50.0); // "value" 키의 값이 50.0 이상인 메시지만 통과시키는 필터
        PrintNode printer = new PrintNode("print");

        // 커넥션 초기화
        Connection conn1 = new Connection("conn-1", 10);
        Connection conn2 = new Connection("conn-2", 10);

        generator.getOutputPort().connect(conn1);
        filter.getOutputPort().connect(conn2);
        // 각 노드의 스레드 루프에서 conn.poll() 호출할 것이므로 Connection의 target 설정은 여기서 필수는 아님

        // 생산자 (0.5초 간격으로 랜덤 숫자 10개 생성)
        Thread generatorThread = new Thread(() -> {
            for(int i = 0; i < 10; i++) {
                double randomValue = Math.random() * 100; // 0 ~ 100 사이

                generator.generate("value", randomValue);
                System.out.println("[Generator] 생산완료 (" + i + ") | 현재 버퍼 크기: " + conn1.getBufferSize());

                try {
                    Thread.sleep(100); // 0.1초 간격
                } catch (InterruptedException e) {
                    break;
                }
            }

            System.out.println("Generator 총 생산 완료");
        }, "Generator-Thread");

        // 필터 (conn1에서 꺼내서 검사 후 conn2로 전달)
        Thread filterThread = new Thread(() -> {
            while(running) {
                Message message = conn1.poll(); // 데이터 올 때까지 대기

                if(Objects.nonNull(message)) {
                    try {
                        Thread.sleep(1000); // 1초 간격
                    } catch (InterruptedException e) {
                        break;
                    }

                    System.out.println("[Filter] 검사 중: " + message.getPayload());
                    filter.process(message); // 조건 맞으면 내부에서 conn2.deliver() 호출
                }
            }

            System.out.println("Filter 스레드 종료");
        }, "Filter-Thread");

        // 소비자 (conn2에서 꺼내서 출력)
        Thread printerThread = new Thread(() -> {
            while(running) {
                Message message = conn2.poll(); // 데이터 올 떄까지 대기

                if(Objects.nonNull(message)) {
                    try {
                        Thread.sleep(1000); // 1초 간격
                    } catch (InterruptedException e) {
                        break;
                    }

                    printer.process(message);
                }
            }

            System.out.println("Printer 스레드 종료");
        }, "Printer-Thread");

        generatorThread.start();
        filterThread.start();
        printerThread.start();

        Thread.sleep(15000); // 관찰 위해 15초 대기
        running = false;

        // Blocking 상태(poll)에 있는 스레드들 깨워서 종료시킴
        generatorThread.interrupt();
        filterThread.interrupt();
        printerThread.interrupt();
    }
}
