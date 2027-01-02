# jjinbbang-server

찐빵(JJinBBang) **V2 백엔드**. 서비스 API와 어드민 API를 한 저장소에서 관리한다.

- Spring Boot 4.1.0 / Gradle 9.5.1 / Java 21
- 루트 패키지 `com.jjinbbang.server`

## 실행

```bash
DB_URL='jdbc:mysql://localhost:3306/jjinbbang?serverTimezone=UTC&characterEncoding=UTF-8' \
DB_USERNAME='jjinbbang' \
DB_PASSWORD='jjinbbang' \
./gradlew bootRun

./gradlew test
./gradlew build
```

## 데이터베이스와 Flyway

- MySQL 8.4 이상을 사용한다.
- 애플리케이션 시작 시 Flyway가 `src/main/resources/db/migration`의 미적용 SQL을 순서대로 실행한다.
- Hibernate는 `ddl-auto: validate`만 사용하며 테이블을 생성하거나 변경하지 않는다.
- 운영 DB 연결 정보는 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` 환경 변수로 주입한다.
- 이미 적용된 마이그레이션 파일은 수정하지 않고 다음 버전 파일을 추가한다.

Flyway 실행을 위한 별도 Docker Compose는 필요하지 않다. 로컬·CI 통합 테스트는
Testcontainers가 임시 MySQL을 생성하고, 홈랩에서는 배포된 MySQL을 데이터소스로 사용한다.

## 관리자 Authentik SSO

- 관리자 로그인은 Authentik OIDC Authorization Code flow를 사용한다.
- 회원가입, 비밀번호와 MFA는 Authentik에서만 관리한다.
- `jjinbbang-backoffice-admins` 그룹과 로컬 `admins.status=ACTIVE`를 모두
  만족해야 한다.
- 첫 로그인 시 `(issuer, subject)`로 `admins` 행을 만들고 이후 프로필과
  마지막 로그인 시각을 동기화한다.
- 브라우저에는 `JJINBBANG_ADMIN_SESSION` HttpOnly 쿠키만 저장하며 세션 본문은
  MySQL의 Spring Session 테이블에서 공유한다.
- 로그인 시작 경로는 `/oauth2/authorization/authentik`, 로그아웃은 CSRF
  토큰을 포함한 `POST /api/admin/auth/logout`이다.
- 각 관리자 API 요청에서 로컬 계정의 `ACTIVE` 상태와 OIDC ID Token 만료를
  다시 확인한다. 계정 비활성화는 즉시 세션을 폐기하고, Authentik 그룹 권한
  회수는 현재 ID Token 만료 시점에 강제 재로그인되어 반영된다.

`develop` 또는 `main` push가 검증을 통과하면 `linux/arm64` 관리자 API 이미지를
전체 Git SHA 태그로 게시한다. `develop`은 개발 배포용 후보 이미지만 게시한다.
`main`은 게시한 이미지의 digest와 ARM64 manifest를 확인하고, GitHub App 자격
증명이 구성된 경우에만 `prod` 대상 GitOps dispatch를 보낸다. 일시적 전송 실패는
최대 3회 재시도하며, 자격 증명이 없으면 이미지 게시를 유지하고 dispatch만 건너뛴다.
두 환경은 Authentik client/redirect URI, Secret, DB/schema를 분리해야 한다.

운영 환경에는 다음 값을 Secret과 ConfigMap으로 주입한다.

```text
AUTHENTIK_CLIENT_ID
AUTHENTIK_CLIENT_SECRET
AUTHENTIK_ISSUER_URI
AUTHENTIK_ADMIN_GROUP
ADMIN_LOGIN_SUCCESS_URI
```

OIDC는 `app.auth.oidc-enabled=true`인 운영 프로파일에서만 활성화된다. 값이 없는
로컬·테스트 환경에서도 관리자 API는 기본 거부된다. 로그인 성공 기본 경로는
`/api/admin/auth/me`이며, 프론트엔드 연동 시 `ADMIN_LOGIN_SUCCESS_URI`로
화면 경로를 지정할 수 있다.

## 사용자 토큰 인증

- 사용자 API(`/api/**`)는 `Authorization: Bearer {액세스 토큰}` 헤더로 인증한다.
  관리자 API(`/api/admin/**`)는 기존 세션 방식을 그대로 쓴다.
- 모든 사용자 API는 기본적으로 로그인이 필요하다. 로그인 없이 여는 경로는
  `ServiceSecurityConfig`에 추가한다.
- 컨트롤러에서는 `@CurrentUser Long userId`로 로그인한 회원의 ID를 받는다.
  비로그인도 허용하는 API는 `@CurrentUser(required = false)`를 쓴다.
- 탈퇴했거나 없는 회원의 토큰은 인증 단계에서 401로 거부한다.
- 액세스 토큰은 30분, 리프레시 토큰은 30일이다. 리프레시 토큰은 쓸 때마다
  교체한다.

| 환경 변수 | 설명 |
| --- | --- |
| `JWT_SECRET` | 액세스 토큰 서명 키, 32바이트 이상. 로컬 외에는 필수 |
| `TOKEN_STORE` | 리프레시 토큰을 둘 곳. `memory`(기본값) 또는 `redis` |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `TOKEN_STORE=redis`일 때 사용 |

`memory`는 Redis 없이 동작하지만 서버를 재시작하면 모든 회원의 로그인이 풀리고,
서버를 여러 대로 늘릴 수 없다. 배포 환경에서는 `redis`를 사용한다.

### 카카오 로그인과 가입

| API | 하는 일 |
| --- | --- |
| `POST /api/auth/kakao` | 웹 로그인. `code`, `redirectUri` |
| `POST /api/auth/kakao/native` | 앱 로그인. 카카오 SDK의 `accessToken` |
| `POST /api/auth/signup` | 약관 동의와 가입. `signupToken`, `agreements` |
| `POST /api/auth/refresh` | 토큰 재발급 |
| `POST /api/auth/logout` | 현재 기기 로그아웃 |

- 필수 약관 동의 기록이 없으면 로그인 응답의 `status`가 `TERMS_REQUIRED`이고
  10분 동안 쓸 수 있는 `signupToken`을 준다. 가입을 마쳐야 회원이 만들어진다.
- 웹은 리프레시 토큰을 HttpOnly 쿠키로, 앱은 응답 본문으로 받는다. 쿠키는
  `SameSite=Lax`이므로 프론트와 API는 같은 상위 도메인을 써야 한다.
- 재발급과 로그아웃에서 웹은 쿠키로, 앱은 본문의 `refreshToken`으로 토큰을 보낸다.
  둘 다 보내면 400(`MULTIPLE_REFRESH_TOKENS`)으로 거절하고 두 로그인을 모두 유지한다.
- 이미 가입한 회원이 가입을 다시 요청하면 기존 약관 동의는 바꾸지 않고 로그인만 한다.

| 환경 변수 | 설명 |
| --- | --- |
| `KAKAO_REST_API_KEY`, `KAKAO_CLIENT_SECRET`, `KAKAO_APP_ID` | 카카오 앱 설정. 없으면 카카오 로그인만 쓸 수 없다 |
| `WEB_ALLOWED_ORIGINS` | API를 부를 수 있는 프론트 주소. 쉼표로 구분 |

## 패키지 구조

```
com.jjinbbang.server
├── global/       횡단 관심사 (응답·예외·보안)
├── domain/       서비스 도메인 (auth, building, review, agency, map, user, content, common)
└── admin/        어드민 도메인 (administrator, verification, moderation, dashboard)
```

도메인 하나는 필요한 범위에서 다음 구조를 사용한다.

```text
<domain>/
├── controller/   API 진입점
├── service/      유스케이스
├── repository/   저장소
├── dto/          API 요청·응답
├── entity/       @Entity
├── type/         도메인 enum
├── id/           @Embeddable 복합키
└── converter/    복잡한 JPA 변환이 있을 때만 생성
```

단순한 enum DB 문자열은 Jakarta Persistence 3.2의 `@EnumeratedValue`로
매핑한다. API DTO 변환과 JPA 영속성 변환은 서로 다른 책임으로 관리한다.
의존 방향은 `admin` → `domain` 한 방향만 허용한다.

## Git 컨벤션

> **필수 규칙:** 모든 기여자는 브랜치·커밋 컨벤션과 Issue·PR 템플릿을
> 항상 준수해야 한다. 일부 항목을 생략하거나 다른 형식을 사용해야 한다면
> 작업 전에 사유와 대안을 공유하고 승인을 받는다.
>
> 자동화 에이전트의 저장소 작업 규칙은 루트 [`AGENTS.md`](AGENTS.md)를
> 유일한 진입점으로 사용한다.

### AI 도구별 규칙 참조

프로젝트 컨벤션의 단일 원본은 [`AGENTS.md`](AGENTS.md)다. Codex뿐 아니라
Claude Code와 Gemini CLI를 사용할 때도 작업 시작 전에 루트 `AGENTS.md`를
직접 읽고 따른다.

| 도구 | 참조 규칙 |
| --- | --- |
| Codex | 루트 [`AGENTS.md`](AGENTS.md)를 직접 사용 |
| Claude Code | 작업 시작 전에 루트 [`AGENTS.md`](AGENTS.md)를 직접 읽고 준수 |
| Gemini CLI | 작업 시작 전에 루트 [`AGENTS.md`](AGENTS.md)를 직접 읽고 준수 |

컨벤션을 변경할 때는 `AGENTS.md`를 먼저 수정하고, 사람이 확인할 README 요약도
같은 변경에서 갱신한다. 도구별 별도 규칙 파일은 만들지 않는다.

### 브랜치

기본 승격 흐름은 `작업 브랜치 → develop → main`이다. 운영 장애처럼 일반 승격
흐름을 기다릴 수 없는 경우가 아니라면 `main`에 직접 반영하지 않는다.

```text
<type>/<topic>-<issue-number>
```

| Type | 용도 | 예시 |
| --- | --- | --- |
| `feat` | 기능 추가 | `feat/authentik-login-12` |
| `fix` | 버그 수정 | `fix/review-status-34` |
| `refactor` | 기능 변경 없는 구조 개선 | `refactor/entity-relation-56` |
| `chore` | 빌드·설정·의존성 작업 | `chore/flyway-78` |
| `test` | 테스트 추가·수정 | `test/schema-validation-90` |
| `docs` | 문서 변경 | `docs/git-convention-91` |
| `hotfix` | 승인된 운영 긴급 수정 | `hotfix/login-failure-92` |

`init/<topic>`은 저장소 초기 구축 작업에서만 이슈 번호 없이 사용할 수 있다.

### 커밋

기존 찐빵 백엔드의 이슈 연결 방식과 이모지 스타일을 유지한다.

```text
<emoji> <Type>[#<issue-number>]: <한글 설명>
```

| Type | Emoji | 예시 |
| --- | --- | --- |
| `Feat` | ✨ | `✨ Feat[#12]: Authentik 로그인 엔드포인트 추가` |
| `Fix` | 🐛 | `🐛 Fix[#34]: 리뷰 상태 변경 오류 수정` |
| `Refactor` | ♻️ | `♻️ Refactor[#56]: 엔티티 연관관계 매핑 정리` |
| `Chore` | 🔧 | `🔧 Chore[#78]: Flyway 의존성 추가` |
| `Test` | ✅ | `✅ Test[#90]: MySQL 스키마 검증 테스트 추가` |
| `Docs` | 📝 | `📝 Docs[#91]: Git 컨벤션 문서화` |
| `Style` | 🎨 | `🎨 Style[#93]: 코드 포맷 정리` |

- 제목은 무엇을 바꿨는지 한 문장으로 작성한다.
- 하나의 커밋에는 하나의 논리적 변경만 담는다.
- 이슈가 없는 저장소 초기화 작업은 `[#번호]`를 생략할 수 있다.
- merge commit과 자동 생성 커밋에는 이 형식을 강제하지 않는다.

### 이슈와 PR

- 기능과 버그는 작업 전에 GitHub Issue를 생성하고 브랜치·커밋·PR에 번호를 연결한다.
- PR 대상은 일반적으로 `develop`이며, `main` 승격은 별도 PR로 진행한다.
- PR에는 변경 내용, 리뷰 포인트, 테스트 결과와 Flyway 영향 여부를 작성한다.
- 템플릿은 [`.github/ISSUE_TEMPLATE`](.github/ISSUE_TEMPLATE)과
  [`.github/PULL_REQUEST_TEMPLATE.md`](.github/PULL_REQUEST_TEMPLATE.md)를 사용한다.
- 커밋·푸시·머지처럼 Git 이력이나 원격 상태를 변경하는 작업은 항상 사용자의
  사전 검토와 명시적 승인을 받은 뒤에만 실행한다.
- 커밋 승인과 푸시 승인은 별개다. 커밋 후 해시와 검증 결과를 다시 공유하고
  별도의 푸시 승인을 받는다.
- 구현·QA·QC·작업 계속 요청은 커밋 또는 푸시 승인으로 간주하지 않는다.

## 응답 규약

성공은 `ResTemplate<T>`로 감싼다.

```json
{ "code": 200, "message": "리뷰 불러오기 성공", "data": {} }
```

실패는 `GlobalExceptionHandler`가 한 곳에서 만든다.

```json
{ "code": 404, "errorCode": "REVIEW_NOT_FOUND", "message": "해당 리뷰 정보가 존재하지 않습니다." }
```

도메인은 예외 클래스를 만들지 않고 `ErrorCode` enum 파일 하나만 둔다.

```java
throw ReviewErrorCode.REVIEW_NOT_FOUND.exception();
```

컨벤션 전체와 자동화 에이전트 작업 규칙은 [`AGENTS.md`](AGENTS.md)를 본다.

## 관리자 리뷰 목록 API

`GET /api/admin/reviews`의 `sort`는 다음 네 가지다. 기본값은 `LATEST`다.

| sort | 순서 |
| --- | --- |
| `LATEST` | 작성일 최신순 |
| `REPORT` | 신고 많은 순 (처리 상태와 무관한 전체 신고 수) |
| `RATING_HIGH` | 별점 높은 순 |
| `RATING_LOW` | 별점 낮은 순 |

동률은 작성일 내림차순, ID 내림차순으로 정렬해 페이지 순서를 고정한다.
별도 `direction` 파라미터와 `RATING` 값은 사용하지 않는다.

```text
GET /api/admin/reviews?hasBadWordOnly=false&sort=LATEST&page=0&size=10
GET /api/admin/reviews?hasBadWordOnly=false&sort=RATING_HIGH&page=0&size=10
```

소프트 삭제된 리뷰(`deleted_at IS NOT NULL`)는 필터·정렬에 관계없이 목록과
`pageInfo.totalElements`·`totalPages` 집계에서 제외한다. 목록의 상태 필터와
응답은 `PUBLIC`·`PRIVATE`를 사용하며 `DELETED`를 추가하지 않는다.
복구 API는 제공하지 않는다. 신고 검토를 위한 상세 조회와 신고 기록은 유지한다.
DB 스키마와 Flyway 변경은 없다.

## 현재 상태

`global` 응답·예외 처리, 전체 초기 엔티티, MySQL datasource, Flyway와 관리자
Authentik SSO가 구성되어 있다.
Testcontainers 통합 테스트에서 Flyway 마이그레이션과 Hibernate 스키마 검증을 함께 수행한다.
