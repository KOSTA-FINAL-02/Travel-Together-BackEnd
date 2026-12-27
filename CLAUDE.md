# Travel Together 백엔드 지침서

백엔드 팀원과 Claude가 함께 따르는 규칙이다. 결정이 바뀌면 이 문서도 함께 고친다.

## 1. 패키지 구조

최상위는 도메인 단위로 나누고, 각 도메인 안에서 레이어를 나눈다. 기본 패키지는 `com.traveltogether`다.

| 패키지 | 엔티티 | 담당 | 비고 |
|---|---|---|---|
| `member` | Member, MemberBlock, AppleRevocation | 1번 | 이메일·카카오·Apple 로그인, 회원 차단 |
| `expense` | Expense, Settlement | 1번 | 인원별 분배 (기본 1/N) |
| `trip` | Trip, TripMember (+2차 AvailableDate) | 2번 | |
| `course` | Course, CoursePlace | 2번 | 실시간 공동 편집 |
| `place` | Place, Region 3종, Category, Review 3종, Bookmark | 3번 | Bookmark는 장소 정보를 주로 쓰므로 place에 둔다 |
| `chat` | Message | 4번 | |
| `vote` | Vote, VoteOption, VoteChoice | 4번 | 진입점이 채팅·장소 상세 두 곳이라 따로 둔다 |
| `notification` | Notification | 4번 | 2차 기능 |
| `report` | Report | 1번 | 후기·채팅·AI 답변 신고. 처리는 DB에서 직접 한다 |
| `ingest` | 장소 원본 데이터 | 4번 | 외부 API 수집·변환 전용. 서비스 코드는 ingest를 import하지 않는다 |
| `global` | BaseEntity | 공통 | 설정(`config`), 예외 처리(`exception`), 공통 엔티티(`entity`), 공통 응답(`response`), 웹소켓·STOMP(`websocket`), 로그 Aspect(`aop`) |

- 도메인 패키지 안은 모두 `controller / service / repository / entity / dto`로 통일한다. `dto` 안은 `request / response`로 나눈다.
- 서비스마다 인터페이스 하나와 구현체 하나를 둔다. `service`에는 인터페이스 `{대상}Service`를, `service/impl`에는 구현체 `{대상}ServiceImpl`을 둔다. `@Service`는 구현체에만 붙인다.
- 하위 도메인을 중첩하지 않는다. 작은 개념은 부모 도메인 패키지 안에 엔티티로 함께 둔다.
- 두 도메인에 걸친 엔티티는 그 데이터를 만들고 지우는 쪽 도메인에 둔다.

## 2. 도메인 간 규칙

- **다른 도메인의 데이터가 필요하면 그 도메인의 Service를 호출한다.** 다른 도메인의 Repository를 직접 쓰지 않는다.
- 서비스는 컨트롤러에서든 다른 도메인에서든 구현체가 아닌 인터페이스 타입으로 주입받는다.

## 3. Git 규칙

### 3.1 브랜치 전략

- `main`: 배포용. 직접 커밋·푸시하지 않는다.
- `develop`: 통합용. 직접 커밋·푸시하지 않는다. 작업 브랜치는 `develop`에서 따고, PR로 `develop`에 합친다.
- `develop` → `main`은 배포·발표 시점에 PR로 합친다.

### 3.2 브랜치 이름

- 형식: `type/기능` (기능은 영어 kebab-case). 이슈 번호는 붙이지 않는다.
- type은 커밋 type과 같은 단어를 쓴다. 단, 기능 브랜치만 `feature`를 쓴다(커밋 type은 `feat`).
- 브랜치 하나에 기능 하나를 담는다. 그 기능의 CRUD는 한 브랜치에서 모두 만든다.
- 예: `feature/place-bookmark`(장소 북마크 기능), `bug/expense-split`, `chore/global-common`

### 3.3 커밋 메시지

- 형식: `이모지 type: 한글 요약`. 예: `✨ feat: 카카오 로그인 추가`, `📝 docs: README 문서 작성`

| Type | 이모지 | 설명 | 예시 |
|---|---|---|---|
| init | 🎉 | 초기 프로젝트 설정 | `🎉 init: 프로젝트 초기 설정` |
| feat | ✨ | 새로운 기능 추가 / 기존 기능의 주요 변경 | `✨ feat: 음악 추천 기능 추가` |
| remove | 🔥 | 코드나 파일 삭제 | `🔥 remove: 사용하지 않는 이미지 파일 삭제` |
| bug | 🐛 | 버그 수정 | `🐛 bug: 추천 결과 중복 문제 수정` |
| typo | ✏️ | 오타 수정 (코드 또는 문서) | `✏️ typo: 주석 오타 수정` |
| docs | 📝 | 문서 수정 (README 등) | `📝 docs: README에 프로젝트 정보 추가` |
| style | 💄 | CSS, UI 관련 수정 (기능 변경 없이 스타일만 변경) | `💄 style: 버튼 색상 변경` |
| refactor | ♻️ | 코드 리팩토링 (동작 변화 없음) | `♻️ refactor: 조건문 구조 개선` |
| test | 🧪 | 테스트 코드 추가, 수정, 삭제 | `🧪 test: 추천 기능 단위 테스트 추가` |
| chore | 🐳 | 기타 설정 작업 (패키지 설정, 환경 설정 등) | `🐳 chore: tsconfig 경로 수정` |
| logic | 👔 | 비즈니스 로직 수정 | `👔 logic: 정산 금액 계산 방식 변경` |
| merge | 🔀 | 브랜치 병합 | `🔀 merge: develop 브랜치 병합` |
| comment | 💬 | 코드에 주석 추가 또는 변경 | `💬 comment: fetch 함수에 주석 추가` |
| rename | 🚚 | 파일명, 폴더명 변경 | `🚚 rename: components 폴더명을 ui-components로 변경` |
| deploy | 🚀 | 배포 | `🚀 deploy: 배포` |

### 3.4 이슈

- 제목에 구현 내용을 쓴다. 예: `인덱스 페이지 UI 수정`

### 3.5 PR

- 제목은 커밋 메시지 형식으로 쓴다. 예: `✨ feat: 카카오 로그인 추가`
- 본문은 레포의 PR 템플릿을 채운다. 관련 이슈는 `resolves #번호`로 연결한다.
- 팀원 1명이 승인한 뒤 **Merge commit**으로 합친다.
- 병합한 작업 브랜치는 삭제한다. 단, 아래 브랜치는 정해진 파일만 고치고 병합 뒤에도 남긴다. 다음 수정 전에 `develop`을 merge해서 최신으로 맞춘다.
  - `docs/guide`: 지침서(`CLAUDE.md`)
  - `chore/skill`: 스킬(`.claude/skills/`)

### 3.6 브랜치 운영

- 작업을 시작하기 전에 `develop`을 최신으로 받는다.
- 충돌은 작업 브랜치에서 해결한다. `develop`을 작업 브랜치에 merge해서 풀고, 강제 푸시는 하지 않는다.
- PR이 머지되면 `/sync-develop`(develop만), 작업 중인 브랜치가 있으면 `/sync-branch`로 동기화한다.

## 4. 코드 컨벤션

### 4.1 네이밍

| 대상 | 규칙 | 예 |
|---|---|---|
| 클래스 | PascalCase, 레이어 접미사 | `TripController`, `TripService`, `TripServiceImpl`, `TripRepository` |
| 엔티티 | 접미사 없이 테이블명의 PascalCase | `TripMember` ↔ `trip_member` |
| enum | 이름은 PascalCase, 상수는 UPPER_SNAKE | `MemberRole.HOST` |
| DTO | `{동작}{대상}Request/Response{Dto}` | `CreateTripRequestDto`, `GetTripResponseDto` |
| 메서드 | `get / create / update / delete + 대상` | `getTrips()`, `createTrip()` |
| 레포지토리 | Spring Data 규칙 | `findByTripId`, `existsByMemberIdAndTripId` |
| 변수·필드 | camelCase, 약어 피하기 | `tripId` (`tId` ✗) |

### 4.2 포맷

- IntelliJ 코드 스타일은 **Naver 코딩 컨벤션 v1.2**를 쓴다. 들여쓰기는 탭, 한 줄은 120자다.
- import 순서는 포매터에 맡긴다.

### 4.3 엔티티

- `@Getter`와 `@NoArgsConstructor(access = AccessLevel.PROTECTED)`를 붙인다. 필요한 필드만 받는 생성자에 `@Builder`를 붙인다.
- `@Setter`와 `@Data`는 쓰지 않는다. 값은 의미 있는 메서드로 바꾼다.
- `@Column(name, nullable, length)`를 명시한다.
- `@ManyToOne`은 항상 `fetch = FetchType.LAZY`로 둔다.
- enum 필드에는 항상 `@Enumerated(EnumType.STRING)`을 붙인다.
- `created_at`, `updated_at`은 `BaseEntity`(`@MappedSuperclass`)로 공통화한다.
  - 기준 데이터와 부모와 함께 생기는 테이블만 붙이지 않는다: `category`, `region`, `region_group`, `region_legal_dong`, `review_chip`, `review_chip_selection`, `vote_option`
  - 그 밖의 테이블은 `created_at`만 필요해도 `BaseEntity`를 상속한다.

### 4.4 DTO

- **record**로 만들고 `dto/request`, `dto/response`로 나눈다.
- JSON 필드는 `@JsonProperty`로 snake_case를 쓴다. 예: `trip_name`
- 정적 팩토리를 둔다. 엔티티를 변환할 때는 `from(entity)`, 값을 조합할 때는 `of(...)`를 쓴다.

### 4.5 API

- `/api/v1/{복수 명사}` 형식이다. 예: `/api/v1/trips`
- 여러 단어인 경로는 kebab-case로 쓴다. 예: `/sign-up`
- 경로 변수는 snake_case로 쓴다. 예: `{trip_id}` + `@PathVariable("trip_id")`

### 4.6 응답·예외

- 모든 응답은 `BaseResponseDto { code, message, data }`로 감싼다. 성공은 `ok(data)`, `created(message)`, 실패는 `error(errorCode)`로 만든다.
- `ErrorCode` enum 하나에 `(코드, HttpStatus, 메시지)`를 둔다. 코드는 HTTP 상태 + 2자리 순번이다. 예: `40400`, `40401`
- 커스텀 예외 `CustomException` 하나와 `@RestControllerAdvice` `GlobalExceptionHandler`를 `global/exception`에 둔다.
- 성공 응답의 code는 `20000`(ok), `20100`(created)이다. 도메인별 ErrorCode는 각 담당자가 추가한다.
- `ok`, `created`, `error`는 `ResponseEntity<BaseResponseDto<T>>`를 반환하고 HTTP 상태(200, 201, ErrorCode의 HttpStatus)도 메서드가 정한다. 컨트롤러는 `return BaseResponseDto.ok(data);`처럼 그대로 반환한다.

### 4.7 서비스·트랜잭션

- 생성자 주입은 `@RequiredArgsConstructor`와 `private final`로 한다.
- 쓰기 메서드에는 `@Transactional`, 조회 메서드에는 `@Transactional(readOnly = true)`를 붙인다.

### 4.8 테스트

- 클래스는 `{대상}Test`, 메서드는 `{기능}Test`로 짓는다. 예: `TripControllerTest.createTripTest()`

## 5. DB·환경 변수

### 5.1 DB 네이밍

- 테이블명·컬럼명은 **단수형 + snake_case**로 짓는다. 예: `member`, `trip_member`, `created_at`
- JPA 엔티티 클래스명은 테이블명의 PascalCase로 맞춘다. 예: `trip_member` ↔ `TripMember`
- 예약어(`user`, `group`, `groups`, `order` 등)는 테이블명으로 쓰지 않는다.
- PK는 `테이블명_id`(BIGINT GENERATED BY DEFAULT AS IDENTITY)로 짓는다. 예: `member.member_id`, `trip_member.trip_member_id`. JPA에서는 `@GeneratedValue(strategy = GenerationType.IDENTITY)`와 `@Column(name = "member_id")`를 쓴다.
- FK는 `참조테이블명_id`로 짓는다. 참조하는 PK와 이름이 같다. 예: `member_id` → `member.member_id`, `trip_id` → `trip.trip_id`
- 다대다 관계는 연결 테이블로 해소하고, 연결 테이블은 별도 PK(`테이블명_id`, 예: `trip_member_id`) + 두 FK에 UNIQUE 제약을 건다 (비식별 관계).
- 연결 테이블 이름은 그 관계가 뜻하는 개념으로 짓는다. 예: `trip_member` (여행의 구성원)

### 5.2 스키마 변경

- 테이블·컬럼을 바꿀 때는 ERD Cloud를 먼저 고치고 팀에 공유한 뒤 코드에 반영한다.
- ERD: https://www.erdcloud.com/d/siADv5PyL2xRbWYhm

### 5.3 환경 변수

- 비밀 값(DB 비밀번호, API 키 등)은 `.env`에 둔다. `.env`는 커밋하지 않는다.
- 새 키를 추가하면 `.env.example`에 키 이름을 값 없이 추가한다.
