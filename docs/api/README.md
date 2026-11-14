# REST API 계약 — 시흥 투어패스

- **진입점·원본**: 기본 경로는 `/api/v1`([호출 방법](#scalar에서-호출하기)), 문서는 `/api-docs`(Springdoc 자동 생성 `/v3/api-docs`)다. [ApiController](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiController.java)(매핑·명세) · [ApiSchemas](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiSchemas.java)(스키마) · [OpenApiConfig](../../backend/src/main/java/kr/ac/siheung/tourpass/config/OpenApiConfig.java)(공통 계약) · [ApiHandler](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiHandler.java)(응답) · [ApiLinks](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiLinks.java)(링크)가 구현 원본이다.
- **자원·무상태 원칙**: 자원 중심 URI와 HTTP 메서드 의미(GET·HEAD 무변경, PUT·DELETE 멱등성, 상대 순서 이동은 POST; HEAD는 성공·오류 모두 무본문)를 따른다. 모든 요청은 무상태(HTTP 세션 미의존)로 처리하며, 혜택 사용 전 확인은 영속 자원으로 관리해 차감 시 원자적으로 소비한다.
- **표현·보안·오류**: 상태 코드, 생성 `Location`, 405 `Allow`, `HEAD`/`OPTIONS`, 캐시 헤더, 하이퍼미디어 링크(`_links`, 서버에서 역할·소유권·상태·CSRF 재검증)를 제공한다. 보호 API는 HTTP Basic 인증(시연 외 HTTPS 필수)과 변경 요청 `X-CSRF-Token: api`를 요구하며, 오류는 `{error: {code, message, fieldErrors}}`(401은 `WWW-Authenticate: Basic` 포함) 형식이다. 경로·메서드 변경 시 [명세 검사](../../backend/tests/python/openapi_check.py)로 대조한다.

## Scalar에서 호출하기

[Scalar](http://localhost:8080/siheung-tourpass/api-docs)에서 **공개 · 시작점**을 펼치고 **Test Request → Send**로 `GET /api/v1`을 호출한다. 보호 요청은 **Auth**에 역할에 맞는 시연 계정을 입력한다. 시연 외 환경에서 Basic 인증을 사용할 때는 HTTPS가 필수다.

변경 요청은 [별도 테스트 DB](../../README.md#테스트)에서 실행하고 **Headers**에 `X-CSRF-Token: api`가 활성화되어 있는지 확인한다. API 변경 시 [ApiController](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiController.java)·[ApiSchemas](../../backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiSchemas.java)를 갱신하고 [명세 검사](../../backend/tests/python/openapi_check.py)를 실행한다(로컬·DB 미기동 시 `openapi_check.py --static`으로 경로·메서드 계약을 오프라인 검증한다).

[기술 구조](../architecture/overview.md) · [검증 기준](../development/verification.md)
