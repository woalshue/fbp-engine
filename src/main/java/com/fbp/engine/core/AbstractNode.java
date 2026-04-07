package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Map;
import java.util.Objects;

@Getter
public abstract class AbstractNode implements Node {

    private String id;
    private Map<String, InputPort> inputPorts;
    private Map<String, OutputPort> outputPorts;

    public void addInputPort(String name) {
        if(Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        this.inputPorts.put(name, new DefaultInputPort(name, this));
    }

    public void addOutputPort(String name) {
        if(Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        this.outputPorts.put(name, new DefaultOutputPort(name));
    }

    public InputPort getInputPort(String name) {
        if(Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        return this.inputPorts.get(name);
    }

    public OutputPort getOutputPort(String name) {
        if(Objects.isNull(name) || name.isBlank()) {
            throw new IllegalArgumentException();
        }

        return this.outputPorts.get(name);
    }

    protected void send(String portName, Message message) {
        if(Objects.isNull(portName) || portName.isBlank() || Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        OutputPort outputPort = this.outputPorts.get(portName);
        outputPort.send(message);
    }

    abstract void onProcess(Message message);

    @Override
    public void process(Message message) {

    }

    @Override
    public void initialize() {

    }

    @Override
    public void shutdown() {

    }
}
