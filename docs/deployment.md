# AWS 배포 가이드

청년핏(YouthMate)을 AWS 콘솔에서 직접 만들어 올리고, 쓰지 않을 때 남김없이 지우는 순서를 정리한다. 지원·면접 기간에만 공개하는 운영이라 **만드는 순서만큼 지우는 순서가 중요하다.**

기준일 2026-12-16 · 관련 문서: [아키텍처](architecture.md) · [설계 결정 기록](adr/README.md)

금액은 서울 리전 기준 추정이며 데이터 전송료, OpenAI 사용료, 도메인 비용은 뺐다. 만들기 전에 AWS 요금 계산기로 다시 확인한다.

## 1. 구성

```mermaid
flowchart LR
  user["사용자"] --> alb["로드밸런서 (ALB)"]
  subgraph vpc["기본 VPC (서울)"]
    alb --> app["앱 컨테이너 (ECS, EC2 1대)"]
    app --> redis["Redis (같은 EC2)"]
    app --> rds[("RDS PostgreSQL 17")]
  end
  ecr["ECR 이미지"] -.-> app
  ssm["SSM 파라미터 (비밀 값)"] -.-> app
```

| 항목 | 선택 | 이유 |
|---|---|---|
| 서버 | `c7i-flex.large` 1대 (x86, 4GB) | 앱 컨테이너 2개가 잠시 함께 떠야 하는 무중단 배포. 로컬 컨테이너 측정(2026-12-15, 동시 요청 10건)에서 512MiB 제한은 메모리 부족으로 종료되고 768MiB 제한은 최대 604MiB를 썼다 |
| 컨테이너 관리 | ECS on EC2, 서비스 1개(태스크 1) | 배포 중 새 태스크가 정상이 된 뒤 이전 태스크를 내린다 |
| 네트워크 | 기본 VPC, 서버는 공용 서브넷 | NAT Gateway(시간당 과금)를 쓰지 않는다 |
| DB | RDS PostgreSQL 17, 단일 AZ, `db.t4g.micro`, 암호화 | 자동 백업, 서버를 지워도 데이터 유지 |
| Redis | EC2에 직접 띄운 컨테이너 | 앱 태스크마다 두면 배포 중 로그인 토큰이 갈라진다. 한 곳을 공유한다 |
| 화면 | 앱 jar에 포함 | 화면과 API가 같은 주소라 CORS 설정이 필요 없다 |
| 비밀 값 | SSM 파라미터 스토어(SecureString) | 이미지와 저장소에 비밀 값을 넣지 않는다 |
| 서버 접속 | SSM 세션(SSH 포트 닫음) | 열린 포트를 줄인다 |

### 월 비용 추정 (켜 두는 동안)

| 항목 | 추정 |
|---|---|
| EC2 `c7i-flex.large` | 약 $70 |
| 로드밸런서 | 약 $17 |
| 공인 IPv4 3개 (ALB 2 + EC2 1, 개당 $3.65) | 약 $11 |
| RDS `db.t4g.micro` + 20GB | 약 $21 |
| EBS, 로그, 이미지 저장 | 약 $5 |
| **합계** | **약 $125 (하루 약 $4)** |

## 2. 만들기 전에

- **예산 알람부터:** Billing → Budgets에서 월 예산(예: $50)과 80% 알림을 만든다. 리소스 하나라도 만들기 전에 한다.
- **크레딧 확인:** Billing → Credits에서 잔액과 만료일을 본다.
- **EC2 종류 확인:** 무료 플랜에서는 일부 인스턴스 종류만 만들 수 있다. 서버를 만드는 단계에서 막히면 유료 플랜 전환 여부를 정한다.
- **리전:** 서울(`ap-northeast-2`) 하나만 쓴다. 콘솔 오른쪽 위 리전을 반드시 확인한다. 다른 리전에 만들면 지울 때 놓친다.
- **이름 규칙:** 모든 리소스 이름과 태그에 `youthmate`를 붙인다. 삭제할 때 태그로 검색한다.

## 3. 만드는 순서

각 단계 끝의 **확인**을 통과하면 다음으로 간다. "(과금 시작)"은 이 단계부터 요금이 나가는 것이다.

### 3.1 네트워크와 보안 그룹

기본 VPC를 그대로 쓴다. 보안 그룹 3개를 만든다.

| 이름 | 들어오는 연결 |
|---|---|
| `youthmate-alb` | 80, 443 ← 인터넷 전체 |
| `youthmate-ecs` | 32768–65535 ← `youthmate-alb` (컨테이너 동적 포트) |
| `youthmate-rds` | 5432 ← `youthmate-ecs` |

SSH(22)는 열지 않는다. 확인: 보안 그룹 3개가 보이고 `youthmate-ecs`에 인터넷 전체를 허용한 규칙이 없다.

### 3.2 RDS (과금 시작)

- 엔진 PostgreSQL 17, 템플릿은 개발/테스트, 단일 AZ, 인스턴스 `db.t4g.micro`
- 초기 데이터베이스 이름 `youthmate`(비우면 DB가 만들어지지 않는다)
- 스토리지 gp3 20GB, **암호화 켜기**, 자동 백업 보존 1일(무료 플랜의 상한이며 처리방침의 "최대 7일" 안이다. 유료 플랜에서는 7일까지 늘릴 수 있다), 삭제 방지는 꺼 둔다(지울 때 먼저 꺼야 한다)
- 퍼블릭 액세스 **아니요**, 보안 그룹 `youthmate-rds`
- 마스터 비밀번호는 자체 관리로 정하고 본인의 비밀번호 앱에 저장한다. 문서나 대화에 적지 않는다(AWS 관리형 비밀번호를 고르면 값을 읽어 SSM에 옮길 수 없고 Secrets Manager 요금이 생긴다).

확인: 상태가 "사용 가능"이고 엔드포인트가 나온다. pgvector 지원 여부는 서버를 만든 뒤 3.7에서 확인한다.

### 3.3 비밀 값 저장

Systems Manager → 파라미터 스토어에 표준 계층, **SecureString**(기본 `aws/ssm` 키)으로 만든다. 일반 String은 콘솔에 값이 그대로 보이므로 9개 모두 SecureString으로 통일한다. 이름은 `/youthmate/<변수명>`.

| 변수 | 내용 |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<RDS 엔드포인트>:5432/youthmate` |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | RDS 마스터 계정 |
| `YOUTHMATE_JWT_SECRET` | `openssl rand -base64 32`로 새로 만든 값(로컬 값을 재사용하지 않는다). 모든 태스크가 같은 값 |
| `SPRING_AI_OPENAI_APIKEY` | OpenAI 키 (OpenAI 콘솔에서 월 예산 한도를 함께 설정) |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | Gmail 계정과 앱 비밀번호 |
| `YOUTHMATE_YOUTHCENTER_APIKEY`, `YOUTHMATE_GOV24_SERVICEKEY` | 공공 API 키 |

비밀 값이 아닌 `SPRING_PROFILES_ACTIVE=prod`, `APP_DOMAIN`, `SPRING_DATA_REDIS_HOST`는 태스크 정의에 직접 적는다. 확인: 파라미터 9개가 보인다.

### 3.4 IAM 역할

- **서버용**(신뢰 대상: EC2): `AmazonEC2ContainerServiceforEC2Role`, `AmazonSSMManagedInstanceCore` 정책(AWS 관리형이라 범위가 넓다. 서버는 SSH를 닫고 SSM으로만 접속한다)
- **태스크 실행용**(신뢰 대상: Elastic Container Service Task): `AmazonECSTaskExecutionRolePolicy`와, `/youthmate/*` 파라미터 읽기(`ssm:GetParameters`)만 허용한 정책. 파라미터는 기본 `aws/ssm` 키로 암호화하므로 별도 KMS 권한이 필요 없다.

### 3.5 이미지 저장소(ECR)

비공개 저장소 `youthmate`를 만들고 태그 변경 불가(Immutable)로 둔다. 이미지는 x86(`linux/amd64`)이어야 한다. 현재는 직접 빌드해 올린다(4장에 자동화 방안). 저장소 루트에서 실행한다.

올리는 자격은 루트가 아니라 배포 전용 IAM 사용자(콘솔 접근 없음, 정책 `AmazonEC2ContainerRegistryPowerUser`만)의 액세스 키를 `aws configure`로 넣어 쓴다. 이 사용자는 이미지만 올릴 수 있고, 태스크 정의와 서비스 갱신은 콘솔에서 한다.

```bash
aws ecr get-login-password --region ap-northeast-2 | docker login --username AWS --password-stdin <계정 ID>.dkr.ecr.ap-northeast-2.amazonaws.com
docker buildx build --platform linux/amd64 -t <계정 ID>.dkr.ecr.ap-northeast-2.amazonaws.com/youthmate:<커밋 해시> --push .
```

Dockerfile의 빌드 단계는 `--platform=$BUILDPLATFORM`이라 jar와 화면은 빌드하는 맥의 CPU로 만들고, 실행 이미지만 x86으로 받는다. M2 맥(Colima 2 CPU·2GB)에서 x86 이미지 빌드는 약 30초다. 확인: 저장소에 이미지 태그가 하나 보인다.

### 3.6 ECS 클러스터와 서버 (과금 시작)

- ECS 클러스터 `youthmate`를 만들고 인프라는 Fargate와 자체 관리형 EC2 인스턴스 조합을 고른다(Fargate는 쓰지 않는다. 관리형 인스턴스 방식은 이 구성과 다르다). 인스턴스 `c7i-flex.large`, 최소·최대 1대, 공용 서브넷, 공용 IP 켜기, 보안 그룹은 `default`를 빼고 `youthmate-ecs`만, 서버용 역할을 연결한다. 컨테이너 인사이트는 켜지 않는다.
- 서버가 "활성"이 되면 SSM 세션으로 접속해 Redis를 띄운다. 서버 안의 도커 브리지 주소에만 열어 두고, 재부팅에도 다시 뜨게 한다.

```bash
sudo docker run -d --name redis --restart always -p 172.17.0.1:6379:6379 redis:8.8.4-alpine
```

앱 컨테이너는 이 주소(`172.17.0.1`)로 Redis에 접속한다. Redis에는 영속 설정이 없어서 서버가 교체되면 로그인 토큰이 사라지고 사용자는 다시 로그인한다. 확인: ECS 콘솔의 컨테이너 인스턴스에 서버 1대가 "활성"으로 보이고, SSM 세션에서 `docker ps`에 redis가 보인다.

### 3.7 데이터 올리기

로컬 DB 사본에서 사용자 데이터와 개발용 시드를 지운 뒤 RDS에 복원한다. 앱을 띄우기 **전에** 한다. 스키마 이력(`flyway_schema_history`)까지 복원하면 앱은 "마이그레이션 없음"으로 시작한다.

1. **pgvector 확인:** 아래 접속 통로로 RDS에 접속해(로컬에는 `brew install libpq`의 `psql`을 쓴다) `SELECT name, default_version FROM pg_available_extensions WHERE name = 'vector';`를 실행한다. 결과가 없으면 여기서 멈추고 RDS 엔진 버전을 조정한다. RDS PostgreSQL 17.12에서는 지원된다.
2. **사본 만들기:** 로컬에서 임시 DB `youthmate_deploy`에 원본을 복사한 뒤 `scripts/deploy/clean-for-deploy.sql`을 실행한다(원본 DB에서는 실행되지 않도록 막혀 있다).
3. **접속 통로:** RDS는 비공개라 SSM 포트 포워딩으로 서버를 거쳐 접속한다(로컬에 Session Manager 플러그인 필요).

```bash
aws ssm start-session --target <EC2 인스턴스 ID> \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters '{"host":["<RDS 엔드포인트>"],"portNumber":["5432"],"localPortNumber":["15432"]}'
```

4. **복원:** 다른 터미널에서 사본을 덤프해 `localhost:15432`로 복원한다. 덤프는 서버와 같은 17 버전으로 만들기 위해 로컬 DB 컨테이너 안의 `pg_dump`를 쓴다. 로컬 소유자 롤이 RDS에 없으므로 소유자·권한 정보는 빼고, 중간에 실패하면 전부 되돌리도록 한 트랜잭션으로 복원한다.

```bash
docker exec youthmate-postgres sh -c 'pg_dump -Fc --no-owner --no-acl -U "$POSTGRES_USER" -d youthmate_deploy' > youthmate.dump
pg_restore --no-owner --no-acl --single-transaction --exit-on-error -h localhost -p 15432 -U <RDS 마스터 계정> -d youthmate youthmate.dump
```

   `password authentication failed`가 나오면 RDS 수정 화면에서 마스터 비밀번호를 새로 정하고, 파라미터 `SPRING_DATASOURCE_PASSWORD`도 같은 값으로 바꾼다.

5. **확인:** 사용자 0행, 정책·임베딩·서류 캐시 수가 사본과 같다(2026-12-15 로컬 사본 기준 정책 5,688, 임베딩 5,672, 서류 분리 1,964, 질문 문장 707). 덤프 파일에는 정책 데이터만 있지만 확인이 끝나면 지운다.

### 3.8 로드밸런서 (과금 시작)

- 대상 그룹: 유형 인스턴스, HTTP, 상태 확인 경로 `/actuator/health/readiness`, 간격 15초·정상 2회·비정상 3회, 등록 취소 지연 30초(기본값은 30초 간격·정상 5회·지연 300초라 정상 판정과 배포가 늦다). 대상은 등록하지 않는다(ECS가 한다).
- ALB: 인터넷 경계, 서로 다른 AZ의 서브넷 2개(**서버가 있는 AZ를 반드시 포함**, 로드밸런서는 선택한 AZ의 대상으로만 보낸다. AZ마다 공인 IP 요금이 붙으므로 2개만), 보안 그룹 `youthmate-alb`, 80 리스너 → 위 대상 그룹

확인: ALB 상태가 "활성"이고 DNS 이름이 나온다.

### 3.9 태스크 정의와 서비스

- CloudWatch 로그 그룹 `/ecs/youthmate`를 먼저 만들고 **보존 기간을 30일**로 정한다(개인정보 처리방침의 약속과 같다. 실행 역할에는 로그 그룹을 만들 권한이 없다).
- 시작 유형 EC2, 네트워크 모드 **bridge**, 컨테이너 포트 8080 → 호스트 포트 0(동적)
- 태스크 0.5 vCPU·1GB, 컨테이너 메모리 하드 제한 1GB(측정 최소 768MiB에 여유). 배포 중 태스크 2개가 함께 떠도 서버(2 vCPU)에 들어간다. 이미지는 ECR 주소
- 태스크 실행 역할은 3.4의 실행용 역할, 태스크 역할은 없음(앱이 AWS API를 부르지 않는다)
- 로그 설정에서 `awslogs-create-group` 옵션은 뺀다(콘솔 기본값으로 들어가며 로그 그룹 생성 권한을 요구한다. JSON 편집으로 지운다)
- 환경 변수: `SPRING_PROFILES_ACTIVE=prod`, `APP_DOMAIN=<ALB DNS 이름>`(도메인을 붙이기 전 임시 값), `SPRING_DATA_REDIS_HOST=172.17.0.1`
- 비밀 값: 3.3의 파라미터를 `secrets`로 연결
- 서비스: 용량 공급자는 클러스터 기본값, 원하는 태스크 1, 롤링 배포 최소 정상 100%·최대 200%, 배포 회로 차단기와 롤백 켜기, 기존 ALB·리스너·대상 그룹 연결, **상태 검사 유예 기간 180초**. 이 서버에서 기동은 약 60초(로컬 약 20초)이고, 유예가 짧으면 정상 판정 전에 비정상으로 보고 태스크를 하나 더 띄운다.

확인: 태스크가 "실행 중"이고 대상 그룹의 상태가 "정상"이다. 로그에 `Started YouthmateApplication`이 보이고, ALB 주소에 `curl`로 `/`와 `/actuator/health/readiness`가 200을 준다. Redis 접속은 로그인으로 확인하는데, 도메인 전에는 브라우저 쿠키가 동작하지 않으므로 5장의 확인에서 함께 본다.

## 4. 이미지 올리기와 배포

현재 CI(GitHub Actions)는 테스트, 프런트 빌드, 이미지 빌드(푸시 없음)까지 한다. 이미지는 3.5의 명령으로 직접 올리고, 새 버전은 새 태스크 정의 리비전을 만들어 서비스를 갱신해 배포한다. 롤백은 이전 리비전으로 서비스를 갱신하는 것이다.

새 리비전에서는 컨테이너 이미지 태그를 새 커밋 해시로 바꿨는지 확인한다. 환경 변수만 바꾼 리비전은 예전 이미지를 그대로 쓴다. 배포 뒤에는 화면 번들 이름으로 반영을 확인한다. 아래 결과가 로컬 `npm run build`의 `dist/assets/index-*.js` 이름과 같으면 새 이미지가 떠 있는 것이다.

```bash
curl -s https://www.<도메인>/ | grep -o 'index-[^"]*\.js'
```

자동화 방안: GitHub Actions가 OIDC로 AWS 역할을 받아(장기 키 없이) ECR에 푸시하고 서비스를 갱신한다. 이미지 태그는 커밋 해시로 남긴다. 아직 구현하지 않았다.

## 5. 도메인 붙이기 (마지막)

도메인 없이도 3장까지 만들 수 있다. 다만 로그인 쿠키(`Secure`)와 브라우저 기능이 HTTPS를 요구해서, **브라우저에서의 전체 확인은 HTTPS를 붙인 뒤**에 한다. 그 전에는 `curl`로 상태 확인과 화면 경로 응답만 본다.

1. 도메인을 구입한다(자동 갱신은 끈다). 주소는 `www.<도메인>`을 쓴다.
2. ACM에서 `www.<도메인>` 인증서를 요청하고, 안내하는 CNAME 레코드를 도메인 업체 DNS에 추가해 검증한다.
3. ALB에 443 리스너(인증서 연결, 대상 그룹 전달)를 추가하고 80은 443으로 리디렉션한다.
4. 도메인 업체 DNS에서 `www`를 ALB의 DNS 이름으로 CNAME 연결한다.
5. 태스크 정의의 `APP_DOMAIN`을 `www.<도메인>`으로 바꿔 새 리비전으로 배포한다(메일 링크가 이 값을 쓴다).

확인: 브라우저에서 가입 → 메일의 인증 링크 → 로그인 → 새로고침 후 로그인 유지 → 판정 목록까지 된다. 메일 링크가 `https://www.<도메인>/…`이어야 한다.

## 6. 운영 중 켜는 것

수집·AI 기능은 기본이 꺼져 있다. 필요한 것만 태스크 정의의 환경 변수로 켠다.

| 환경 변수 | 용도 |
|---|---|
| `YOUTHMATE_YOUTHCENTER_SYNC_ENABLED`, `YOUTHMATE_GOV24_SYNC_ENABLED`, `YOUTHMATE_BOKJIRO_SYNC_ENABLED` | 매일 04:00 수집 |
| `YOUTHMATE_AISEARCH_ENABLED` | AI 검색 (운영 DB에 임베딩이 있어야 결과가 나온다. 3.7의 덤프에 함께 옮겨진다. 꺼져 있으면 AI 검색은 "지금은 쓸 수 없습니다"만 돌려준다) |

수집은 공공 API에서 AWS 주소로의 호출이 되는지 먼저 확인한 뒤 켠다. 서류 분리(`YOUTHMATE_STRUCTURING_ENABLED`)와 질문 문장 다듬기(`YOUTHMATE_QUESTIONTEXT_ENABLED`)는 유료 AI 호출이라 꺼 둔다. 꺼져 있어도 이미 만든 결과는 읽고, 새로 수집한 정책은 규칙 기반 문장으로 보여준다.

## 7. 지우는 순서

의존 관계 때문에 **아래 순서**를 지킨다. 지운 뒤 7.1의 잔여 확인을 반드시 한다.

1. **스냅샷 필요 여부 결정:** 다시 올릴 때 데이터를 이어가려면 RDS 수동 스냅샷을 만든다. 스냅샷에는 사용자 데이터가 들어가고 삭제할 때까지 저장 요금이 나가며, 개인정보 처리방침의 백업 보존 기간(7일)을 넘기지 않아야 하므로, 이어갈 계획이 없으면 만들지 않는다.
2. ECS 서비스 삭제(원하는 태스크 0으로 줄인 뒤 삭제)
3. ECS 클러스터 삭제. 클러스터를 만들 때 함께 생긴 오토 스케일링 그룹·시작 템플릿·용량 공급자·CloudFormation 스택이 남아 있지 않은지 7.1에서 확인하고, 남아 있으면 직접 지운다. 서버(EC2)가 종료됐는지 확인한다.
4. 로드밸런서 삭제 → 대상 그룹 삭제
5. RDS 삭제: 삭제 방지가 꺼져 있는지 확인, "최종 스냅샷 만들지 않음", "자동 백업 삭제" 선택
6. ECR 이미지·저장소 삭제
7. CloudWatch 로그 그룹 삭제
8. SSM 파라미터 삭제(`/youthmate/*`)
9. 보안 그룹 삭제: `youthmate-rds` → `youthmate-ecs` → `youthmate-alb` 순서(서로 참조하므로). 로드밸런서의 네트워크 인터페이스가 늦게 사라져 삭제가 잠시 막힐 수 있다.
10. IAM 역할·정책 삭제(자동화를 만들었다면 GitHub OIDC 공급자와 역할도)
11. 도메인: 자동 갱신 꺼짐 확인, DNS 레코드 삭제

### 7.1 지운 뒤 잔여 확인

| 위치 | 볼 것 |
|---|---|
| EC2 → 인스턴스 | 종료됨 상태만 남음 |
| EC2 → 볼륨 | 사용 가능(분리됨) 볼륨 0개 |
| EC2 → 탄력적 IP, 네트워크 인터페이스 | 0개 |
| EC2 → 오토 스케일링 그룹, 시작 템플릿 | `youthmate` 관련 0개 |
| CloudFormation → 스택 | `youthmate` 관련 0개 |
| 로드밸런서, 대상 그룹 | 0개 |
| RDS → 데이터베이스, 스냅샷(수동·자동 백업) | 0개. 수동 스냅샷에는 사용자 데이터가 있어 7일 안에 지운다 |
| CloudWatch → 로그 그룹 | `youthmate` 관련 0개 |
| Cloud Map → 네임스페이스 | `youthmate` 관련 0개 |
| Billing → Bills | 다음 날 같은 서비스의 새 요금이 늘지 않음 |

예산 알람은 지우지 않고 유지한다.

## 8. 하룻밤 멈췄다가 다시 켜기

지우지 않고 요금만 줄이는 방법이다. 데이터는 RDS에 그대로 남는다. 서버를 끄면 Redis가 사라져 사용자는 다시 로그인한다.

| 리소스 | 멈추는 동안 | 효과 |
|---|---|---|
| 서버(EC2) | 종료 | 하루 약 $2.3 절감 |
| RDS | 일시 중지 | 하루 약 $0.7 절감, 저장 요금(약 $2.3/월)은 계속 나간다. 7일이 지나면 AWS가 자동으로 다시 켠다 |
| 로드밸런서·공인 IP | 그대로 | 하루 약 $0.8. 중지 기능이 없고, 지우면 DNS 이름이 바뀌어 `APP_DOMAIN`과 도메인 연결을 다시 해야 한다 |

멈추면 하루 약 $4가 약 $0.9로 줄어든다. 며칠 이상 멈출 때는 7장으로 지우고 다시 만드는 편이 낫다.

### 8.1 멈추는 순서

1. **ECS 서비스:** ECS → 클러스터 `youthmate` → 서비스 → 업데이트에서 원하는 태스크를 `0`으로 바꾼다.
2. **서버:** EC2 → 오토 스케일링 그룹(`youthmate` 관련)에서 최소·원하는 용량을 `0`으로 바꾼다. 용량 공급자의 관리형 스케일링이 켜져 있으면 서버가 저절로 내려가기도 하지만, 직접 `0`으로 두는 쪽이 확실하다.
3. **RDS:** RDS → 데이터베이스 → 작업 → 일시 중지(임시).

확인: EC2 인스턴스가 "종료됨", RDS 상태가 "중지됨"이다. 다음 날 Billing → Bills에서 EC2·RDS 시간당 요금이 늘지 않는지 본다.

### 8.2 다시 켜는 순서

1. RDS를 시작하고 "사용 가능"이 될 때까지 기다린다(5~10분).
2. 오토 스케일링 그룹의 최소·원하는 용량을 `1`로 바꾼다. ECS 콘솔의 컨테이너 인스턴스에 서버 1대가 "활성"으로 보일 때까지 기다린다.
3. 새 서버의 인스턴스 ID는 이전과 다르다. SSM 세션으로 접속해 Redis를 다시 띄운다(3.6과 같은 명령).

```bash
sudo docker run -d --name redis --restart always -p 172.17.0.1:6379:6379 redis:8.8.4-alpine
```

4. ECS 서비스의 원하는 태스크를 `1`로 바꾼다. 기동에 약 60초가 걸린다.

확인: 대상 그룹의 상태가 "정상"이고, ALB 주소(또는 도메인)에서 `/actuator/health/readiness`가 200을 주고, 로그인이 된다. RDS 접속 통로(3.7)를 쓸 때는 서버의 인스턴스 ID가 바뀐 점에 주의한다.
