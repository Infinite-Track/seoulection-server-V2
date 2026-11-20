# AILabTools 실 응답 분석 — 문서에 없는 사실들

**발견**: 2026-07-19, 실제 API 키 연동 후 첫 실 호출.
**근거**: 실제 응답 원문 3건(Mongo `skin_analysis_raw`에 무손실 보관) + v1.6.2 문서 원문 대조.

Mock으로만 돌 때는 드러날 수 없던 것들이다.

---

## 1. `score_info`는 **높을수록 좋다** (건강도)

⚠️ **문서에 방향성을 명시한 문장은 없다.** 각 필드가 `float [0,100]`이라고만 적혀 있다.
아래는 서로 독립적인 5갈래 관측 근거다.

| 근거 | 내용 |
|---|---|
| 수분 | 문서가 `water_severity`를 **"Severity of water shortage"**(수분 *부족* 심각도)로 정의. 부족 21→79점, 12→88점 |
| 피부결 | `rough_severity` 13→87, 7→93, 17→83 — **3사례 전부 `100−severity` 정확히 일치** |
| 주름 | 부위별 심각도 합계 150→85, 121→86, 65→95 (역상관, 2번 참조) |
| 다크서클 | `dark_circle_severity` Moderate→53, Severe→47·30 |
| 대조 실험 | 20대 얼굴이 11개 중 10개에서 최고점 (평균 0.82 vs 광노화 0.66) |

→ **`topConcerns`를 최저 점수 3개로 뽑는 현재 로직이 맞다.**

**예외 없음**: 11개 지표 전부 같은 방향이다. (주름이 예외로 보였으나 2번에서 해소됨)

**미해결**: ③사례의 수분만 `water_severity` 91 → 점수 30 (계산상 9여야 함). 하한이 있거나 다른 요소가 섞이는 듯.

---

## 2. 🔴 `wrinkle_score`가 **두 곳에 있고 방향이 반대다** (이름 함정)

```
result.left_nasolabial_wrinkle_info.wrinkle_score  = 98   ← 심각도. 높을수록 나쁨
result.score_info.wrinkle_score                    = 86   ← 건강도. 높을수록 좋음
```

`*_wrinkle_info`(부위별 12개: forehead / left·right_eye / left·right_crowsfeet / glabella /
left·right_mouth / left·right_nasolabial / left·right_cheek)는 **국소 심각도 묶음**이다:

```
wrinkle_score, wrinkle_severity_level, wrinkle_norm_length, wrinkle_norm_depth,
wrinkle_pixel_density, wrinkle_area_ratio, wrinkle_deep_ratio, wrinkle_deep_num, wrinkle_shallow_num
```

`wrinkle_severity_level`과 그 안의 `wrinkle_score`는 **같이 움직인다**(실측):

| level | 해당 부위 `wrinkle_score` |
|---|---|
| 0 | 0 |
| 1 | 17, 19, 21, 23, 23, 25 |
| 2 | 27, 38, 45 |
| 3 | **98** (`wrinkle_norm_depth` 0.984) |

그리고 **국소 심각도 합계가 클수록 `score_info.wrinkle_score`가 낮다**:

| 사례 | 부위별 심각도 합 | `score_info.wrinkle_score` |
|---|---:|---:|
| ① 광노화(65) | 150 (6개 부위) | 85 |
| ② 20대(20) | 121 (팔자 98 하나가 큼) | 86 |
| ③ 초고령(73) | 65 | 95 |

→ 두 필드는 **모순이 아니라 다른 층위**다. 국소 심각도를 모아 전체 건강도로 뒤집는 구조.
⚠️ 부위별 데이터를 쓸 때 `score_info`와 **같은 이름이지만 반대 방향**임을 반드시 구분할 것.

---

## 3. `severity` 스케일이 **필드마다 다르다** (0~3 / 0~2)

| 필드 | Scope | 정의 |
|---|---|---|
| `forehead_wrinkle_severity`, `glabella_wrinkle_severity`, `left·right_crows_feet_severity`, `*_eye_finelines_severity`, `*_nasolabial_fold_severity` | `0,1,2,3` | **0: None**, 1: Mild, 2: Moderate, 3: Severe |
| `dark_circle_severity`, `eye_pouch_severity` | `0,1,2` | **0: Mild**, 1: Moderate, 2: Severe |
| `water.water_severity`, `rough.rough_severity` | `[0,100]` | 연속값. 높을수록 심각 |

⚠️ **주름 계열엔 "None"이 있고 다크서클·눈밑지방엔 없다.** 하나를 보고 전체에 적용하면 틀린다.

### 응답 내부 모순이 실제로 존재한다

```
③ 73세: forehead_wrinkle.value = 1 (있음)  ↔  forehead_wrinkle_severity = 0 (None)
② 20대: nasolabial_fold.value = 0 (없음)   ↔  left_nasolabial_fold_severity = 3 (Severe), count 1
```

`.value`(존재)와 `_severity`(정도)가 서로 어긋나는 경우가 있다. **둘 중 하나만 믿지 말 것.**
또한 `.value = 0`이면 통합 severity 필드(`nasolabial_fold_severity` 등)가 **아예 응답에서 생략**된다(문서에 없는 동작).

---

## 4. 11지표 검증 현황 (3사례 기준)

관측값은 ① 광노화(65) / ② 20대(20) / ③ 초고령(73) 순.

### ✅ 신뢰 가능
| 지표 | ①/②/③ | 근거 |
|---|---|---|
| 블랙헤드 | 0.86 / 1.00 / 0.33 | 원본 `0~3`이 개수 구간으로 문서화. 변별력 최대 |
| 모공 | 0.93 / 1.00 / 0.68 | 부위별 `0~3` 개수 구간 문서화. `pores_type_score`로 교차검증 가능 |
| 수분 | 0.79 / 0.88 / 0.30 | 문서 정의 + `100−severity` |
| 피부결 | 0.87 / 0.93 / 0.83 | 3/3 산식 일치. **단 변별력 좁음(0.83~0.93)** |

### ⚠️ 양성 사례 미검증
| 지표 | ①/②/③ | 문제 |
|---|---|---|
| 여드름 | 0.98 / 1.00 / 1.00 | **세 얼굴 모두 여드름 없음.** 변별력 전혀 미확인 |
| 유분 | 0.38 / 0.44 / 0.49 | 세 사례 `intensity` 모두 2. 지성 피부 사례 없음 |
| 다크서클 | 0.53 / 0.47 / 0.30 | 문서 등급과 방향 일치하나 ground truth 확인 불가 |

### 🔴 문서 정의 자체가 없음
| 지표 | ①/②/③ | 문제 |
|---|---|---|
| 민감도 | 0.30 / 0.57 / 0.30 | `sensitivity_type_v1` 정의 없음 |
| 홍조 | 0.36 / 0.88 / 0.68 | `red_spot_area`·`red_spot_intensity` 정의 없음 |

→ 결과는 그럴듯하나 **이상값이 나와도 원인 추적 불가.**

### 🚨 검출 실패 실증됨
| 지표 | ①/②/③ | 문제 |
|---|---|---|
| 주름 | 0.85 / 0.86 / 0.95 | ③(깊은 주름투성이)의 이마·미간·눈가를 **전부 `level 0`으로 놓침**. ①은 같은 부위에서 깊은 주름 35개를 셌다 |
| 색소·멜라닌 | 0.40 / 1.00 / 1.00 | ①의 광노화 색소는 정확히 잡았으나(0.40), ③은 육안상 색소침착이 있는데 만점 |

⚠️ **③ 한 장에서 주름·색소가 동시에 실패**했다. 지표 결함이라기보다 **그 사진에서 모델이 전반적으로 검출을 못 한 것**으로 보인다(어둡고 붉은 조명 — 미확증).

### 추천 로직 설계 시
- **✅ 4개(블랙헤드·모공·수분·피부결)를 축으로.**
- 🔴 2개(민감도·홍조)는 보조로만.
- 🚨 주름·색소는 **사진 품질에 따라 통째로 틀릴 수 있다**는 전제 필요.
- 다음 검증 우선순위: **여드름 있는 얼굴** → **밝은 조명의 깊은 주름 얼굴** → 지성 피부.

---

## 5. 실패 응답은 HTTP 상태코드로 온다 (200 본문 아님)

```json
HTTP 422  {"error_code_str":"FILE_CONTENT_NON_COMPLIANCE",
           "error_detail":{"code":"ERROR_FACE_UNRECOGNIZABLE","code_message":"Unable to recognize face."}}
HTTP 400  {"error_code_str":"UNSUPPORTED_PARAMETER_VALUES",
           "error_msg":"... image: Only JPEG, JPG are supported."}
```

`AiLabToolsErrors.forHttpStatus`가 422를 `default`(→`ANALYZER_UNAVAILABLE`, 503)로 흘리고 있었다.
**서비스는 멀쩡한데 "일시적으로 불안정해요"라고 안내되어, 사용자가 같은 사진으로 재시도만 반복한다.**

→ 수정함: `case 400, 422 -> looksFaceRelated(body) ? NO_FACE : BAD_IMAGE`.
에러 본문은 성공 응답과 스키마가 달라 DTO로 안 떨어지므로 **문자열로** `"face"` 포함 여부를 본다.

### **PNG는 거부된다 (JPEG/JPG만)**
프론트가 `canvas.toBlob(..., "image/png")`로 캡처하면 여기서 막힌다.
→ `seoulection-web`을 `"image/jpeg", 0.9`로 변경. 용량도 줄어 5MB 한도에 여유가 생긴다.

### `image_quality`로 사전 검증 가능
응답에 `face_ratio`, `hair_occlusion`, `face_orientation{yaw,pitch,roll}`, `glasses`가 온다.
422로 튕기기 전에 "머리를 넘기고 정면으로 다시" 같은 **구체적 안내**에 쓸 수 있다.

---

## 6. 키가 "Active"인데 401이 날 수 있다

콘솔에 Active로 표시되고 크레딧(110,060)도 있는 키가 `401 {"message":"Invalid API key in request"}`로 거부됐다.
**존재하지 않는 임의 문자열과 응답이 완전히 동일**해서 판별했다:

| 보낸 것 | 응답 |
|---|---|
| 헤더 없음 | `Missing API key found in request` |
| 가짜 키 | `Invalid API key in request` |
| 문제의 키 | `Invalid API key in request` ← 가짜와 동일 |

→ **재발급하니 즉시 통과.** 원인 불명(게이트웨이 프로비저닝 추정).
같은 증상이면 계정 설정을 파기 전에 **가짜 키와 응답을 비교**하는 게 가장 빠르다.

---

## 7. ⚠️ 문서 조사 시: 표를 **"그대로 옮겨라"로 받을 것**

이 조사에서 `severity` 정의를 처음에 "0=Mild, 범위 0~2"로 잘못 파악해 **결론을 두 번 뒤집었다.**
요약해서 받은 내용이 실제 표(`0: None. 1: Mild. 2: Moderate. 3: Severe.`)와 달랐기 때문이다.
관측 데이터에 `3`이 있는데 "범위 0~2"라는 요약이 온 시점에 **모순을 알아챘어야 했다.**

✅ 값 정의처럼 정확도가 중요한 항목은 **"character for character 그대로 옮겨라"**로 요청하고,
✅ **관측 데이터와 어긋나면 문서 해석을 먼저 의심**한다.
