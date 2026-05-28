package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;

public class HealthCheckerNode extends AbstractNode {

    private final long startTime = System.currentTimeMillis();

    public HealthCheckerNode(String id) {
        super(id);
        addInputPort("in");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {
        Map<String, Object> payload = new HashMap<>(message.getPayload());
        payload.put("status", "ok");
        payload.put("uptimeMs", System.currentTimeMillis() - this.startTime);
        payload.put("timestamp", System.currentTimeMillis());
        send("out", new Message(payload));
    }
}