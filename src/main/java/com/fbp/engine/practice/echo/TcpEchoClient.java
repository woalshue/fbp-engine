package com.fbp.engine.practice.echo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

// 과제 1-1
// TCP 에코 서버와 클라이언트를 작성하라. 서버는 수신한 메시지를 그대로 돌려보내고, 클라이언트는 "Hello FBP"를 전송한 후 응답을 출력한다.
public class TcpEchoClient {

    public static void main(String[] args) {

        String host = "localhost";

        int port = 8888;

        try (Socket socket = new Socket(host, port);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        ) {

            System.out.println("[클라이언트] 서버 연결 성공 (" + host + ":" + port + ")");

            String message = "Hello FBP";

            System.out.println("[클라이언트] 메시지 전송: " + message);

            out.println(message); // 서버로 전송

            String response = in.readLine(); // 서버로부터 에코 응답 수신

            System.out.println("[클라이언트] 서버 응답 수신: " + response);
        } catch (IOException e) {
            System.out.println("[클라이언트] 서버 연결 실패: " + e.getMessage());
        }
    }
}
