package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Slf4j
public abstract class AbstractNode implements Node {

    private final String id;
    protected Map<String, InputPort> inputPorts = new HashMap<>();
    protected Map<String, OutputPort> outputPorts = new HashMap<>();

    protected AbstractNode(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return this.id;
    }

    protected void addInputPort(String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        this.inputPorts.put(name, new DefaultInputPort(name, this));
    }

    protected void addOutputPort(String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        this.outputPorts.put(name, new DefaultOutputPort(name));
    }

    public InputPort getInputPort(String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        return this.inputPorts.get(name);
    }

    public OutputPort getOutputPort(String name) {
        if (Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        return this.outputPorts.get(name);
    }

    protected void send(String portName, Message message) {
        if (Objects.isNull(portName) || portName.isBlank() || Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        OutputPort outputPort = this.outputPorts.get(portName);

        if (Objects.isNull(outputPort)) {
            log.warn("[{}] 포트 '{}'가 존재하지 않아 메시지를 전달할 수 없습니다.", this.id, portName);
        }

        if (Objects.nonNull(outputPort)) {
            outputPort.send(message);
        }
    }

    protected abstract void onProcess(Message message);

    @Override
    public void initialize() {
        log.info("[{}] Initializing", this.id);
    }

    // 로그출력 -> onPress -> 로그출력 흐름 안 깨지도록 final
    @Override
    public final void process(Message message) {
        log.info("[{}] processing message: {}", this.id, message.getPayload());

        try {
            onProcess(message);
        } catch (Exception e) {
            log.error("[{}] 처리 중 에러 발생: {}", this.id, e.getMessage());

            OutputPort errorPort = this.outputPorts.get("error");

            if (Objects.nonNull(errorPort)) {
                Map<String, Object> errorPayload = new HashMap<>();
                errorPayload.put("nodeId", this.id);
                errorPayload.put("errorMessage", e.getMessage());
                errorPayload.put("errorType", e.getClass().getSimpleName());
                errorPayload.put("originalPayload", message.getPayload());
                errorPayload.put("timestamp", System.currentTimeMillis());
                errorPort.send(new Message(errorPayload));
            }

            throw e;
        }

        log.info("[{}] processed message.", this.id);
    }

    @Override
    public void shutdown() {
        log.info("[{}] Shutdown", this.id);
    }

    public Map<String, InputPort> getInputPorts() {
        return Collections.unmodifiableMap(this.inputPorts);
    }

    public Map<String, OutputPort> getOutputPorts() {
        return Collections.unmodifiableMap(this.outputPorts);
    }
}