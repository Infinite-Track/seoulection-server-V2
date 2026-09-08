package com.seoulection.product.admin.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import com.seoulection.product.admin.infrastructure.AdminProductDocument;
import com.seoulection.product.admin.infrastructure.AdminProductMongoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/admin/v1/products")
public class AdminProductController {
    private final JdbcTemplate jdbc;
    /**
     * 제품 문서는 Mongo, 성분·특성은 Postgres 다.
     *
     * <p>성분 사전과 제품 성분 특성까지 Mongo 로 옮기지 않는 이유: 그건 읽기 모델이 아니라
     * 어드민과 사용자가 함께 쓰는 <b>참조 데이터</b>다. CQRS 로 가르는 대상은 "제품"이지
     * 제품에 딸린 모든 데이터가 아니다.
     */
    private final AdminProductMongoRepository products;
    private final ObjectMapper objectMapper;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    /**
     * 제품 등록 — <b>MongoDB</b> 에 쓴다.
     *
     * <p>🔴 사용자가 읽는 products_catalog(Postgres)에 쓰지 않는다. 그러면 검수도 끝나지 않은
     * 제품이 등록하는 순간 사용자에게 보인다. 이 시스템에서는 저장소가 곧 단계다 —
     * Mongo 에 있으면 검수 중, products_catalog 에 있으면 공개.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse create(@Valid @RequestBody ProductRequest request, @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        authorize(key);
        var saved = products.save(new AdminProductDocument(UUID.randomUUID().toString(),
                request.name(), request.nameKo(), request.brand(), request.category()));
        return toResponse(saved);
    }

    @PatchMapping("/{id}")
    public ProductResponse update(@PathVariable String id, @Valid @RequestBody ProductRequest request, @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        authorize(key);
        var document = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        document.update(request.name(), request.nameKo(), request.brand(), request.category());
        return toResponse(products.save(document));
    }

    private ProductResponse toResponse(AdminProductDocument document) {
        return new ProductResponse(document.getId(), document.getName(), document.getNameKo(),
                document.getBrand(), document.getCategory());
    }

    /**
     * 전성분을 <b>통째로</b> 저장한다. 파이프라인이 넣든 어드민이 손으로 넣든 같은 입구다.
     *
     * <p>🔴 이 제품이 products_catalog 에 있는지 확인하지 않는다. 성분 보완은 아직 사용자에게
     * 공개되지 않은 — 파이프라인 중인 — 제품에 대해 하기 때문이다. 제품 존재 확인은 제품 목록을
     * 소유한 쪽(어드민의 MongoDB)이 한다. 여기서 products_catalog 를 보면 정작 검수가 필요한
     * 제품이 전부 404가 된다.
     *
     * <p>각 원문을 성분 사전({@code ingredient})과 대조해 찾으면 연결하고, 못 찾으면 {@code null} 로
     * 둔다. 못 찾은 것을 오류로 만들지 않는 이유: 사전에 없는 성분이 나오는 것은 정상이고,
     * 어드민이 응답의 {@code ingredientId == null} 을 보고 사전에 추가하면 된다.
     *
     * <p>대조는 <b>대소문자를 무시</b>하고, 별칭({@code ingredient_alias})까지 본다 — 같은 성분이
     * 제품마다 다른 표기로 오기 때문이다(WATER / Water / Aqua).
     */
    @PutMapping({"/{id}/ingredients", "/{id}/pipeline-ingredients"})
    public List<IngredientResponse> replaceIngredients(@PathVariable String id, @Valid @RequestBody PipelineIngredientsRequest request,
                                                    @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        authorize(key);
        String source = request.source() == null || request.source().isBlank() ? "PIPELINE" : request.source().trim();
        jdbc.update("delete from product_ingredient where product_id=?", id);
        for (int i = 0; i < request.ingredients().size(); i++) {
            String rawName = request.ingredients().get(i).trim();
            jdbc.update("insert into product_ingredient(product_id,ingredient_id,raw_name,inci_order,source) values (?,?,?,?,?)",
                    id, matchIngredient(rawName), rawName, i + 1, source);
        }
        return ingredients(id);
    }

    /** 원문 → 성분 사전 id. INCI 명과 별칭을 대소문자 무시로 대조한다. 못 찾으면 null. */
    private String matchIngredient(String rawName) {
        return jdbc.query("select id from ingredient where lower(inci_name) = lower(?)"
                        + " union all"
                        + " select ingredient_id from ingredient_alias where lower(alias) = lower(?)"
                        + " limit 1",
                (rs, n) -> rs.getString(1), rawName, rawName).stream().findFirst().orElse(null);
    }

    @GetMapping("/{id}/ingredients")
    public List<IngredientResponse> ingredients(@PathVariable String id) {
        // 특성은 행마다 개수가 달라 한 번에 모아 두고 붙인다(성분 30개짜리에 쿼리 30번을 더 쏘지 않는다).
        Map<Long, List<PropertyValue>> properties = new LinkedHashMap<>();
        jdbc.query("select p.product_ingredient_id, p.property_key, d.display_name_ko, p.value_text, p.value_min, p.value_max, p.value_unit, p.notes"
                        + " from product_ingredient_property p"
                        + " join product_ingredient pi on pi.id = p.product_ingredient_id"
                        + " left join property_definition d on d.property_key = p.property_key"
                        + " where pi.product_id = ? order by p.property_key",
                rs -> {
                    properties.computeIfAbsent(rs.getLong("product_ingredient_id"), k -> new ArrayList<>())
                            .add(new PropertyValue(rs.getString("property_key"), rs.getString("display_name_ko"),
                                    rs.getString("value_text"), rs.getBigDecimal("value_min"),
                                    rs.getBigDecimal("value_max"), rs.getString("value_unit"), rs.getString("notes")));
                }, id);

        // 사전 이름을 함께 준다 — 이게 없으면 호출자가 매칭 여부만 알고 "무엇에 연결됐는지" 를
        // 보여주려고 성분마다 사전을 다시 조회해야 한다.
        return jdbc.query("""
                select pi.id, pi.ingredient_id, pi.raw_name, pi.inci_order,
                       pi.concentration_min, pi.concentration_max, pi.concentration_unit,
                       pi.notes, pi.source, i.inci_name, i.display_name_ko
                from product_ingredient pi
                left join ingredient i on i.id = pi.ingredient_id
                where pi.product_id = ? order by pi.inci_order
                """,
                (rs,n)->new IngredientResponse(rs.getLong("id"),rs.getString("ingredient_id"),rs.getString("raw_name"),
                        rs.getObject("inci_order", Integer.class),rs.getBigDecimal("concentration_min"),
                        rs.getBigDecimal("concentration_max"),rs.getString("concentration_unit"),rs.getString("notes"),
                        rs.getString("source"), rs.getString("inci_name"), rs.getString("display_name_ko"),
                        properties.getOrDefault(rs.getLong("id"), List.of())), id);
    }

    /**
     * 성분 한 행의 보완 입력 — 사전 연결, 함량, 그리고 <b>이 제품에서의 특성</b>.
     *
     * <p>특성이 컬럼이 아니라 행({@code product_ingredient_property})인 이유: 담아야 할 것이
     * 순도만이 아니다. "이 제품의 히알루론산은 저분자"처럼 성분·제품마다 다른 축이 계속 생기는데,
     * 컬럼으로 두면 축이 하나 늘 때마다 마이그레이션이 필요하다.
     *
     * <p>{@code properties} 는 <b>통째로 교체</b>한다. 부분 갱신으로 두면 "특성을 지웠다"를
     * 표현할 방법이 없다(빈 값과 미지정을 구분해야 한다).
     */
    @PatchMapping("/{id}/ingredients/{rowId}")
    public void reviewIngredient(@PathVariable String id, @PathVariable long rowId, @RequestBody IngredientReviewRequest request,
                                 @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        authorize(key);
        requireUpdated(jdbc.update("update product_ingredient set ingredient_id=?, concentration_min=?, concentration_max=?, concentration_unit=?, notes=?, source='ADMIN' where id=? and product_id=?",
                blankToNull(request.ingredientId()), request.concentrationMin(), request.concentrationMax(),
                blankToNull(request.unit()), blankToNull(request.notes()), rowId, id));

        if (request.properties() == null) return;   // 미지정 = 특성은 건드리지 않는다
        jdbc.update("delete from product_ingredient_property where product_ingredient_id=?", rowId);
        for (PropertyValue property : request.properties()) {
            String propertyKey = blankToNull(property.propertyKey());
            if (propertyKey == null) continue;
            // 정의되지 않은 키는 FK 위반으로 500이 된다 — 어드민이 고칠 수 있는 오류이므로 400으로 돌려준다.
            if (jdbc.queryForObject("select count(*) from property_definition where property_key=?", Long.class, propertyKey) == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown property key: " + propertyKey);
            }
            jdbc.update("insert into product_ingredient_property(product_ingredient_id,property_key,value_text,value_min,value_max,value_unit,source,notes)"
                            + " values (?,?,?,?,?,?, 'ADMIN', ?)",
                    rowId, propertyKey, blankToNull(property.valueText()), property.valueMin(), property.valueMax(),
                    blankToNull(property.valueUnit()), blankToNull(property.notes()));
        }
    }

    @PatchMapping("/{id}/functional-review")
    public void reviewFunction(@PathVariable String id, @RequestBody FunctionalReviewRequest request,
                               @RequestHeader(value="X-Service-Key", defaultValue="") String key) {
        authorize(key);
        jdbc.update("insert into product_functional_review(product_id,categories,evidence_urls,reviewer_note) values (?,?::jsonb,?::jsonb,?) on conflict(product_id) do update set categories=excluded.categories,evidence_urls=excluded.evidence_urls,reviewer_note=excluded.reviewer_note,reviewed_at=current_timestamp",
                id, json(request.categories()), json(request.evidenceUrls()), blankToNull(request.note()));
    }

    // 🔴 공개/비공개 API 는 두지 않는다. 이 시스템에서는 <b>저장소가 곧 단계</b>다 —
    //    MongoDB = 파이프라인 작업 중, products_catalog = 사용자에게 보이는 것.
    //    products_catalog 에 올라온다는 것 자체가 공개이므로 별도 플래그가 중복이 된다.
    //    어드민 워크플로 상태도 MongoDB 의 ProductStatus 가 이미 소유한다.

    // 🔴 products_catalog 를 읽어 응답을 만들던 find(id) 를 지웠다. 어드민의 제품 쓰기는
    //    Mongo 로 갔으므로 Postgres 를 되읽으면 방금 쓴 값이 없다(또는 옛 값이 나온다).
    //    "저장 후 조회" 가 필요하면 products 저장소에서 읽을 것.
    private void requireUpdated(int count) { if (count == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND); }
    private void authorize(String actual) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(serviceKey.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    private String json(Object value) { try { return objectMapper.writeValueAsString(value == null ? List.of() : value); } catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST); } }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record ProductRequest(@NotBlank String name, String nameKo, @NotBlank String brand, @NotBlank String category) {}
    public record ProductResponse(String id,String name,String nameKo,String brand,String category) {}
    /** {@code source} 는 이 목록을 누가 넣었는지(PIPELINE/ADMIN). 생략하면 PIPELINE. */
    public record PipelineIngredientsRequest(@NotEmpty List<@NotBlank String> ingredients, String source) {}
    public record IngredientReviewRequest(String ingredientId, BigDecimal concentrationMin, BigDecimal concentrationMax,
                                         String unit, String notes, List<PropertyValue> properties) {}
    /** {@code inciName}/{@code displayNameKo} 는 사전에 연결됐을 때만 채워진다(연결 없으면 null). */
    public record IngredientResponse(long id,String ingredientId,String rawName,Integer order,BigDecimal concentrationMin,
                                     BigDecimal concentrationMax,String unit,String notes,String source,
                                     String inciName,String displayNameKo,
                                     List<PropertyValue> properties) {}
    /** 제품 안에서의 성분 특성 한 줄. 수치는 min/max, 범주형은 valueText 를 쓴다(예: 분자량=저분자). */
    public record PropertyValue(String propertyKey, String displayNameKo, String valueText,
                                BigDecimal valueMin, BigDecimal valueMax, String valueUnit, String notes) {
        public PropertyValue(String propertyKey, String valueText, BigDecimal valueMin, BigDecimal valueMax,
                             String valueUnit, String notes) {
            this(propertyKey, null, valueText, valueMin, valueMax, valueUnit, notes);
        }
    }
    public record FunctionalReviewRequest(List<String> categories,List<String> evidenceUrls,String note) {}
}
