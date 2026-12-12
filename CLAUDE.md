# Travel Together 백엔드 지침서

백엔드 팀원과 Claude가 함께 따르는 규칙이다. 결정이 바뀌면 이 문서도 함께 고친다.

## 1. 패키지 구조

최상위는 도메인 단위로 나누고, 각 도메인 안에서 레이어를 나눈다. 기본 패키지는 `com.traveltogether`다.

| 패키지 | 엔티티 | 담당 | 비고 |
|---|---|---|---|
| `member` | Member | 1번 | 이메일·카카오 로그인 |
| `expense` | Expense, Settlement | 1번 | 인원별 분배 (기본 1/N) |
| `trip` | Trip, TripMember (+2차 AvailableDate) | 2번 | |
| `course` | Course, CoursePlace | 2번 | 실시간 공동 편집 |
| `place` | Place, Region 3종, Category, Review 3종, Bookmark | 3번 | Bookmark는 장소 정보를 주로 쓰므로 place에 둔다 |
| `chat` | Message | 4번 | |
| `vote` | Vote, VoteOption, VoteChoice | 4번 | 진입점이 채팅·장소 상세 두 곳이라 따로 둔다 |
| `notification` | Notification | 4번 | 2차 기능 |
| `ingest` | 장소 원본 데이터 | 4번 | 외부 API 수집·변환 전용. 서비스 코드는 ingest를 import하지 않는다 |
| `global` | 없음 | 공통 | 설정(`config`), 예외 처리(`exception`) |

- 도메인 패키지 안은 모두 `controller / service / repository / entity / dto`로 통일한다.
- 하위 도메인을 중첩하지 않는다. 작은 개념은 부모 도메인 패키지 안에 엔티티로 함께 둔다.
- 두 도메인에 걸친 엔티티는 그 데이터를 만들고 지우는 쪽 도메인에 둔다.

## 2. 도메인 간 규칙

1. **다른 도메인의 엔티티는 ID로만 참조한다.** `@ManyToOne` 대신 `Long tripId`처럼 가진다.
2. **다른 도메인의 데이터가 필요하면 그 도메인의 Service를 호출한다.** 다른 도메인의 Repository를 직접 쓰지 않는다.
3. **반대 방향 호출은 이벤트로 보낸다.** 예: 여행 참여 → 채팅 시스템 메시지. 받는 쪽은 `@TransactionalEventListener(phase = AFTER_COMMIT)`로 받는다.
4. **Aggregate 같은 DDD 전술 패턴은 쓰지 않는다.** 비즈니스 로직은 엔티티나 Service에 둔다.

의존 방향은 `member`, `place`(상류) → `trip`, `course` → `expense`, `chat`, `vote`(하류) 한 방향이다. 순환이 생기면 이벤트로 끊는다.
