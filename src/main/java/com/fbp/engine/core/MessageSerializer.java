package com.fbp.engine.core;

import com.fbp.engine.message.Message;

public interface MessageSerializer {

    byte[] serialize(Message message);

    Message deserialize(byte[] bytes);
}
