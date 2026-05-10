package com.fbp.engine.message;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MessageTest {

    private Map<String, Object> payload;
    private Message message;

    @BeforeEach
    void setUp() {

        payload = new HashMap<>();
        payload.put("temperature", 25.5);
        payload.put("unit", "Celsius");
        message = new Message(payload);
    }

    @Test
    @DisplayName("생성 시 ID 자동 할당")
    void getIdTest() {

        assertNotNull(this.message.getId());
        assertFalse(this.message.getId().toString().isEmpty());
    }

    @Test
    @DisplayName("생성 시 timestamp 자동 기록")
    void getTimestampTest() {

        assertTrue(this.message.getTimestamp() > 0);
    }

    @Test
    @DisplayName("페이로드 조회")
    void getTest() {

        assertEquals(25.5, this.message.get("temperature"));
        assertEquals("Celsius", this.message.get("unit"));
    }

    @Test
    @DisplayName("제네릭 get 타입 캐스팅")
    void genericGetTypeCastingTest() {

        // 별도의 캐스팅 코드 없이 바로 더블 타입에 대입 가능
        Double tmp = this.message.get("temperature");
        assertNotNull(tmp);
        assertEquals(25.5, tmp);
    }

    @Test
    @DisplayName("존재하지 않는 키 조회")
    void notExistKeyTest() {

        assertNull(this.message.get("없는키"));
    }

    @Test
    @DisplayName("페이로드 불변 - 외부 수정 차단")
    void payloadImmutabilityExternalModifyBlockTest() {

        assertThrows(UnsupportedOperationException.class, () -> {
            this.message.getPayload().put("external", "external");
        });
    }

    @Test
    @DisplayName("페이로드 불변 - 원본 맵 수정 무영향")
    void payloadImmutabilityOriginMapModifyNoEffectTest() {

        this.payload.put("temperature", 30.5); // 원본 맵 수정
        assertEquals(25.5, this.message.get("temperature")); // Message 내부 값은 여전히 25.5여야 함
    }

    @Test
    @DisplayName("withEntry - 새 객체 반환")
    void withEntryNewInstanceReturnTest() {

        Message newMessage = this.message.withEntry("humidity", 60);
        assertNotSame(this.message, newMessage);
    }

    @Test
    @DisplayName("withEntry - 원본 불변")
    void withEntryOriginImmutabilityTest() {

        this.message.withEntry("humidity", 60);
        assertFalse(this.message.hasKey("humidity"));
    }

    @Test
    @DisplayName("withEntry - 새 메시지에 값 존재")
    void withEntryNewMessageContainsValueTest() {

        Message newMessage = this.message.withEntry("humidity", 60);
        assertEquals(60, (Integer) newMessage.get("humidity"));
    }

    @Test
    @DisplayName("hasKey - 존재하는 키")
    void hasKeyExistKeyTest() {

        assertTrue(this.message.hasKey("temperature"));
    }

    @Test
    @DisplayName("hasKey - 없는 키")
    void hasKeyNotExistKeyTest() {

        assertFalse(this.message.hasKey("없는키"));
    }

    @Test
    @DisplayName("withoutKey - 키 제거 확인")
    void withoutKeyRemoveTest() {

        Message newMessage = this.message.withoutKey("temperature");
        assertFalse(newMessage.hasKey("temperature"));
    }

    @Test
    @DisplayName("withoutKey - 원본 불변")
    void withoutKeyOriginImmutabilityTest() {

        this.message.withoutKey("temperature");
        assertTrue(this.message.hasKey("temperature"));
    }

    @Test
    @DisplayName("toString 포맷")
    void toStringFormatTest() {

        String str = this.message.toString();
        assertNotNull(str);
        assertTrue(str.contains("temperature=25.5"));
        assertTrue(str.contains(this.message.getId().toString()));
    }
}
