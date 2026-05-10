package com.fbp.engine.parser;

import java.io.InputStream;

// 플로우 정의 파싱 인터페이스
public interface FlowParser {

    FlowDefinition parse(InputStream input);

    FlowDefinition parse(String json);
}