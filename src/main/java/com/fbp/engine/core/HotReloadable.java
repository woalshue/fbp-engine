package com.fbp.engine.core;

import java.util.Map;

// 노드 설정 변경 -> hot-reload 판단 방식
public interface HotReloadable {

    // 노드 설정을 런타임에 변경함
    // config : 새 설정
    // true 리턴하면 hot-reload 성공, false면 stop/replace/start 필요
    boolean updateConfig(Map<String, Object> config);
}
