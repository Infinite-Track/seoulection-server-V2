package com.seoulection.product.admin.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * 특성 정의 — "이 시스템에서 성분 특성이라고 부를 수 있는 것"의 어휘.
 *
 * <p>성분 특성 값({@code ingredient_property}, {@code product_ingredient_property})은 이 키를
 * 외래키로 참조한다. 정의를 거치게 하면 오타로 만들어진 유령 키가 생기지 않고,
 * 화면이 단위와 입력 형태(수치/텍스트)를 자동으로 안내할 수 있다.
 *
 * <p>어드민 화면이 특성 입력 칸을 그릴 때 이 목록을 읽는다 — 이 API 가 없으면 화면에
 * 입력 칸이 하나도 뜨지 않는다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/admin/v1/property-definitions")
public class AdminPropertyDefinitionController {

    private final JdbcTemplate jdbc;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    /** 화면이 입력 칸을 그리는 데 쓴다. 조회는 키를 요구하지 않는다(비밀이 아니다). */
    @GetMapping
    public List<PropertyDefinitionResponse> list() {
        return jdbc.query("select property_key, display_name_ko, value_type, value_unit, description"
                        + " from property_definition order by display_name_ko",
                (rs, n) -> new PropertyDefinitionResponse(rs.getString("property_key"),
                        rs.getString("display_name_ko"), rs.getString("value_type"),
                        rs.getString("value_unit"), rs.getString("description")));
    }

    /** 등록과 수정이 같은 입구다 — 키가 곧 식별자라 upsert 가 자연스럽다. */
    @PutMapping("/{propertyKey}")
    public PropertyDefinitionResponse upsert(@PathVariable String propertyKey,
                                             @Valid @RequestBody PropertyDefinitionRequest request,
                                             @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        jdbc.update("""
                insert into property_definition(property_key, display_name_ko, value_type, value_unit, description)
                values (?,?,?,?,?)
                on conflict (property_key) do update set display_name_ko=excluded.display_name_ko,
                    value_type=excluded.value_type, value_unit=excluded.value_unit, description=excluded.description
                """, propertyKey, request.displayNameKo().trim(), request.valueType().trim(),
                blank(request.valueUnit()), blank(request.description()));
        return list().stream().filter(d -> d.propertyKey().equals(propertyKey)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /**
     * 정의 삭제.
     *
     * <p>🔴 쓰이고 있는 키는 지우지 않는다. 그냥 지우면 값 행들이 FK 위반으로 남거나
     * 함께 사라진다 — 어느 쪽이든 "정의만 정리했는데 데이터가 사라졌다"가 된다.
     */
    @DeleteMapping("/{propertyKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String propertyKey,
                       @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        long inUse = jdbc.queryForObject("select count(*) from ingredient_property where property_key=?", Long.class, propertyKey)
                + jdbc.queryForObject("select count(*) from product_ingredient_property where property_key=?", Long.class, propertyKey);
        if (inUse > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This property is in use by " + inUse + " row(s).");
        }
        jdbc.update("delete from property_definition where property_key=?", propertyKey);
    }

    private void authorize(String actual) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(serviceKey.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private String blank(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    /** {@code valueType} 이 NUMERIC 으로 시작하면 화면이 숫자 칸을, 아니면 텍스트 칸을 그린다. */
    public record PropertyDefinitionRequest(@NotBlank String displayNameKo, @NotBlank String valueType,
                                            String valueUnit, String description) {}

    public record PropertyDefinitionResponse(String propertyKey, String displayNameKo, String valueType,
                                             String valueUnit, String description) {}
}
