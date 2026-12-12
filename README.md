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
├── service/
├── repository/
├── entity/
└── dto/
```
