package com.fbp.engine.core;

import com.fbp.engine.message.Message;

public interface Node {

    String getId();

    void process(Message message);

    void processWithException(Message message) throws Exception;

    void initialize();

    void shutdown();
}
