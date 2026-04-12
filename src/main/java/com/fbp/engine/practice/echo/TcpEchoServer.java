package com.fbp.engine.practice.echo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Objects;

// 과제 1-1
// TCP 에코 서버와 클라이언트를 작성하라. 서버는 수신한 메시지를 그대로 돌려보내고, 클라이언트는 "Hello FBP"를 전송한 후 응답을 출력한다.
public class TcpEchoServer {

    public static void main(String[] args) {

        int port = 8888;

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("[서버] Echo 서버 시작 (포트: " + port + ")");

            while(true) {

                // 클라이언트 접속 대기 (블로킹)
                try (Socket clientSocket = serverSocket.accept();
                     BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                     PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true); // 오토플러쉬 true
                ) {
                    System.out.println("[서버] 클라이언트 연결됨: " + clientSocket.getInetAddress());

                    String inputLine;

                    while(Objects.nonNull(inputLine = in.readLine())) {
                        System.out.println("[서버] 수신 데이터: " + inputLine);

                        // 에코니까 받은 메시지 그대로 다시 보냄
                        out.println(inputLine);
                    }
                } catch (IOException e) {
                    System.out.println("[서버] 클라이언트 통신 오류: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.out.println("[서버] 서버 소켓 오류: " + e.getMessage());
        }
    }
}
