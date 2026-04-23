package com.fbp.engine.plugin;

import java.util.List;

// (SPI) 플러그인이 구현하는 서비스 제공자 인터페이스
// 함수형 인터페이스 (메서드가 딱 하나)
public interface NodeProvider {

    List<NodeDescriptor> getNodeDescriptors();
}
