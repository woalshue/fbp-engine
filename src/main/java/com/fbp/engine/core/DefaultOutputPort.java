package com.fbp.engine.core;

import com.fbp.engine.message.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class DefaultOutputPort implements OutputPort {

    private final String name;
    private final List<Connection> connectionList;

    public DefaultOutputPort(String name) {
        this.name = name;
        this.connectionList = new ArrayList<>();
    }

    @Override
    public String getName() {
        return this.name;
    }

    // 리스트에 추가
    @Override
    public void connect(Connection connection) {

        if(Objects.isNull(connection)) {
            throw new IllegalArgumentException();
        }

        this.connectionList.add(connection);
    }

    // 모든 Connection의 deliver() 호출
    @Override
    public void send(Message message) {

        for(Connection connection : this.connectionList) {
            connection.deliver(message);
        }
    }
}
