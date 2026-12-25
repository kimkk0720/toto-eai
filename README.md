# toto-eai

## 접속정보 수신
JDK 17, Gradle 8.14 이상. 최초 1회 `gradle wrapper`를 실행합니다.

환경변수: `API_URL`, `API_USERNAME`, `API_PASSWORD`, `APPLICANT_NAME`,
`APPLICANT_PHONE`(010-0000-0000), `APPLICANT_EMAIL`

    ./gradlew test bootstrap

결과는 `secrets/`에 저장되며 Git에서 제외됩니다.

## 실행
기본은 `local` 프로필이며 로컬 H2 파일(`data/`)의 ORDER_TB에 저장합니다. 실제 DB에는 연결하지 않습니다.
초기화하려면 앱을 끄고 `data/` 폴더를 지웁니다.

    ./gradlew bootRun

실제 Oracle은 프로필을 명시해야 연결됩니다.

    ./gradlew bootRun --args='--spring.profiles.active=oracle'

## IF-01 주문 수신
`POST /api/orders` (`?dryRun=true`면 검증까지만). charset이 없으면 EUC-KR(MS949)로 읽습니다.
문제가 있는 주문은 사유와 함께 제외하고, 정상 주문은 한 트랜잭션으로 저장합니다.

## 처리 이력
주문 DB와 별도인 H2 파일(`data/`)에 기록하므로 주문 DB 장애나 롤백과 무관하게 남습니다.

- `GET /api/orders/{orderId}/history`: 주문의 마지막 단계와 전체 과정
- `GET /api/history?traceId=&sourceKey=&result=`: ORDER_ID가 없는 실패 건 조회.
  sourceKey는 `USER_ID/ITEM_ID`

단계: RECEIVE → PARSE → VALIDATE → SAVE

결과: START(이후 기록이 없으면 도중 중단), SUCCESS, FAIL, UNKNOWN(커밋 응답 유실, DB 확인 필요)
