# 자동 배포 (GitHub Actions → AWS SSM → EC2)

`main`에 머지되면 GitHub Actions가 두 서버 이미지를 GHCR에 올린 뒤 AWS SSM으로 EC2에 명령을 보내 배포한다. **SSH를 쓰지 않으므로
보안 그룹에 인바운드 포트를 열지 않는다.**

```
main 머지
  → ci.yml       테스트 + api/recommendation 이미지 빌드 → GHCR (서비스별 sha-<7자리>, latest)
  → deploy.yml   서비스별 태그 계산 → 두 이미지 대기 → OIDC로 IAM 역할 위임 → SSM Send-Command
                    → EC2: git 동기화 → deploy/deploy.sh
                        → backup.sh (실패 시 중단) → 두 태그 교체 → pull → up -d --wait
                        → 실패하면 이전 태그로 자동 롤백
```

## 파일

| 파일 | 역할 |
|---|---|
| `deploy/backup.sh` | Postgres + Mongo 덤프. 종료코드·gzip 무결성·최소 크기를 검사한다 |
| `deploy/deploy.sh` | 배포 본체. EC2에서 실행된다 |
| `.github/workflows/deploy.yml` | 트리거. SSM으로 위 스크립트를 호출한다 |

---

# 설치 (최초 1회)

## 1단계. EC2 준비

⚠️ **이 인스턴스는 Ubuntu AMI다 → 기본 사용자가 `ubuntu`**(Amazon Linux의 `ec2-user`가 아니다).
아래 명령과 워크플로 기본값이 모두 `ubuntu` 기준이다. 다른 사용자로 운영한다면 저장소
Variables의 `EC2_USER`·`EC2_REPO_PATH`를 함께 바꿀 것.

```bash
# 백업 디렉터리 — 스크립트를 ubuntu 사용자로 실행하므로 소유자를 맞춘다
sudo mkdir -p /var/backups/seoulection
sudo chown ubuntu:ubuntu /var/backups/seoulection

# 🔴 이미지 태그 세 줄 추가 (compose가 :? 라 없으면 기동 전에 멈춘다)
cd ~/seoulection-server
grep -q '^API_IMAGE_TAG=' .env             || echo "API_IMAGE_TAG=sha-e45e3ef"             >> .env
grep -q '^RECOMMENDATION_IMAGE_TAG=' .env || echo "RECOMMENDATION_IMAGE_TAG=sha-e45e3ef" >> .env
grep -q '^ADMIN_IMAGE_TAG=' .env          || echo "ADMIN_IMAGE_TAG=latest"                >> .env
```

### 비공개 저장소 접근 — 배포 키(필수)

🔴 **원격이 HTTPS면 `git fetch`가 자격증명을 물어보고 멈춘다.** GitHub은 비밀번호 인증을
폐지했으므로 무엇을 입력해도 실패한다(2026-08-07 실제로 겪음). 배포는 사람이 없는 상태로
도니, 이걸 안 고치면 배포가 타임아웃까지 매달린다.

PAT를 `credential.helper store`로 저장하는 방법도 있지만 **배포 키가 낫다** — 읽기 전용이고,
이 저장소에만 유효하고, 만료가 없고, 평문 토큰을 서버에 두지 않는다.

```bash
# ① EC2에서 키 생성 (패스프레이즈 없이 — 자동 배포는 입력할 사람이 없다)
ssh-keygen -t ed25519 -C "seoulection-ec2-deploy" -f ~/.ssh/id_ed25519_deploy -N ""
cat ~/.ssh/id_ed25519_deploy.pub
```

② GitHub 저장소 → Settings → **Deploy keys** → Add deploy key → 위 공개키 붙여넣기.
🔴 **"Allow write access"는 체크하지 않는다** — 배포는 읽기만 한다.

```bash
# ③ 그 키를 쓰도록 지정하고 원격을 SSH로 바꾼다
cat >> ~/.ssh/config << 'EOF'
Host github.com
  User git
  IdentityFile ~/.ssh/id_ed25519_deploy
  IdentitiesOnly yes
EOF
chmod 600 ~/.ssh/config

# 🔴 호스트 키를 미리 등록한다. 안 하면 첫 접속에서 "계속 연결할까요?"를 물어
#    자동 배포가 거기서 멈춘다 — 자동화를 깨뜨리는 전형적인 지점이다.
ssh-keyscan -t ed25519 github.com >> ~/.ssh/known_hosts

git -C ~/seoulection-server remote set-url origin git@github.com:Infinite-Track/seoulection-server.git
```

④ **비대화식 확인이 이 단계의 목적이다.** 아무것도 묻지 않고 통과해야 한다:

```bash
sudo -u ubuntu -H git -C ~/seoulection-server fetch origin && echo OK
```

⚠️ `sudo -u ubuntu -H`로 확인하는 이유: 배포가 그 형태로 실행된다. `-H`가 없으면 HOME이
root라 `~/.ssh/config`와 키를 못 찾아 실패한다.

## 2단계. IAM (AWS 콘솔 또는 CLI)

### 2-1. GitHub OIDC 공급자 등록

IAM → Identity providers → Add provider → OpenID Connect

- Provider URL: `https://token.actions.githubusercontent.com`
- Audience: `sts.amazonaws.com`

### 2-2. 배포용 역할 만들기 — 신뢰 정책

🔴 **`sub` 조건을 반드시 넣을 것.** 없으면 **아무 GitHub 저장소의 워크플로**가 이 역할을 위임받아
대연님 EC2에 명령을 보낼 수 있다. OIDC 사고의 대표 사례다.

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": {
      "Federated": "arn:aws:iam::<ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com"
    },
    "Action": "sts:AssumeRoleWithWebIdentity",
    "Condition": {
      "StringEquals": {
        "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
        "token.actions.githubusercontent.com:sub": "repo:Infinite-Track/seoulection-server:environment:production"
      }
    }
  }]
}
```

🔴 **`sub` 값이 `ref:refs/heads/main`이 아니라 `environment:production`인 이유** — deploy.yml의 job이
`environment: production`을 쓰기 때문이다. 환경을 쓰면 GitHub이 `sub` 클레임을 환경 기준으로 바꿔 발급한다.
워크플로에서 `environment:` 줄을 지우면 이 값도 `repo:Infinite-Track/seoulection-server:ref:refs/heads/main`으로
바꿔야 한다. **안 맞으면 `Not authorized to perform sts:AssumeRoleWithWebIdentity`로 실패한다.**

### 2-3. 같은 역할에 권한 정책

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ssm:SendCommand",
      "Resource": [
        "arn:aws:ec2:<REGION>:<ACCOUNT_ID>:instance/<INSTANCE_ID>",
        "arn:aws:ssm:<REGION>::document/AWS-RunShellScript"
      ]
    },
    {
      "Effect": "Allow",
      "Action": ["ssm:GetCommandInvocation", "ssm:ListCommandInvocations"],
      "Resource": "*"
    }
  ]
}
```

- `SendCommand`를 **그 인스턴스와 그 문서로만** 제한한다. 안 하면 계정의 모든 인스턴스에 임의 셸 실행이 된다.
- `GetCommandInvocation`은 리소스 단위 제한을 지원하지 않아 `*`다(AWS 제약).

### 2-4. EC2에 인스턴스 프로파일 붙이기

SSM 에이전트가 SSM에 등록되려면 인스턴스에 역할이 있어야 한다.

- IAM 역할 생성 (신뢰 주체: EC2) + 관리형 정책 **`AmazonSSMManagedInstanceCore`**
- EC2 콘솔 → 인스턴스 선택 → 작업 → 보안 → IAM 역할 수정 (재부팅 불필요)

확인:

```bash
aws ssm describe-instance-information --query "InstanceInformationList[].[InstanceId,PingStatus]" --output table
```

`Online`이 안 보이면 에이전트를 확인한다 (Amazon Linux 2023은 기본 설치):

```bash
# ⚠️ Ubuntu AMI는 SSM 에이전트를 snap으로 설치한다 → 서비스 이름이 다르다.
#    `amazon-ssm-agent.service` 를 찾으면 "could not be found"가 난다(2026-08-07 실제로 겪음).
sudo snap list amazon-ssm-agent
sudo systemctl status snap.amazon-ssm-agent.amazon-ssm-agent.service --no-pager

# snap list 에 없으면 설치한다
sudo snap install amazon-ssm-agent --classic && sudo snap start amazon-ssm-agent

# 등록이 안 되면 로그가 원인을 알려준다
sudo tail -30 /var/log/amazon/ssm/amazon-ssm-agent.log
```

## 3단계. GitHub 설정

Settings → Secrets and variables → Actions

| 종류 | 이름 | 값 |
|---|---|---|
| Secret | `AWS_DEPLOY_ROLE_ARN` | `arn:aws:iam::<ACCOUNT_ID>:role/<역할명>` |
| Secret | `EC2_INSTANCE_ID` | `i-0abc...` |
| Variable | `AWS_REGION` | `us-east-1` |
| Variable | `EC2_REPO_PATH` | (선택) 기본 `/home/ubuntu/seoulection-server` |
| Variable | `EC2_USER` | (선택) 기본 `ubuntu` |

**승인 게이트를 원하면** Settings → Environments → `production` → Required reviewers 지정.
그러면 머지 후 배포가 승인을 기다린다. (`environment: production`은 이미 워크플로에 있다.)

---

# 검증 순서 (이 순서를 지킬 것)

자동 트리거를 먼저 켜지 말고, 아래로 한 단계씩 올린다. 문제가 생겼을 때 원인이 한 곳으로 좁혀진다.

```bash
# ① 백업만 단독 실행 — 가장 위험이 낮고, 실패해도 아무것도 안 바뀐다
cd ~/seoulection-server && ./deploy/backup.sh
ls -lh /var/backups/seoulection

# ② 배포 스크립트를 손으로. 지금 떠 있는 것과 같은 태그를 주면 사실상 no-op이다
./deploy/deploy.sh sha-e45e3ef sha-e45e3ef

# ③ GitHub에서 수동 트리거 — Actions → Deploy → Run workflow
#    (OIDC·IAM·SSM 경로를 처음 통과시키는 단계다. 여기서 막히면 원인은 IAM이다)

# ④ 그 다음부터 push 자동 배포에 맡긴다
```

---

# 운영 메모

**롤백** — Actions → Deploy → Run workflow에서 `image_tag`에 옛 API 태그를 넣고,
필요하면 `recommendation_image_tag`에도 대응하는 추천 서버 태그를 넣는다.
EC2에서 직접 하려면 `./deploy/deploy.sh sha-<api커밋7자리> sha-<추천커밋7자리>`.

**배포 로그** — GitHub Actions의 "SSM으로 배포 실행" 스텝에 stdout/stderr가 그대로 찍힌다.
EC2에서 보려면 `sudo tail -f /var/log/amazon/ssm/amazon-ssm-agent.log`.

⚠️ **자동 롤백은 이미지만 되돌린다.** `ddl-auto=update`가 이미 적용한 DDL은 되돌리지 않는다.
그래서 배포 직전 백업이 필수 단계로 들어가 있다(백업 실패 = 배포 중단).

## 배포 성공 판정 — `/actuator/health`

`up -d --wait`은 컨테이너 healthcheck로 배포 성공을 판정한다. api-server의 healthcheck는
`curl -fsS http://localhost:8080/actuator/health`다(컨테이너 <b>안에서</b> 부르므로 8080 미퍼블리시와 무관).

전에는 "8080 포트가 열렸나"만 봤다. 스프링은 컨텍스트 초기화를 마친 뒤 포트를 열어서 근사치로는
쓸 만했지만, **DB에 못 붙어 모든 요청이 500인 상태도 통과**시켰다. actuator health는 DataSource·Mongo·Redis
연결까지 확인하므로 그 구멍이 막힌다(DOWN이면 503 → `curl -f`가 실패).

- 🔴 **`SecurityConfig`의 `/actuator/health` permitAll을 지우지 말 것.** 지우면 healthcheck가 401을 받아
  컨테이너가 영영 unhealthy가 되고, **앱이 멀쩡한데 배포가 롤백된다.** 그때 로그에는 "healthcheck 실패"만
  남아 원인을 앱에서 찾게 된다. 이 성질은 `SecurityBoundaryTest`가 지킨다.
- 🔴 **노출은 `health` 하나뿐이다**(`management.endpoints.web.exposure.include`). `env`·`beans`·`configprops`를
  추가하지 말 것 — 설정값과 빈 구조가 통째로 나간다.
- 응답은 `{"status":"UP"}` 한 줄이다(`show-details=never`). **어느 DB가 죽었는지는 안 나온다 — 로그로 본다.**
  이 엔드포인트의 목적은 진단이 아니라 판정이다.
- 외부에서는 Caddy가 `/actuator/*`를 **404**로 막는다(403이 아니라 404 — 존재를 알리지 않는다).

✅ **recommendation-server도 GHCR 이미지로 배포된다.** CI가
`ghcr.io/infinite-track/seoulection-recommendation-server:sha-<7자리>`를 만들고,
`deploy.sh`가 `RECOMMENDATION_IMAGE_TAG`를 갱신한 뒤 pull한다. EC2에서 소스를 빌드하지 않는다.

⚠️ **admin-server는 배포 대상에서 빠져 있다**(`deploy.sh`의 `SERVICES`). 포함하면 없는 이미지를
pull하다 배포 전체가 실패할 수 있어서다. 이미 떠 있는 컨테이너는 배포가 건드리지 않으므로 갱신되지 않고 남는다.
어드민을 켤 때 `SERVICES`에 추가하고 `ADMIN_IMAGE_TAG`를 실제 SHA로 고정할 것.

## HTTPS (Caddy)

🔴 **`caddy`는 `deploy.sh`의 `SERVICES`에 반드시 있어야 한다.** `up -d`는 거기 적힌 서비스만 기동하고,
api-server는 더 이상 8080을 퍼블리시하지 않으므로 caddy가 빠지면 **외부에서 닿을 경로가 하나도 없어진다.**
롤백 경로도 같은 배열을 쓴다.

⚠️ **인증서는 `prod-caddy-data` 볼륨에 산다.** 볼륨을 지우면 재발급이 필요하고,
Let's Encrypt는 동일 도메인 **주당 5개** 한도라 한 번 걸리면 일주일간 HTTPS가 막힌다.
`docker compose down -v`를 운영에서 쓰지 말 것(DB도 함께 날아간다).

⚠️ **caddy에는 healthcheck가 없다 — 의도적이다.** `deploy.sh`가 `up -d --wait`을 쓰는데,
ACME 발급은 DNS·레이트리밋 같은 외부 요인으로 실패할 수 있다. 헬스체크로 묶으면 그때마다 배포가
실패 판정되어 이미지 롤백이 도는데, 롤백해도 인증서 문제는 그대로다.
🔴 **그 대가로, 인증서 발급이 실패해도 배포는 "성공"으로 끝난다.** 배포 후 확인은 사람이 한다:

```bash
curl -I https://api.myseoulection.com/api/v1/skin/analyze    # 401이면 전 경로 정상
docker compose -f docker-compose-prod.yml logs caddy | tail
```

⚠️ **80번 포트를 SG에서 닫지 말 것.** ACME HTTP-01 챌린지가 쓴다. 닫으면 갱신이 실패하는데
**만료되는 60일 뒤에야 드러난다.**

⚠️ **단일 EC2라 배포마다 수십 초 API가 끊긴다.** 자동 배포라 그 시점을 고를 수 없다.
사용자가 늘면 배포 시간대를 제한하거나 컨테이너를 두 벌 띄우는 방식이 필요해진다.

⚠️ **백업은 인스턴스 루트 EBS 안에 있다.** 배포·DDL 사고는 막지만 **인스턴스 유실은 못 막는다.**
S3로 올리는 것이 다음 과제다(`aws s3 cp`를 `backup.sh` 끝에 한 줄 추가 + 인스턴스 역할에 S3 권한).
