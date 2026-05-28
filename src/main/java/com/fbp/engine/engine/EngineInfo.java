package com.fbp.engine.engine;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
@JsonIgnoreProperties(ignoreUnknown = true)
public class EngineInfo {

    private final String engineId;
    private final String host;
    private final int port;
    private final long startedAt;
    private String status; // "SELF", "ONLINE", "OFFLINE"

    @JsonCreator
    public EngineInfo(
            @JsonProperty("engine_id") String engineId,
            @JsonProperty("host") String host,
            @JsonProperty("port") int port,
            @JsonProperty("started_at") long startedAt) {
        this.engineId = engineId;
        this.host = host;
        this.port = port;
        this.startedAt = startedAt;
        this.status = "ONLINE";
    }

    public EngineInfo withStatus(String status) {
        EngineInfo copy = new EngineInfo(this.engineId, this.host, this.port, this.startedAt);
        copy.status = status;

        return copy;
    }
}