package com.seoulection.product.adapter.out.persistence.jdbc;

import com.seoulection.product.domain.entity.NewProduct;
import com.seoulection.product.domain.entity.NewProductBatch;
import com.seoulection.product.application.port.out.NewProductFeedRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code products_catalog.created_at} 을 JdbcTemplate 으로 읽는다.
 *
 * <p>왜 {@code ProductCatalogJpaEntity} 에 {@code created_at} 을 매핑하지 않나: 이 컬럼은 파이프라인이 테이블을
 * 재생성할 때 만들어야 남는다(DROP ... CASCADE). 엔티티에 매핑하면 Hibernate 가 카탈로그 조회마다 이 컬럼을 SELECT 하므로,
 * 파이프라인이 컬럼을 빠뜨린 순간 <b>상품 목록·상세까지 전부</b> 깨진다. 여기에만 두면 깨지는 것은 이 피드 하나다.
 */
@Repository
@RequiredArgsConstructor
public class NewProductFeedRepositoryImpl implements NewProductFeedRepository {

    private final JdbcTemplate jdbc;

    @Override
    public NewProductBatch findCreatedAfter(Instant since, int limit) {
        // 🔴 집계(count·max)를 창 함수로 같은 문장에서 구한다. 창 함수는 LIMIT 전에 계산되므로 잘린 뒤에도
        //    매칭 전체 값이고, items·totalCount·until 이 <b>같은 스냅숏</b>에서 나온다. 따로 조회하면 그 사이
        //    파이프라인이 행을 넣어 "until 은 새 행까지인데 개수는 옛 값"처럼 어긋날 수 있다.
        // created_at > ? 는 null 을 이미 거르지만(null 비교는 unknown), "null = 모름 = 새 상품 아님"이 의도라 명시한다.
        // 정렬 2차 키 id: 같은 시각에 여러 행이 흔하다(한 번의 발행). 없으면 순서가 실행마다 달라진다.
        List<Row> rows = jdbc.query("""
                select id,
                       asin,
                       name,
                       brand,
                       created_at,
                       count(*) over () as total_count,
                       max(created_at) over () as until
                from products_catalog
                where created_at is not null
                  and created_at > ?
                order by created_at, id
                limit ?
                """,
                NewProductFeedRepositoryImpl::toRow,
                since.atOffset(ZoneOffset.UTC),
                limit);

        if (rows.isEmpty()) {
            return NewProductBatch.empty(since);
        }
        List<NewProduct> items = new ArrayList<>(rows.size());
        for (Row row : rows) {
            items.add(row.product());
        }
        Row first = rows.getFirst();
        return new NewProductBatch(first.totalCount(), first.until(), items);
    }

    private static Row toRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                new NewProduct(
                        rs.getString("id"),
                        rs.getString("asin"),
                        rs.getString("name"),
                        rs.getString("brand"),
                        instant(rs, "created_at")),
                rs.getLong("total_count"),
                instant(rs, "until"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    private record Row(NewProduct product, long totalCount, Instant until) {
    }
}
