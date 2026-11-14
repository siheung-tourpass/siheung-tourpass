# 시흥 투어패스

## 소개

시흥 투어패스는 시흥의 관광지를 추천하고 방문 기록과 피드백을 다음 추천에 반영하는 수업용 웹 서비스입니다. 이용권은 시연용이며 실제 매장에서는 사용할 수 없습니다.

[시작하기](#시작하기) · [사용 방법](#사용-방법) · [테스트](#테스트) · [관련 문서](#관련-문서)

### 핵심 기능

- 지역과 테마, 동행 유형에 맞는 장소와 추천 이유를 확인합니다.
- 관광지와 행사, 음식점을 원하는 순서로 배치하고 방문일과 만족도를 기록합니다.
- 방문객이 시연용 이용권 코드를 제시하면 가맹점 담당자가 잔여 혜택을 확인하고 사용 처리합니다.

[상세 요구사항](docs/features/README.md)

### 주요 화면

| 서비스 소개 | 상품 선택 | 여행 덱 구성 |
| --- | --- | --- |
| [![관광지·행사 카드와 서비스 소개](docs/features/assets/landing.png)](docs/features/assets/landing.png) | [![혜택 상품별 추천 여행 구성과 여행 시작 버튼](docs/features/assets/tourpass-products.png)](docs/features/assets/tourpass-products.png) | [![시작 장소 주변의 후보 카드와 직선거리 안내](docs/features/assets/journey-builder.png)](docs/features/assets/journey-builder.png) |

[여행 확인·구매·방문 기록](docs/features/guide.md) · [모바일 검증](docs/development/user-flows-mobile.md) · [데스크톱 검증](docs/development/user-flows-desktop.md)

## 기술 스택

Java 21 · Spring Boot 4.2.1 · Spring MVC · JSP/JSTL · JDBC · PostgreSQL 18.7 · Maven 3.9 · Leaflet/OpenStreetMap.

### 아키텍처

Spring MVC가 화면과 API를 제공하고 JDBC로 관광지와 여행 정보를 관리합니다. [기술 구조](docs/architecture/overview.md)

## 시작하기

저장소 루트에서 `mise install`을 실행합니다. [작업 목록](mise.toml)은 `mise tasks`로 확인하고 기본 검사는 `mise run check`로 실행합니다. 로컬 SQL과 웹 테스트만 포함합니다.

### 사전 요구사항

Docker Compose를 준비합니다. Java와 PostgreSQL을 직접 설치하려면 [수동 설치 절차](docs/development/setup.md#직접-설치)를 따릅니다.

### 설치 및 실행

저장소 루트에서 로컬 시연용 앱과 DB를 실행합니다.

```sh
docker compose up --build
```

`Started TourpassApplication` 로그가 보이면 [서비스 홈](http://localhost:8080/siheung-tourpass/)을 엽니다. 초기 데이터는 빈 DB에만 적재됩니다. 실제 관광지는 시연 전에 [관리자 승인](docs/development/data-collection/tourism-data.md#적재)이 필요합니다.

## 사용 방법

로컬 시연 계정 `visitor`로 로그인하고 여행 만들기에서 장소를 담습니다. 이름과 날짜를 입력해 확정한 뒤 내 투어패스에서 여행을 확인합니다. [계정과 역할별 사용법](docs/features/guide.md#시연-계정과-작업-순서) · [카카오 로그인](docs/development/setup.md#카카오-로그인-설정)

## 테스트

[Python 3.13.18](.python-version)로 별도 서버 없이 관광 자료의 적재 규칙을 검사합니다.

```sh
uv run --isolated python backend/tests/python/tourism_sql_check.py
```

API와 브라우저 검사는 데이터를 변경하므로 시연용 DB와 분리합니다. [테스트 서버와 브라우저 검사](docs/development/testing.md) · [검증 기준](docs/development/verification.md)

## 관련 문서

<!-- doc-standard:start — check_docs.py --sync로 동기화한다. 이 구간은 직접 고치지 않는다. -->
[프로젝트 문서 목차](docs/README.md)에서 설계, 개발과 검증, 기능, API, 설계 결정, 운영 자료를 찾을 수 있다.
<!-- doc-standard:end -->

[작업 지침](AGENTS.md) · [지역 문제와 사용자 검증](docs/development/presentation/project-validation.md) · [API 호출](docs/api/README.md#scalar에서-호출하기) · [운영](docs/operations/README.md)
