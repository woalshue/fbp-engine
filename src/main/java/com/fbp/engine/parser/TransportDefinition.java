package com.fbp.engine.parser;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
public class TransportDefinition {

    private final String type; // "mqtt" 또는 "local"
    private final String broker; // MQTT 브로커 URL
    private final int qos; // QoS 레벨

    @JsonCreator
    public TransportDefinition(@JsonProperty("type") String type,
                               @JsonProperty("broker") String broker,
                               @JsonProperty("qos") int qos) {
        this.type = type;
        this.broker = broker;
        this.qos = qos;
    }
}