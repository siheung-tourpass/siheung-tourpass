# 테스트 서버와 브라우저 검사 — 시흥 투어패스

[GitHub Actions](../../.github/workflows/ci.yml)가 push·PR마다 빌드·검사를 실행하며 초기화·실행 명령의 원본이다. 테스트는 DB를 변경하므로 시연 DB와 분리한다. 검증 범위는 [검증 기준](verification.md#검증-전략), 판정은 [완료 기준](../features/common.md#완료-기준)을 따른다.

JavaScript 검사에는 [Node.js 24.24.0](../../mise.toml)을 사용한다. 브라우저 검사에는 Playwright(`PLAYWRIGHT_MODULE` 지정 가능) · Chrome과 시연 계정이 있는 테스트 서버가 필요하다. 카드 탐색 검사는 `tourism-sql.py`로 좌표가 포함된 관광 자료를 적재한 뒤 실행한다. 핵심 흐름 촬영은 화면 버전마다 실제 관광·가상 혜택 자료를 적재한 새 검증 DB에서 실행한다(구매·사용 기록을 변경하므로 같은 DB에서 연속 실행하지 않는다).

| 검사 | 명령 |
| --- | --- |
| Scalar 공개 조회·Basic 인증·여행 생성 | `node backend/tests/browser/scalar_browser_check.cjs http://localhost:8080/siheung-tourpass` |
| 카드 탐색·선택·저장 | `node backend/tests/browser/cards_browser_check.cjs http://localhost:8080/siheung-tourpass` |
| 빈 검색·구매 없이 확정·오류 복구 | `node backend/tests/browser/ux_flow_check.cjs http://localhost:8080/siheung-tourpass` |
| 오이도 QR 진입·스탬프·AR 표식 및 권한 거부 | `node backend/tests/browser/oido_browser_check.cjs http://localhost:8080/siheung-tourpass` |
| 여행 사진 업로드·교체·삭제·소유권 | `node backend/tests/browser/journey_photos_check.cjs http://localhost:8080/siheung-tourpass` |
| 핵심 흐름·단계별 캡처(실제 자료 적재 DB) | `node backend/tests/browser/user_flows_check.cjs http://localhost:8080/siheung-tourpass .runtime/user-flows-mobile mobile` / `node backend/tests/browser/user_flows_check.cjs http://localhost:8080/siheung-tourpass .runtime/user-flows-desktop desktop` |
| 관리자·포토카드 출력 | `node backend/tests/browser/admin_browser_check.cjs http://localhost:8080/siheung-tourpass` |
