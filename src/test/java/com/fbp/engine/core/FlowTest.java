package com.fbp.engine.core;

import com.fbp.engine.node.LogNode;
import com.fbp.engine.node.PrintNode;
import com.fbp.engine.node.TimerNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class FlowTest {

    private Flow flow;
    private TimerNode timer;
    private PrintNode printer;

    @BeforeEach
    void setUp() {
        this.flow = new Flow("test-flow");
        this.timer = new TimerNode("timer", 1000); // 1초
        this.printer = new PrintNode("printer");
    }

    @Test
    @DisplayName("노드 등록")
    void registerNodeTest() {

        this.flow.addNode(this.timer);
        assertThat(this.flow.getNodes()).contains(this.timer);
    }

    @Test
    @DisplayName("메서드 체이닝")
    void methodChainingTest() {

        assertDoesNotThrow(() -> {
            this.flow.addNode(this.timer)
                    .addNode(this.printer)
                    .connect("timer", "out", "printer", "in");
        });
    }

    @Test
    @DisplayName("정상 연결")
    void connectSuccessTest() {

        this.flow.addNode(this.timer).addNode(this.printer);

        int initialSize = this.flow.getConnections().size();

        this.flow.connect("timer", "out", "printer", "in");

        assertThat(this.flow.getConnections()).hasSize(initialSize + 1);
    }

    @Test
    @DisplayName("존재하지 않는 소스 노드 ID")
    void invalidSourceNodeIdTest() {

        this.flow.addNode(this.printer);

        assertThatThrownBy(() -> this.flow.connect("wrongId", "out", "printer", "in"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("소스 노드를 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("존재하지 않는 대상 노드 ID")
    void invalidTargetNodeIdTest() {

        this.flow.addNode(this.timer);

        assertThatThrownBy(() -> this.flow.connect("timer", "out", "wrongId", "in"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("대상 노드를 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("존재하지 않는 소스 포트")
    void invalidSourcePortTest() {

        this.flow.addNode(this.timer).addNode(this.printer);

        assertThatThrownBy(() -> this.flow.connect("timer", "wrongPort", "printer", "in"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("출력 포트가 없습니다");
    }

    @Test
    @DisplayName("존재하지 않는 대상 포트")
    void invalidTargetPortTest() {

        this.flow.addNode(this.timer).addNode(this.printer);

        assertThatThrownBy(() -> this.flow.connect("timer", "out", "printer", "wrongPort"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("입력 포트가 없습니다");
    }

    @Test
    @DisplayName("validate - 빈 Flow")
    void validateEmptyFlowTest() {

        List<String> errors = this.flow.validate();

        assertThat(errors).anyMatch(msg -> msg.contains("등록된 노드가 0개입니다"));
    }

    @Test
    @DisplayName("validate - 정상 Flow")
    void validateNormalFlowTest() {

        this.flow.addNode(this.timer).addNode(this.printer).connect("timer", "out", "printer", "in");

        assertThat(this.flow.validate()).isEmpty(); // 유효한 Flow의 validate()가 빈 리스트 반환
    }

    @Test
    @DisplayName("initialize - 전체 호출")
    void initializeTest() {

        this.flow.addNode(this.timer).addNode(this.printer);

        // TimerNode는 initialize 호출하면 내부 스케줄러 시작하므로, 예외없이 실행되는지로 간접 확인
        assertThatCode(() -> this.flow.initialize()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("shutdown - 전체 호출")
    void shutdownTest() {

        this.flow.addNode(this.timer).addNode(this.printer);

        this.flow.initialize();

        assertThatCode(() -> this.flow.shutdown()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("순환 참조 탐지")
    void cycleDetectionTest() {

        // 순환 연결이 있는 Flow의 validate()가 에러 메시지 포함

        // A -> B -> A 구조 생성
        LogNode loggerA = new LogNode("nodeA");
        LogNode loggerB = new LogNode("nodeB");

        this.flow.addNode(loggerA)
                .addNode(loggerB)
                .connect("nodeA", "out", "nodeB", "in")
                .connect("nodeB", "out", "nodeA", "in");

        List<String> errors = this.flow.validate();

        assertThat(errors).anyMatch(msg -> msg.contains("순환 참조 탐지되었습니다"));
    }
}