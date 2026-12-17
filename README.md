# Travel-Together-BackEnd
다같이 고민하는 여행플래너

## 패키지 구조

최상위 패키지는 도메인 단위로 나누고, 각 도메인 안에서 레이어를 나눕니다.

```
com.traveltogether
├── member/         회원 (Member)
├── expense/        지출·정산 (Expense, Settlement)
├── trip/           여행·여행 멤버 (Trip, TripMember)
├── course/         코스·코스 장소 (Course, CoursePlace)
├── place/          장소·지역·카테고리·후기·북마크 (Place, Region, Category, Review, Bookmark)
├── chat/           채팅 (Message)
├── vote/           투표 (Vote, VoteOption, VoteChoice)
├── notification/   알림 (Notification)
└── global/         공통 설정
    ├── config/
    └── exception/
```

도메인 패키지 안은 모두 같은 구조입니다.

```
<도메인>/
├── controller/
├── service/        서비스 인터페이스 ({대상}Service)
│   └── impl/       서비스 구현체 ({대상}ServiceImpl)
├── repository/
├── entity/
└── dto/
```

## 알려진 한계

- **이메일 소유 미확인 (회원가입):** 가입할 때 이메일 형식만 검사하고 메일함 소유는 확인하지 않습니다. 남의 이메일로 먼저 가입하면 그 이메일의 실제 주인은 "이미 가입된 이메일"로 거부되고, 스스로 되돌릴 방법도 없습니다. 기존 계정을 빼앗는 문제는 아닙니다. 메일 인증(인증 여부·토큰 저장, 메일 발송)은 ERD 수정과 팀 합의 후 추가합니다. 코드 위치는 `MemberService.createMember`입니다.
