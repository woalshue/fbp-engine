package com.fbp.engine.parser;

import lombok.Getter;

@Getter
public class TransportDefinition {

    private final String type; // "mqtt" 또는 "local"
    private final String broker; // MQTT 브로커 URL
    private final int qos; // QoS 레벨

    public TransportDefinition(String type, String broker, int qos) {
        this.type = type;
        this.broker = broker;
        this.qos = qos;
    }
}
