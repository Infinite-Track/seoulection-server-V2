package com.seoulection.product.admin.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Docker 내부 관리자만 호출하는 판매 링크 관리 API다.
 *
 * <p>규칙(V1 #63): 상품당 <b>활성 링크는 최대 3개</b>이고, 활성 링크의 {@code display_order} 는 1부터 빈틈 없이 매긴다.
 * 숨긴 링크는 {@code display_order} 가 null 이다. 사용자 화면은 이 순서대로 보여 주고 첫 링크를 대표 링크로 쓴다.
 *
 * <p>⚠️ 같은 테이블을 admin-server 도 JDBC 로 직접 쓴다(product-db 의 소비자). 규칙을 한쪽만 바꾸면 어긋난다 —
 *    seoulection-admin 의 {@code PurchaseLinkRepository} 와 함께 고친다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/admin/v1/products/{productId}/purchase-links")
public class AdminProductPurchaseLinkController {
    static final int MAX_ACTIVE_LINKS = 3;

    private final JdbcTemplate jdbc;

    @GetMapping
    public List<LinkResponse> list(@PathVariable String productId) {
        return jdbc.query("""
                select id, url, domain, region, active, display_order, verified_at
                from products_url where product_id = ?
                order by active desc, display_order asc nulls last, created_at desc, id desc
                """, (rs, row) -> new LinkResponse(rs.getLong("id"), rs.getString("url"),
                rs.getString("domain"), rs.getString("region"), rs.getBoolean("active"),
                (Integer) rs.getObject("display_order"),
                rs.getObject("verified_at", Instant.class)), productId);
    }

    /** 활성 링크가 이미 3개면 <b>숨긴 상태로</b> 저장한다 — 응답의 {@code active} 로 구분한다. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public LinkResponse add(@PathVariable String productId, @Valid @RequestBody LinkRequest request) {
        lockProduct(productId);
        URI uri;
        try { uri = URI.create(request.url().trim()); } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 URL을 입력해 주세요.");
        }
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "http 또는 https URL을 입력해 주세요.");
        }
        String region = request.region() == null || request.region().isBlank() ? "US" : request.region().trim().toUpperCase();
        int activeCount = activeCount(productId);
        boolean active = activeCount < MAX_ACTIVE_LINKS;
        Integer displayOrder = active ? activeCount + 1 : null;
        Long id = jdbc.queryForObject("""
                insert into products_url(product_id, url, domain, region, active, display_order, verified_at, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, current_timestamp, current_timestamp, current_timestamp) returning id
                """, Long.class, productId, uri.toString(), uri.getHost().toLowerCase(), region, active, displayOrder);
        return new LinkResponse(id, uri.toString(), uri.getHost().toLowerCase(), region, active, displayOrder, Instant.now());
    }

    /**
     * 노출/숨김 전환. 지우지 않고 숨기는 쪽을 둔 이유: 일시 품절·죽은 링크를 지웠다 다시 넣으면 기록이 사라진다.
     * 이미 3개가 노출 중이면 409 — 먼저 하나를 숨겨야 한다.
     */
    @PatchMapping("/{linkId}/active")
    @Transactional
    public void changeActive(@PathVariable String productId, @PathVariable Long linkId,
                             @RequestParam boolean active) {
        lockProduct(productId);
        List<Boolean> found = jdbc.queryForList(
                "select active from products_url where id = ? and product_id = ?", Boolean.class, linkId, productId);
        if (found.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (found.get(0) == active) {
            return;
        }
        int activeCount = activeCount(productId);
        if (active && activeCount >= MAX_ACTIVE_LINKS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "노출 중인 판매 링크는 최대 " + MAX_ACTIVE_LINKS + "개입니다. 먼저 다른 링크를 숨겨 주세요.");
        }
        jdbc.update("update products_url set active = ?, display_order = ?, updated_at = current_timestamp where id = ? and product_id = ?",
                active, active ? activeCount + 1 : null, linkId, productId);
        normalize(productId);
    }

    /** 노출 순서를 한 칸 옮긴다. direction: -1 = 앞으로, 1 = 뒤로. 끝에서 더 밀면 아무 일도 없다. */
    @PatchMapping("/{linkId}/order")
    @Transactional
    public void move(@PathVariable String productId, @PathVariable Long linkId,
                     @RequestParam int direction) {
        if (direction != -1 && direction != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "direction 은 -1 또는 1 이어야 합니다.");
        }
        lockProduct(productId);
        List<Long> ids = activeIdsInOrder(productId);
        int current = ids.indexOf(linkId);
        if (current < 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "노출 중인 판매 링크가 아닙니다.");
        }
        int target = current + direction;
        if (target < 0 || target >= ids.size()) {
            return;
        }
        ids.set(current, ids.get(target));
        ids.set(target, linkId);
        renumber(ids);
    }

    @DeleteMapping("/{linkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable String productId, @PathVariable Long linkId) {
        lockProduct(productId);
        if (jdbc.update("delete from products_url where id = ? and product_id = ?", linkId, productId) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        normalize(productId);
    }

    /**
     * 상품 행을 잠근다 — 같은 상품의 링크 변경을 직렬화해 "동시에 두 번 추가해서 4개가 노출"을 막는다.
     * 존재 확인을 겸한다.
     */
    private void lockProduct(String productId) {
        if (jdbc.queryForList("select id from products_catalog where id = ? for update", String.class, productId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다.");
        }
    }

    private int activeCount(String productId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from products_url where product_id = ? and active = true", Integer.class, productId);
        return count == null ? 0 : count;
    }

    private List<Long> activeIdsInOrder(String productId) {
        return new ArrayList<>(jdbc.queryForList("""
                select id from products_url where product_id = ? and active = true
                order by display_order asc nulls last, id asc
                """, Long.class, productId));
    }

    /** 활성 링크의 순서를 1부터 빈틈 없이 다시 매긴다(숨김·삭제로 생긴 구멍, 순서 도입 전의 null 을 메운다). */
    private void normalize(String productId) {
        renumber(activeIdsInOrder(productId));
    }

    private void renumber(List<Long> idsInOrder) {
        for (int i = 0; i < idsInOrder.size(); i++) {
            jdbc.update("update products_url set display_order = ?, updated_at = current_timestamp where id = ? and display_order is distinct from ?",
                    i + 1, idsInOrder.get(i), i + 1);
        }
    }

    public record LinkRequest(@NotBlank String url, String region) { }
    public record LinkResponse(Long id, String url, String domain, String region, boolean active,
                               Integer displayOrder, Instant verifiedAt) { }
}
