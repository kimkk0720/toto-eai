# toto-eai

## 접속정보 수신
JDK 17, Gradle 8.14 이상. 최초 1회 `gradle wrapper`를 실행합니다.

환경변수: `API_URL`, `API_USERNAME`, `API_PASSWORD`, `APPLICANT_NAME`,
`APPLICANT_PHONE`(010-0000-0000), `APPLICANT_EMAIL`

    ./gradlew test bootstrap

결과는 `secrets/`에 저장되며 Git에서 제외됩니다.

## 실행
기본은 `local` 프로필이며 로컬 H2 파일(`data/`)의 ORDER_TB와 SHIPMENT_TB를 사용합니다. 실제 DB에는 연결하지 않습니다.
초기화하려면 앱을 끄고 `data/` 폴더를 지웁니다.

    ./gradlew bootRun

실제 Oracle은 프로필을 명시해야 연결됩니다.

    ./gradlew bootRun --args='--spring.profiles.active=oracle'

## IF-01 주문 수신
`POST /api/orders` (`?dryRun=true`면 검증까지만). charset이 없으면 EUC-KR(MS949)로 읽습니다.
문제가 있는 주문은 사유와 함께 제외하고, 정상 주문은 한 트랜잭션으로 저장합니다.

## IF-03 운송회사 전송
앱이 켜져 있으면 5분마다 `STATUS=N`인 주문을 SHIPMENT_TB에 한 건씩 넣습니다. SHIPMENT_ID는 ORDER_ID와 같습니다.

- STATUS: N(대기) → Y(완료), E(데이터 오류 또는 재시도 5회 초과)
- 이미 전송된 건은 다시 넣지 않고 STATUS만 바꿉니다.
- DB 접속 장애는 재시도 횟수에 넣지 않고 다음 주기로 미룹니다.

확인할 때는 주기를 줄여 실행합니다.

    ./gradlew bootRun --args='--app.shipment.interval=PT10S'

## 처리 이력
주문 DB와 별도인 H2 파일(`data/`)에 기록하므로 주문 DB 장애나 롤백과 무관하게 남습니다.

- `GET /api/orders/{orderId}/history`: 주문의 마지막 단계와 전체 과정
- `GET /api/history?traceId=&sourceKey=&result=`: ORDER_ID가 없는 실패 건 조회.
  sourceKey는 `USER_ID/ITEM_ID`

단계: RECEIVE → PARSE → VALIDATE → SAVE → SHIP → STATUS_UPDATE

결과: START(이후 기록이 없으면 도중 중단), SUCCESS, FAIL, UNKNOWN(커밋 응답 유실, DB 확인 필요)
