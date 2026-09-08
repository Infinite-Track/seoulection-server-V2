package com.seoulection.product.admin.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 성분 사전 관리 — 어드민 전용.
 *
 * <p><b>왜 필요한가:</b> 전성분을 저장할 때 원문을 이 사전과 대조해 {@code ingredient_id} 를 붙인다
 * ({@link AdminProductController#replaceIngredients}). 사전에 없는 성분은 연결되지 않은 채 남는데,
 * 그것을 사전에 추가할 입구가 없으면 영영 연결되지 않는다.
 *
 * <p>별칭(alias)을 같이 받는 이유: 같은 성분이 제품마다 다른 표기로 온다(WATER / Aqua).
 * 별칭을 넣어 두면 다음 제품부터 자동으로 연결된다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/admin/v1/ingredients")
public class AdminIngredientController {

    private final JdbcTemplate jdbc;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IngredientResponse create(@Valid @RequestBody IngredientRequest request,
                                     @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        // 대소문자 무시 유일성은 uq_ingredient_inci_name 이 강제한다. 먼저 확인해 409 로 돌려준다 —
        // 그대로 두면 DB 제약 위반이 500 이 되어 어드민이 "내가 뭘 잘못했는지" 알 수 없다.
        if (countByInciName(request.inciName()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ingredient already exists: " + request.inciName());
        }
        String id = UUID.randomUUID().toString();
        jdbc.update("insert into ingredient(id,inci_name,display_name_ko,family) values (?,?,?,?)",
                id, request.inciName().trim(), request.displayNameKo().trim(), request.family().trim());
        replaceAliases(id, request.aliases());
        return find(id);
    }

    /**
     * 부분 수정 — 넘어온 필드만 바꾼다.
     *
     * <p>{@code aliases} 만 예외적으로 <b>통째 교체</b>다. 부분 갱신으로 두면 "별칭을 지웠다" 를
     * 표현할 방법이 없다(빈 목록과 미지정을 구분해야 한다). null 이면 손대지 않는다.
     */
    @PatchMapping("/{ingredientId}")
    public IngredientResponse update(@PathVariable String ingredientId, @RequestBody IngredientRequest request,
                                     @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        authorize(key);
        find(ingredientId); // 없으면 404

        if (request.inciName() != null && !request.inciName().isBlank()) {
            if (jdbc.queryForObject("select count(*) from ingredient where lower(inci_name)=lower(?) and id<>?",
                    Long.class, request.inciName().trim(), ingredientId) > 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ingredient already exists: " + request.inciName());
            }
            jdbc.update("update ingredient set inci_name=?, updated_at=now() where id=?", request.inciName().trim(), ingredientId);
        }
        if (request.displayNameKo() != null && !request.displayNameKo().isBlank()) {
            jdbc.update("update ingredient set display_name_ko=?, updated_at=now() where id=?", request.displayNameKo().trim(), ingredientId);
        }
        if (request.family() != null && !request.family().isBlank()) {
            jdbc.update("update ingredient set family=?, updated_at=now() where id=?", request.family().trim(), ingredientId);
        }
        if (request.aliases() != null) {
            replaceAliases(ingredientId, request.aliases());
        }
        return find(ingredientId);
    }

    @GetMapping("/{ingredientId}")
    public IngredientResponse get(@PathVariable String ingredientId) {
        return find(ingredientId);
    }

    private void replaceAliases(String ingredientId, List<String> aliases) {
        jdbc.update("delete from ingredient_alias where ingredient_id=?", ingredientId);
        if (aliases == null) return;
        for (String alias : aliases) {
            if (alias == null || alias.isBlank()) continue;
            jdbc.update("insert into ingredient_alias(ingredient_id,alias) values (?,?) on conflict do nothing",
                    ingredientId, alias.trim());
        }
    }

    private long countByInciName(String inciName) {
        return jdbc.queryForObject("select count(*) from ingredient where lower(inci_name)=lower(?)",
                Long.class, inciName == null ? "" : inciName.trim());
    }

    private IngredientResponse find(String id) {
        var found = jdbc.query("select id,inci_name,display_name_ko,family from ingredient where id=?",
                (rs, n) -> new IngredientResponse(rs.getString("id"), rs.getString("inci_name"),
                        rs.getString("display_name_ko"), rs.getString("family"), new ArrayList<>()), id)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        found.aliases().addAll(jdbc.query("select alias from ingredient_alias where ingredient_id=? order by alias",
                (rs, n) -> rs.getString(1), id));
        return found;
    }

    // 서비스 키 비교에 equals 를 쓰지 않는다 — 앞자리부터 어긋나는 지점이 응답 시간에 드러난다.
    private void authorize(String actual) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(serviceKey.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    /** 생성에는 셋 다 필수다(스키마가 not null). 수정에서는 넘어온 것만 바꾸므로 null 을 허용한다. */
    public record IngredientRequest(@NotBlank String inciName, @NotBlank String displayNameKo,
                                    @NotBlank String family, List<String> aliases) {}

    public record IngredientResponse(String id, String inciName, String displayNameKo, String family,
                                     List<String> aliases) {}
}
