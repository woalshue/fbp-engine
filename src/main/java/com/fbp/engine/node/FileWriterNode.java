package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.Objects;

// 종단 노드 - OutputPort 없음
// 파일 IO 자원을 생명주기(initialize, shutdown)로 관리하는 예시
public class FileWriterNode extends AbstractNode {

    private final String filePath;
    private BufferedWriter writer;

    public FileWriterNode(String id, String filePath) {
        super(id);
        this.filePath = filePath;

        addInputPort("in");
    }

    @Override
    public void initialize() {
        super.initialize();

        try {
            // 파일 열기 (append 모드)
            this.writer = new BufferedWriter(new FileWriter(this.filePath, true));
        } catch (IOException e) {
            throw new RuntimeException(String.format("[%s] 파일 초기화 실패: %s", getId(), filePath), e);
        }
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("파라미터로 전달된 message가 null입니다.");
        }

        try {
            if(Objects.nonNull(this.writer)) {
                // 메시지 -> 문자열 변환해서 기록
                this.writer.write(message.toString());
                this.writer.newLine(); // 줄바꿈
                this.writer.flush(); // 버퍼 비워서 즉시 파일에 반영
            }
        } catch (IOException e) {
            throw new RuntimeException(String.format("[%s] 파일 쓰기 오류: %s%n", getId(), e.getMessage()));
        }
    }

    @Override
    public void shutdown() {
        try {
            if(Objects.nonNull(this.writer)) {
                this.writer.close();
            }
        } catch (IOException e) {
            throw new RuntimeException(String.format("[%s] 파일 스트림 닫기 오류: %s%n", getId(), e.getMessage()));
        } finally {
            super.shutdown();
        }
    }
}
