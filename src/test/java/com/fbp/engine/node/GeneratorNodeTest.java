package com.fbp.engine.node;

import com.fbp.engine.core.Connection;
import com.fbp.engine.core.InputPort;
import com.fbp.engine.message.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GeneratorNodeTest {

    private GeneratorNode generatorNode;
    private Connection connection;
    private List<Message> deliveredMessages; // 메시지 수신 저장소

    @BeforeEach
    void setUp() {
        this.generatorNode = new GeneratorNode("test-genNode");
        this.connection = new Connection("test-conn");

        this.deliveredMessages = new ArrayList<>();

        InputPort mockPort = new InputPort() {
            @Override
            public String getName() {
                return "mock-in";
            }

            @Override
            public void receive(Message message) {
                deliveredMessages.add(message);
            }
        };

        // generator -> connection -> mockPort
        this.connection.setTarget(mockPort);
        this.generatorNode.getOutputPort().connect(this.connection);
    }

    @Test
    @DisplayName("generate 메시지 생성")
    void generateTest() {
        // generate("key", "value") 호출 시 OutputPort로 메시지가 전달됨
        this.generatorNode.generate("temperature", 25.5);

        // 메시지가 출력포트를 거쳐 커넥션에 한 개 쌓여야 함
        assertEquals(1, this.deliveredMessages.size());
    }

    @Test
    @DisplayName("메시지 내용 확인")
    void checkMessageTest() {
        // 전달된 메시지의 페이로드에 지정한 key-value가 포함됨
        String key = "temperature";
        double value = 25.5;

        this.generatorNode.generate(key, value);

        // 메시지가 1개 전달돼야 함
        assertEquals(1, this.deliveredMessages.size());

        Message sentMessage = this.deliveredMessages.getFirst();
        assertEquals(value, sentMessage.get(key)); // 전달된 메시지의 값과 생성한 값 일치해야 함
    }

    @Test
    @DisplayName("OutputPort 조회")
    void getOutputPortTest() {
        assertNotNull(this.generatorNode.getOutputPort());
    }

    @Test
    @DisplayName("다수 generate 호출")
    void multipleGenerateCallTest() {
        // 3번 호출하면 3개의 메시지가 순서대로 전달됨
        this.generatorNode.generate("seq", 1);
        this.generatorNode.generate("seq", 2);
        this.generatorNode.generate("seq", 3);

        // 총 3개의 메시지가 전달돼야 함
        assertEquals(3, this.deliveredMessages.size());

        // 순서 검증
        assertEquals(1, (Integer) this.deliveredMessages.getFirst().get("seq"));
        assertEquals(2, (Integer) this.deliveredMessages.get(1).get("seq"));
        assertEquals(3, (Integer) this.deliveredMessages.get(2).get("seq"));
    }
}
