package com.fbp.engine.node;

import static org.junit.jupiter.api.Assertions.*;
import com.fbp.engine.message.Message;
import com.fbp.engine.node.FileWriterNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class FileWriterNodeTest {

    private FileWriterNode fileWriter;
    private final String TEST_FILE_PATH = "test_output_log";

    @BeforeEach
    void setUp() {
        this.fileWriter = new FileWriterNode("file-writer", TEST_FILE_PATH);
    }

    @AfterEach
    void tearDown() throws IOException {
        this.fileWriter.shutdown();
        Files.deleteIfExists(Path.of(TEST_FILE_PATH)); // 셧다운 후 파일 닫혔는지 검증하고 파일 삭제
    }

    @Test
    @DisplayName("파일 생성")
    void createFileTest() {

        // initialize() 후 지정 경로에 파일이 생성되는지
        this.fileWriter.initialize();

        // 파일이 실제로 존재해야 함
        assertTrue(Files.exists(Path.of(TEST_FILE_PATH)));
    }

    @Test
    @DisplayName("내용 기록")
    void contentReportTest() throws IOException {

        // 메시지 3개를 보낸 후 shutdown(), 파일에 3줄이 기록되어 있음

        this.fileWriter.initialize();

        Message msg1 = new Message(new HashMap<>(Map.of("data", "hello")));
        Message msg2 = new Message(new HashMap<>(Map.of("data", "hello2")));
        Message msg3 = new Message(new HashMap<>(Map.of("data", "hello3")));

        this.fileWriter.process(msg1);
        this.fileWriter.process(msg2);
        this.fileWriter.process(msg3);

        this.fileWriter.shutdown(); // 검증을 위해 셧다운 (스트림 닫기)

        // 파일 읽어서 줄 수 확인
        List<String> lines = Files.readAllLines(Path.of(TEST_FILE_PATH));
        assertEquals(3, lines.size());
    }

    @Test
    @DisplayName("shutdown 후 파일 닫힘")
    void fileCloseAfterShutdownTest() {

        this.fileWriter.initialize();

        this.fileWriter.shutdown();

        Message msg = new Message(new HashMap<>(Map.of("data", "hello")));

        // 실행 -> shutdown 후 메시지 전송 시 IOException이 RuntimeException으로 감싸서 던져져야 함
        assertThrows(RuntimeException.class, () -> {
            this.fileWriter.process(msg);
        });
    }
}
