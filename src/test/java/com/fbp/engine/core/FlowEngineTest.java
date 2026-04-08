package com.fbp.engine.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;

class FlowEngineTest {

    private FlowEngine flowEngine;
    private Flow mockFlow;

    @BeforeEach
    void setUp() {
        this.flowEngine = new FlowEngine();

        // Flow 객체 행위 검증 위해 모킹
        this.mockFlow = mock(Flow.class);

        when(this.mockFlow.getId()).thenReturn("test-flow");
        when(this.mockFlow.validate()).thenReturn(List.of());
    }

    @Test
    @DisplayName("초기 상태")
    void initialStateTest() {
        assertEquals(FlowEngine.State.INITIALIZED, this.flowEngine.getState());
    }

    @Test
    @DisplayName("플로우 등록")
    void registerFlowTest() {
        this.flowEngine.register(this.mockFlow);

        assertTrue(this.flowEngine.getFlows().containsKey("test-flow"));
        assertEquals(FlowEngine.State.INITIALIZED, this.flowEngine.getState());
    }

    @Test
    @DisplayName("startFlow - 정상")
    void startFlowNormalTest() {
        this.flowEngine.register(this.mockFlow);
        this.flowEngine.startFlow("test-flow");

        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getState());
        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getFlowState("test-flow"));
        verify(this.mockFlow, times(1)).initialize();
    }

    @Test
    @DisplayName("startFlow - 없는 ID")
    void startFlowWithNotExistIdTest() {
        assertThrows(IllegalArgumentException.class, () -> {
            this.flowEngine.startFlow("notExistId");
        });
    }

    @Test
    @DisplayName("startFlow - 유효성 실패")
    void startFlowWithFailToValidateTest() {
        // 에러 강제 발생
        when(this.mockFlow.validate()).thenReturn(List.of("Missing Connection"));

        this.flowEngine.register(this.mockFlow);

        assertThrows(IllegalStateException.class, () -> {
            this.flowEngine.startFlow("test-flow");
        });
    }

    @Test
    @DisplayName("stopFlow - 정상")
    void stopFlowNormalTest() {
        this.flowEngine.register(this.mockFlow);
        this.flowEngine.startFlow("test-flow");

        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getFlowState("test-flow"));

        this.flowEngine.stopFlow("test-flow");

        assertEquals(FlowEngine.State.STOPPED, this.flowEngine.getFlowState("test-flow"));

        verify(this.mockFlow, times(1)).shutdown();
    }

    @Test
    @DisplayName("shutdown 전체")
    void shutDownAllTest() {
        this.flowEngine.register(this.mockFlow);
        this.flowEngine.startFlow("test-flow");

        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getState());

        this.flowEngine.shutdown();

        assertEquals(FlowEngine.State.STOPPED, this.flowEngine.getState());
        assertEquals(FlowEngine.State.STOPPED, this.flowEngine.getFlowState("test-flow"));
    }

    @Test
    @DisplayName("다중 플로우 독립 동작")
    void multiFlowIndependentActionTest() {
        Flow mockFlowB = mock(Flow.class);
        when(mockFlowB.getId()).thenReturn("flow-B");
        when(mockFlowB.validate()).thenReturn(List.of());

        this.flowEngine.register(this.mockFlow);
        this.flowEngine.register(mockFlowB);

        this.flowEngine.startFlow("test-flow");
        this.flowEngine.startFlow("flow-B");

        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getFlowState("test-flow"));
        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getFlowState("flow-B"));

        this.flowEngine.stopFlow("test-flow"); // 이것만 정지

        assertEquals(FlowEngine.State.STOPPED, this.flowEngine.getFlowState("test-flow"));
        assertEquals(FlowEngine.State.RUNNING, this.flowEngine.getFlowState("flow-B"));
    }

    @Test
    @DisplayName("listFlows 출력")
    void listFlowsTest() {
        // sout 출력 캡쳐 위해서
        ByteArrayOutputStream outContent = new ByteArrayOutputStream();
        System.setOut(new PrintStream(outContent));

        this.flowEngine.register(this.mockFlow);
        this.flowEngine.listFlows();

        String output = outContent.toString();

        assertTrue(output.contains("test-flow"));
        assertTrue(output.contains("INITIALIZED"));

        // 테스트 종료 후 출력 원복
        System.setOut(System.out);
    }
}