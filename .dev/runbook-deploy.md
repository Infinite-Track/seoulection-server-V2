# 배포 런북 (EC2 1대 + GHCR)

> CLAUDE.md 에서 분리했다(2026-09-04). CLAUDE.md 는 매 세션 자동 주입되는데 이 내용은
> **배포할 때만** 필요해서, 매번 컨텍스트를 먹을 이유가 없었다.
> 🔴 여기 있는 🔴/⚠️ 는 전부 실제 사고에서 얻은 것이다. 배포 전에 해당 절을 읽을 것.

---

🔴 **운영에 떠 있는 것은 아직 api-server 하나다.** `gateway`·`identity-service`·`notification-service`는
로컬 compose에만 있고 `docker-compose-prod.yml`·`ci.yml`(이미지 job)·`deploy.sh`(`SERVICES`) **어디에도 없다.**
Caddy도 `reverse_proxy api-server:8080`으로 직접 간다. → 이 셋을 배포하려면 그 네 곳을 **같은 커밋에서** 함께 고쳐야 한다.

**이미지는 CI가 만든다. EC2는 빌드하지 않고 `pull`만 한다.** `main`에 머지되면 GitHub Actions가
이미지를 GHCR에 올린다 — `seoulection-server`와 `seoulection-admin` 저장소가 각각 자기 이미지를 올린다.

```
ghcr.io/infinite-track/seoulection-api-server:{latest, sha-<커밋7자리>}
ghcr.io/infinite-track/seoulection-admin:{latest, sha-<커밋7자리>}
```

⚠️ **맥(arm64)에서 만든 이미지를 올리지 말 것** — x86_64 EC2에서 `exec format error`로 안 뜬다.
CI(x86_64)에서 빌드하면 자연히 해결되므로, 로컬 빌드 이미지를 배포에 쓰지 않는다.

### EC2에서

```bash
docker login ghcr.io -u <github-id>            # read:packages 권한 PAT. 최초 1회
cp .env.example .env && vi .env                # 필수: POSTGRES_PASSWORD · JWT_SECRET · AILABTOOLS_API_KEY · API_IMAGE_TAG · ADMIN_IMAGE_TAG
docker compose -f docker-compose-prod.yml pull
docker compose -f docker-compose-prod.yml up -d
```

- ⚠️ 필수 환경변수가 하나라도 비면 **compose가 기동 전에 멈춘다**(`:?`). 의도된 것 — 빈 비밀번호로 뜨는 것보다 낫다.
- ⚠️ `POSTGRES_PASSWORD`는 **볼륨이 비어 있을 때 한 번만** 적용된다. 기존 볼륨엔 무시되므로 `ALTER USER`로 직접 바꿔야 한다.
- ⚠️ `JWT_SECRET`이 배포마다 바뀌면 **전 사용자가 강제 로그아웃된다.** 한 번 만들어 `.env`에 고정 보관.

### HTTPS (Caddy)

외부에서 들어오는 유일한 경로는 **Caddy(80·443)**다. `api.myseoulection.com`으로 붙고,
Let's Encrypt 인증서는 Caddy가 자동 발급·갱신한다. 도메인을 바꾸려면 `.env`의 `API_DOMAIN`
(기본값 `api.myseoulection.com`).

```bash
curl -I https://api.myseoulection.com/api/v1/skin/analyze   # 401이면 정상 — 전 경로가 살아있다는 뜻
docker compose -f docker-compose-prod.yml logs caddy        # 인증서 발급 상태
```

- 🔴 **80번 포트를 닫지 말 것.** ACME HTTP-01 챌린지가 쓴다 — 닫으면 발급도 갱신도 실패하고,
  갱신 실패는 인증서가 만료되는 **60일 뒤에야** 드러난다.
- 🔴 **api-server의 8080을 다시 퍼블리시하지 말 것.** 이유는 둘이다.
  (1) **그 문은 평문이다** — 로그인 비밀번호와 `Authorization: Bearer` 토큰이 그대로 지나간다.
  (2) 앱이 `SERVER_FORWARD_HEADERS_STRATEGY=framework`로 `X-Forwarded-*`를 **누가 붙였는지 검증 없이**
  신뢰한다(`ForwardedHeaderFilter`는 신뢰 프록시 목록이 없다). 프록시를 우회하는 문이 있으면 그 값이 위조된다.
  ⚠️ 단 **지금 그 값을 읽는 코드는 없다** — 분석 호출 한도는 IP가 아니라 **userId 기준**이고
  (`SkinAnalysisService`의 `analyze:user:{id}`), `getRemoteAddr()`는 `src/main`에 한 번도 안 나온다.
  즉 "지금 뚫려 있다"가 아니라 **"나중에 IP·접속기록·스킴 판정을 넣는 사람이 뒷문을 알 도리가 없다"**가 정확하다.
- ⚠️ 인증서는 `prod-caddy-data` 볼륨에 있다. 지우면 재발급이 필요하고 **동일 도메인 주당 5개 한도**에
  걸리면 일주일간 HTTPS가 막힌다.

### 로컬 compose와 결정적으로 다른 점

| | 로컬 | 운영 |
|---|---|---|
| 이미지 | 전부 `build` | GHCR `pull` (`recommendation-server`만 `build`) |
| 퍼블리시 포트 | DB 3개 + 앱 3개 | **caddy 80·443 둘뿐**(api-server 8080도 안 연다) |
| Postgres | `trust`(비번 없음) | 비밀번호 필수 |
| `SPRINGDOC_ENABLED` | true | **false**(스펙 전체가 노출된다) |

🔴 **어드민(8081)은 퍼블리시하지 않는다 — 어드민에 인증이 없다**(`starter-security` 미포함).
퍼블리시하면 URL만 아는 누구나 설문 마스터를 수정할 수 있다. 접속은 SSH 터널로:

```bash
# ⚠️ localhost:8081 로는 안 된다 — 어드민은 호스트 포트를 안 열어서 EC2에서도 그 주소는 죽어 있다.
#    컨테이너 IP로 직접 터널을 뚫는다(-L 의 목적지는 EC2 쪽에서 닿는 주소면 된다).
IP=$(ssh <EC2> "docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' seoulection-admin-server")
ssh -N -L 8081:$IP:8081 <EC2>       # 브라우저에서 http://localhost:8081
```

인증을 붙이기 전까지 `docker-compose-prod.yml`의 admin-server에 `ports:`를 되살리지 말 것.

### 관측 (Prometheus + Grafana) — 2026-08-12 추가

지표는 **api-server의 9091**(관리 포트)에서 나온다. 🔴 **8080이 아니다** — 8080은 Caddy가 인터넷에
프록시하는 포트라 actuator를 얹지 않았다. `management.server.port`를 8080으로 맞추면 **앱이 기동을 거부한다**
(`SecurityConfig`의 가드 — 그 설정은 관리 체인의 permitAll을 전 API에 적용시킨다). 상세는 `.claude/rules/likely-mistakes.md` #27.

🔴 **Prometheus·Grafana·cadvisor·node-exporter는 퍼블리시하지 않는다.** Prometheus엔 인증이 없고
Grafana 기본 자격증명은 admin/admin이다. 접속은 어드민과 같은 SSH 터널:

```bash
IP=$(ssh <EC2> "docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' seoulection-grafana")
ssh -N -L 3000:$IP:3000 <EC2>       # 브라우저에서 http://localhost:3000
```

⚠️ **`deploy.sh`의 `SERVICES` 배열에 이 넷을 넣지 말 것** — 넣으면 Grafana가 안 떴다는 이유로
멀쩡한 api-server 배포가 롤백된다. 최초 1회만 손으로 띄우고 `restart: unless-stopped`에 맡긴다:

```bash
docker compose -f docker-compose-prod.yml up -d prometheus grafana cadvisor node-exporter
```

⚠️ `.env`에 **`GRAFANA_ADMIN_PASSWORD`가 없으면 compose가 기동 전에 멈춘다**(의도된 것).
⚠️ 4GB·**스왑 없음**에 컨테이너가 넷 늘어난다(mem_limit 합 768MB). 올리기 전 `free -m`으로 여유를 볼 것.

### 롤백

`.env`의 `API_IMAGE_TAG`를 `sha-<커밋7자리>`로 바꾸고 `pull` + `up -d`. **배포도 같은 절차다** — 그 한 줄이
배포 버튼이자 "이 버전을 이때 올렸다"는 기록이다.

⚠️ **이미지 태그에는 기본값이 없다**(`:?`, 2026-08-07). 비우면 compose가 기동 전에 멈춘다 — 의도된 것이다.
`latest`로 폴백하면 배포 시점의 내용은 SHA 태그와 똑같지만 **그 이름의 뜻이 계속 바뀐다**:
돌아갈 버전을 부를 이름이 없어 롤백이 막히고("지금 뜬 게 어느 커밋인가"에도 답할 수 없다),
인스턴스를 다시 만들면 검증된 조합이 재현되지 않는다. DB 백업이 없는 동안은 롤백이 사실상 유일한 복구 수단이다.

`ADMIN_IMAGE_TAG`는 아직 `latest`다 — 형제 저장소 CI가 올려서 SHA를 모른다. 고정하는 것이 남은 일.

### 아직 없는 것 (배포 전 확인)

Mongo/Redis 인증(포트 미공개로 대체) ·
DB 백업의 **원격 보관**(백업은 뜨지만 인스턴스 루트 EBS 안이라 인스턴스를 잃으면 같이 사라진다 — S3 업로드가 다음 과제).

---

