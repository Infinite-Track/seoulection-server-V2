package com.seoulection.productevent.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 좋아요·행동 로그 요청의 {@code source} 파싱. 프론트가 소문자로 보내는 값이 그대로 읽혀야 한다.
 */
class ProductEventSourceTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    @DisplayName("★ 프론트가 보내는 소문자 값을 읽는다 — 이게 깨지면 큐레이션 화면의 하트가 400 으로 실패한다")
    void readsLowerCaseValuesFromTheFrontend() {
        assertThat(read("\"recommendation\"")).isEqualTo(ProductEventSource.RECOMMENDATION);
        assertThat(read("\"liked_products\"")).isEqualTo(ProductEventSource.LIKED_PRODUCTS);
        assertThat(read("\"RECOMMENDATION\"")).isEqualTo(ProductEventSource.RECOMMENDATION);
        assertThat(read("\" Category \"")).isEqualTo(ProductEventSource.CATEGORY);
    }

    @Test
    @DisplayName("값이 없으면 null 이다 — 호출자가 기본 출처를 정한다")
    void missingValueIsNull() {
        assertThat(read("null")).isNull();
        assertThat(read("\"\"")).isNull();
        assertThat(read("\"   \"")).isNull();
    }

    @Test
    @DisplayName("🔴 모르는 값은 조용히 null 이 되지 않는다 — 오타가 '출처 없음'으로 저장되면 행동 로그가 말없이 비어 간다")
    void unknownValueIsRejected() {
        assertThatThrownBy(() -> read("\"not_a_source\""))
                .hasMessageContaining("not_a_source");
    }

    private ProductEventSource read(String json) {
        return mapper.readValue(json, ProductEventSource.class);
    }
}
