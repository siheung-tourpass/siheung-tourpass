# 시흥 투어패스 작업 지침

## 프로젝트 범위

관광지 추천과 여행 기록을 제공하는 수업용 웹 서비스다. 방문객·가맹점 담당자·관리자 기능을 구분한다.

## 작업별 참고 문서

<!-- doc-standard:start — check_docs.py --sync로 동기화한다. 이 구간은 직접 고치지 않는다. -->
작업 전 [요구사항](docs/features/README.md)과 [기술 구조](docs/architecture/overview.md)를 순서대로 읽는다. 두 문서가 충돌하면 요구사항을 우선한다.

[문서 목차](docs/README.md)에서 작업에 필요한 자료를 찾고, 문서를 수정할 때는 [작성·관리 기준](docs/development/documentation.md)을 따른다.
<!-- doc-standard:end -->

공통 정책은 [공통 요구사항](docs/features/common.md), UI는 [디자인 기준](docs/features/design.md), 서버 동작은 [API 계약](docs/api/README.md)을 확인한다.

## 변경 규칙

- 동작을 바꿀 때는 관련 명세를 먼저 갱신하고 테스트를 함께 수정한다.
- 이용권은 시연용으로 유지한다. 데이터를 변경하는 API·브라우저 검사는 시연용 DB와 분리한다.

## 실행과 검증

루트에서 `mise tasks`로 [작업 목록](mise.toml)을 확인하고 `mise run check`로 기본 검사를 실행한다.

[시작하기](README.md#시작하기)와 [테스트](README.md#테스트)를 기준으로 변경 범위에 맞게 검증한다.

관광 자료 변경 시 루트에서 `python3 backend/tests/python/tourism_sql_check.py`를 실행한다. 서비스 변경은 [테스트 서버와 브라우저 검사](docs/development/testing.md)를 따른다.

문서 변경 후 루트에서 `mise run docs`로 링크·제목·등록 여부를 확인한다.

## 완료 기준

관광 자료 검사와 역할별 화면 검증을 [검증 기준](docs/development/verification.md)에 따라 구분한다. 실행한 검사와 결과, 확인하지 못한 항목을 보고한다.
