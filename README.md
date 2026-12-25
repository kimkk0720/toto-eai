# toto-eai

## 접속정보 수신
JDK 17, Gradle 8.14 이상. 최초 1회 `gradle wrapper`를 실행합니다.

환경변수: `API_URL`, `API_USERNAME`, `API_PASSWORD`, `APPLICANT_NAME`,
`APPLICANT_PHONE`(010-0000-0000), `APPLICANT_EMAIL`

    ./gradlew test bootstrap

결과는 `secrets/`에 저장되며 Git에서 제외됩니다.
