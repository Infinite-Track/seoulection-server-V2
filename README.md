# 🌿 Seoulection
> 서울에서 고르고, 너에게 맞추다 — AI-powered K-Beauty Personal Curator for Global Consumers

[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

## Overview

Seoulection is an AI-based K-Beauty curation service that helps overseas consumers find the right skincare products for their skin type. Upload a selfie, get a personalized skin profile, and receive trustworthy product recommendations — filtered from influencer content and verified reviews, free from ad bias.

**핵심 문제:** 해외 소비자는 광고와 협찬이 섞인 K-뷰티 정보 속에서 자신의 피부에 맞는 제품을 찾기 어렵습니다.  
**해결 방법:** 셀카 기반 피부 분석 + 광고 필터링 + 성분 기반 개인화 추천

---

## Key Features

### 1. AI 피부 분석 (Skin Analysis)
- 셀카 1장으로 최대 27가지 피부 특성 자동 분석 (Haut AI)
- 피부 타입 / 트러블 여부 / 민감도 기반 개인 피부 프로파일 생성

### 2. 신뢰도 기반 제품 추천
- K-뷰티 인플루언서 영상 자동 분석 (Gemini 2.5 Flash)
- 광고·협찬 가능성이 높은 제품은 추천 우선순위 하향 조정
- 올리브영·아마존 리뷰 데이터 교차 검증

### 3. 유사 피부 유튜버 매칭
- 사용자 피부 프로파일과 유사한 인플루언서 콘텐츠 추천
- 제품 추천을 넘어 실제 사용 맥락 제공

### 4. 구매 연결
- Amazon Affiliate 링크를 통한 즉시 구매 연결

---

## Tech Stack

| Layer | Stack |
|-------|-------|
| Frontend | Next.js / TypeScript |
| Backend | Java 17, Spring Boot |
| AI | Gemini 2.5 Flash, Haut AI |
| Database | PostgreSQL, MongoDB |
| Infra | AWS EC2, Docker |
| Data Pipeline | YouTube Data API, Batch Processing |

---

## Architecture

### Phase 1 — MVP
Supabase를 활용해 빠르게 배포하고 초기 유저 검증에 집중합니다.

```
[Next.js] ──── [Supabase (DB + Auth + Storage)]
```

### Phase 2 — Microservices
기능별 독립 서비스로 분리하여 Docker 기반으로 배포합니다.

```
[Next.js]
    │
    ├── [User Service]          — 인증, 피부 프로파일 관리
    ├── [Skin Analysis Service] — Haut AI 연동, 피부 분석
    └── [Video Summary Service] — YouTube 수집, Gemini 영상 분석
```

---

## License

This project is licensed under the MIT License.
