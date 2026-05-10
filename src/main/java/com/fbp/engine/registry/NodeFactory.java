package com.fbp.engine.registry;

import com.fbp.engine.core.Node;

import java.util.Map;

// 노드 생성 함수형 인터페이스
@FunctionalInterface
public interface NodeFactory {

    // 정상 생성 -> config를 받아서 노드 인스턴스 리턴
    // 잘못된 config -> 필수 설정이 누락된 config 전달 시 예외
    // 람다 구현 -> 함수형 인터페이스로 람다 기반 팩토리 등록 가능
    Node create(Map<String, Object> config);
}

/*
NodeFactory를 Function<Map, Node>로 쓸지 별도 인터페이스로 쓸지
    별도 함수형 인터페이스 쓰는 걸로.
    Function<Map, Node>는 타입 정보가 불명확하고, Function<Map<String, Object>, Node>는 너무 길이서 가독성 떨어짐
    별도 인터페이스로 만들면 의미 명확하고 람다도 그대로 쓸 수 있음
 */