# 로컬 설치와 로그인 설정 — 시흥 투어패스

명령은 저장소 루트에서 실행한다.

## Docker 실행

로컬 개발·시연용으로 앱과 DB를 함께 실행한다(운영 배포 제외).

```sh
docker compose up --build
```

`Started TourpassApplication` 로그가 표시되면 `http://localhost:8080/siheung-tourpass/`에 접속한다(포트 변경: `TOURPASS_PORT=8081 docker compose up --build`). 카카오 로그인은 [카카오 로그인 설정](#카카오-로그인-설정)의 환경 변수를 루트 `.env`에 적고 재실행한다.

`docker compose down -v`는 DB 볼륨까지 삭제합니다. 초기화할 때만 사용합니다.

| 작업 | 명령어 |
| --- | --- |
| 백그라운드 실행 / 중지 / 재시작 | `docker compose up -d` / `docker compose stop` / `docker compose start` |
| 컨테이너 삭제(DB 유지) / 전체 초기화 | `docker compose down` / `docker compose down -v` (이미지 삭제 `--rmi local`) |
| 코드·행사·음식점 JSON 반영 | `docker compose up -d --build app` |
| 로그 / DB 접속 | `docker compose logs -f app` / `docker compose exec db psql -U tourpass -d siheung_tourpass` |

빈 DB 볼륨일 때만 스키마·시연 계정·관광 자료·[투어패스 시연 자료](data-collection/tourpass-data.md)를 적재하고 [가상 자료 삭제 SQL](../../backend/sql/remove-demo.sql)을 실행한다. 실제 관광지는 검토 대기로 적재되므로 시연 전 관리자 화면에서 승인한다([관광 데이터 적재](data-collection/tourism-data.md#적재)).

## 직접 설치

1. Java 21 · Maven 3.9 · PostgreSQL 18.7 · Python 3 · `createdb` · `psql`을 준비하고 빈 DB에 초기 자료를 적재한다(기존 DB 재실행 금지).

   ```sh
   createdb -U postgres -E UTF8 siheung_tourpass
   psql -X -v ON_ERROR_STOP=1 -U postgres -d siheung_tourpass < backend/sql/schema.sql
   psql -X -v ON_ERROR_STOP=1 -U postgres -d siheung_tourpass < backend/sql/seed.sql
   python3 backend/scripts/tourism-sql.py --replace-demo > /tmp/siheung-tourism.sql
   psql -X -v ON_ERROR_STOP=1 -U postgres -d siheung_tourpass < /tmp/siheung-tourism.sql
   python3 backend/scripts/tourpass-sql.py > /tmp/siheung-tourpass.sql
   psql -X -v ON_ERROR_STOP=1 -U postgres -d siheung_tourpass < /tmp/siheung-tourpass.sql
   ```

   기존 DB는 백업 후 [마이그레이션 디렉터리](../../backend/sql/migrations)의 미적용 SQL만 번호순으로 1회씩 적용한다(`psql -X -v ON_ERROR_STOP=1 -U postgres -d siheung_tourpass < 파일경로`). 새 테이블 추가 시 2단계 권한 부여도 재실행한다. 새 장소는 `tourism-sql.py --place-code 장소코드`로, 새 투어패스 상품·가맹점은 `tourpass-sql.py` 재적용으로 추가한다([투어패스 적재](data-collection/tourpass-data.md#적재)).
2. 앱 전용 DB 계정에 권한을 부여하고 연결 환경 변수를 설정한다.

   ```sql
   CREATE ROLE tourpass LOGIN;
   -- psql에서 \password tourpass로 비밀번호를 설정한다.
   GRANT CONNECT ON DATABASE siheung_tourpass TO tourpass;
   GRANT USAGE ON SCHEMA public TO tourpass;
   GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO tourpass;
   GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO tourpass;
   ```

   ```sh
   export TOURPASS_DB_URL='jdbc:postgresql://127.0.0.1:5432/siheung_tourpass'
   export TOURPASS_DB_USER='tourpass'
   read -r -s TOURPASS_DB_PASSWORD
   export TOURPASS_DB_PASSWORD
   ```

   외부 Tomcat 11에서 `TOURPASS_DB_URL`을 설정하면 WAR에 포함된 PostgreSQL JDBC 드라이버를 사용한다. 이 변수를 설정하지 않으면 JNDI `java:comp/env/jdbc/TourpassDB`를 사용하므로 Tomcat의 `lib/`에 PostgreSQL JDBC 드라이버를 둔다.
3. WAR를 빌드·실행한다. 내장 Tomcat의 포트는 `--server.port=8081`로 변경할 수 있다. 외부 Tomcat 11에서는 WAR를 `webapps/`에 복사한 뒤 `bin/catalina.sh run`을 실행한다.

   외부 Tomcat에서 API의 자원별 TRACE 거부 응답을 사용하려면 이 앱만 제공하는 Tomcat 서비스의 Connector에 `allowTrace="true"`를 설정한다. 이 설정은 요청을 앱으로 전달하며, 앱이 TRACE를 거부하고 API 자원별 `Allow`를 반환한다. 기본 설정에서는 Tomcat이 앱에 전달하기 전에 TRACE를 거부한다.

   ```sh
   mvn -f backend/pom.xml clean package
   java -jar backend/target/siheung-tourpass.war
   ```

실제 관광 자료의 승인·전환은 [데이터 안내](data-collection/tourism-data.md#적재)를 따른다.

## 카카오 로그인 설정

[카카오 로그인 REST API 안내](https://developers.kakao.com/docs/ko/kakaologin/rest-api)에 따라 로그인 활성화 후 Redirect URI(로컬 기본 `http://localhost:8080/siheung-tourpass/login/kakao/callback`, 배포 시 HTTPS 주소)를 등록한다(회원번호만 사용, 이메일·프로필 동의 불필요).

로컬 환경에 `TOURPASS_KAKAO_CLIENT_ID`, `TOURPASS_KAKAO_REDIRECT_URI`(Client Secret 사용 시 `TOURPASS_KAKAO_CLIENT_SECRET` 포함)를 설정하고 재시작한다. 미설정 시 로그인 버튼은 준비 중으로 표시된다.
