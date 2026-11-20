# 네이티브 쿼리의 리스트 파라미터 · `@RequestParam List`의 쉼표 분할 (2026-09-21)

상품 목록에 성분 포함/제외 필터를 붙이며 겪은 두 가지.

## 1. 네이티브 쿼리에서 `array[:list]` 는 행(record)이 된다
- Hibernate 는 `List` 파라미터를 **괄호째** 펼친다 → `array[:terms]` 가 `array[(?, ?)]` 가 된다.
- Postgres 는 `(?, ?)` 를 **행 생성자**로 읽는다 → `unnest(...)` 에서
  `ERROR: a column definition list is required for functions returning "record"`.
  메시지가 원인(파라미터 전개)을 가리키지 않는다.
- `in (:list)` 는 이 전개 덕분에 동작한다 — **`in` 밖에서 리스트를 쓰면** 깨진다.
- ✅ `String[]` 로 받아 `cast(:terms as text[])` 로 바인딩한다. 빈 배열도 그대로 된다(`array[]` 문법 오류 없음).

## 2. `@RequestParam List<String>` 은 값이 하나면 쉼표로 쪼갠다
- 값이 여러 개(`?x=a&x=b`)면 그대로지만, **하나면** `StringToCollectionConverter` 가 쉼표로 분할한다.
- INCI 성분명에는 쉼표가 있다(`1,2-HEXANEDIOL`) → "1" 과 "2-hexanediol" 두 검색어가 되고,
  부분 일치 필터에서 "1" 이 엉뚱한 상품을 건다.
- ✅ `@RequestParam MultiValueMap<String, String>` 으로 원본 값 배열을 읽는다(`ProductController.ingredientTerms`).

## 부수: 부분 일치는 `like` 대신 `strpos`
- 사용자 입력을 `like '%' || :term || '%'` 에 넣으면 `%`·`_` 가 와일드카드가 된다(`%` 한 글자로 전부 매치).
- ✅ `strpos(lower(col), :term) > 0` — 이스케이프 없이 글자 그대로 비교한다. 테스트로 이빨 확인함.
