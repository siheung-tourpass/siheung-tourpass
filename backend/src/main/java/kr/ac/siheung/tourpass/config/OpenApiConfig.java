package kr.ac.siheung.tourpass.config;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.tags.Tag;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import kr.ac.siheung.tourpass.controller.ApiSchemas;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic")
public class OpenApiConfig {
    private static final String BASE_DESCRIPTION = """
        현재 구현된 `/api/v1` API만 기능별로 묶어 보여 준다.

        **인증**: 쿠키 없이 요청마다 Basic 인증을 사용한다. Scalar의 인증 설정에 시연 계정을 입력한다. 경로 접두사로 역할이 정해진다.
        `/me/`는 VISITOR, `/merchant/`는 STAFF, `/admin/`은 ADMIN이며 그 외는 공개다. 잘못된 인증 정보는 공개 경로에서도 401이다.
        401 응답에는 `WWW-Authenticate: Basic`이 포함되므로 브라우저가 자체 로그인 창을 띄울 수 있다.

        **변경 요청**: POST·PUT·PATCH·DELETE에는 `X-CSRF-Token: api` 헤더가 필요하다. 없으면 인증 후 403 `CSRF_INVALID`다.

        **본문**: `application/json`만 받으며(그 외 415 `UNSUPPORTED_MEDIA_TYPE`) 최대 64KB다. 모르는 필드·중복 키·잘못된 JSON은 400 `INVALID_INPUT`이다.

        **공통 동작**: 모든 경로는 끝에 `/`를 붙여도 같다. GET 경로는 HEAD, 모든 경로는 OPTIONS(204와 `Allow` 헤더)도 받는다. 자원이 허용하지 않는 메서드(TRACE 포함)는 인증 확인 후 405 `METHOD_NOT_ALLOWED`와 해당 자원의 `Allow`를 반환한다. API가 구현하지 않은 확장 메서드는 501 `METHOD_NOT_IMPLEMENTED`를 반환한다. 없는 경로는 404 `NOT_FOUND`다.
        같은 쿼리 파라미터를 반복하면 400이다(`themeId` 제외). 모든 응답은 `Cache-Control: no-store`다. JSON 응답에는 역할·상태에 따라 달라지는 `_links`가 있으며 ID는 문자열이다.

        **오류**: 모든 오류는 `ErrorResponse` 형식이다. `fieldErrors`는 항상 빈 배열이다. 각 응답 설명은 해당 요청의 업무 오류 코드를 나열한다. 어느 요청에서나 500 `INTERNAL_ERROR`, 503 `RETRY_LATER`가 발생할 수 있다.
        """;

    @Bean
    public OpenAPI tourpassOpenApi() {
        return new OpenAPI()
            .info(new Info().title("시흥 투어패스 API").version("v1").description(BASE_DESCRIPTION))
            .addSecurityItem(new SecurityRequirement().addList("basicAuth"))
            .tags(List.of(
                tag("공개 · 시작점", "API 진입점. 로그인 없이 사용한다."),
                tag("공개 · 상품", "판매 중인 투어패스 상품을 조회한다."),
                tag("공개 · 가맹점", "혜택을 제공하는 가맹점을 조회한다."),
                tag("공개 · 장소·추천", "장소 정보를 보고 조건에 맞는 장소를 추천받는다."),
                tag("방문객 · 여행", "내 여행을 만들고 수정·확정·보관·삭제한다."),
                tag("방문객 · 여행 카드", "여행에 카드를 담고 빼고 순서를 바꾸며 방문 기록을 남긴다."),
                tag("방문객 · 이용권", "이용권을 발급받고 내 이용권과 혜택 잔여를 확인하며, 쓰지 않은 이용권을 환불한다."),
                tag("방문객 · 혜택 사용 이력", "내가 혜택을 사용한 내역을 확인한다."),
                tag("방문객 · 혜택 평가", "사용한 혜택을 평가한다. 추천 점수에 반영된다."),
                tag("방문객 · 관광지 평가", "장소 만족도를 평가한다. 혜택 평가·추천 점수와 별도로 집계한다."),
                tag("담당자 · 담당 가맹점", "내가 담당하는 가맹점을 확인한다."),
                tag("담당자 · 이용권 확인", "방문객의 이용권 코드를 확인해 사용 가능한 혜택을 조회한다."),
                tag("담당자 · 혜택 사용 처리", "혜택을 사용 처리하고 가맹점 사용 이력을 조회한다."),
                tag("관리자 · 이용권", "발급된 전체 이용권을 조회하고 취소한다."),
                tag("관리자 · 평가 통계", "관광지 평가를 장소별로 집계해 본다."),
                tag("관리자 · 상품", "투어패스 상품을 등록·수정한다."),
                tag("관리자 · 가맹점", "가맹점을 등록·수정한다."),
                tag("관리자 · 혜택", "상품과 가맹점을 잇는 혜택을 등록·수정한다."),
                tag("관리자 · 온톨로지 장소", "추천에 쓰는 장소를 등록·수정·검토한다."),
                tag("관리자 · 온톨로지 분류", "지역·테마·동반 유형 분류를 관리한다."),
                tag("관리자 · 온톨로지 관계", "장소-테마, 장소-동반 유형, 테마 상하 관계를 등록·수정·검토한다.")
            ));
    }

    @Bean
    public OpenApiCustomizer tourpassApiContractCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) return;
            if (openApi.getComponents() == null) openApi.setComponents(new Components());
            ModelConverters.getInstance().readAll(ApiSchemas.ErrorResponse.class)
                .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
            var errorContent = new Content().addMediaType("application/json",
                new MediaType().schema(new Schema<>().$ref("#/components/schemas/ErrorResponse")));
            var locationHeader = new Header().description("생성된 자원의 경로").schema(new StringSchema());
            int[] pathCounts = new int[4];
            int[] opCounts = new int[4];

            for (Map.Entry<String, PathItem> entry : openApi.getPaths().entrySet()) {
                String path = entry.getKey();
                int bucket = roleBucket(path);
                boolean isPublic = bucket == 0;
                pathCounts[bucket]++;
                for (Map.Entry<PathItem.HttpMethod, Operation> opEntry : entry.getValue().readOperationsMap().entrySet()) {
                    PathItem.HttpMethod method = opEntry.getKey();
                    Operation op = opEntry.getValue();
                    opCounts[bucket]++;
                    boolean mutating = method != PathItem.HttpMethod.GET && method != PathItem.HttpMethod.HEAD && method != PathItem.HttpMethod.OPTIONS;

                    enrichPathParameters(op);
                    if (isPublic) {
                        op.setSecurity(List.of(new SecurityRequirement(), new SecurityRequirement().addList("basicAuth")));
                    }
                    if (mutating) {
                        addCsrfHeader(op);
                    }
                    var responses = op.getResponses();
                    if (responses != null) {
                        if (isPagedResponse(responses.get("200"))) {
                            addPagingParameters(op);
                        }
                        if (responses.containsKey("201")) {
                            responses.get("201").addHeaderObject("Location", locationHeader);
                        }
                        responses.forEach((code, resp) -> {
                            if (code.startsWith("4") && (resp.getContent() == null || resp.getContent().isEmpty())) {
                                resp.setContent(errorContent);
                            }
                        });
                        responses.putIfAbsent("401", new ApiResponse()
                            .description(isPublic ? "INVALID_CREDENTIALS (잘못된 인증 정보를 보낸 경우)" : "AUTH_REQUIRED, INVALID_CREDENTIALS")
                            .content(errorContent));
                        if (!isPublic) {
                            responses.putIfAbsent("403", new ApiResponse()
                                .description(mutating ? "FORBIDDEN (역할 불일치), CSRF_INVALID" : "FORBIDDEN (역할 불일치)")
                                .content(errorContent));
                        }
                        if (op.getRequestBody() != null) {
                            responses.putIfAbsent("415", new ApiResponse()
                                .description("UNSUPPORTED_MEDIA_TYPE")
                                .content(errorContent));
                        }
                    }
                }
            }

            int totalPaths = pathCounts[0] + pathCounts[1] + pathCounts[2] + pathCounts[3];
            int totalOps = opCounts[0] + opCounts[1] + opCounts[2] + opCounts[3];
            String summary = """

                ## 구현 현황

                전체 **%d개 경로, %d개 요청**이 구현되어 있다. 아래 그룹은 이 페이지의 묶음 이름과 같으며, 위 검색창에 그룹 이름을 입력해 좁힐 수 있다.

                | 역할 | 경로 | 요청 | 기능 |
                | --- | --- | --- | --- |
                | 공개 | %d | %d | 상품·가맹점·장소 조회, 추천 |
                | 방문객 | %d | %d | 여행 구성·기록, 이용권 발급·조회·환불, 혜택 이력, 혜택·관광지 평가 |
                | 담당자 | %d | %d | 담당 가맹점, 이용권 코드 확인, 혜택 사용 처리·이력 |
                | 관리자 | %d | %d | 이용권 조회·취소, 평가 통계, 상품·가맹점·혜택 관리, 온톨로지 관리·검토 |
                """.formatted(
                totalPaths, totalOps,
                pathCounts[0], opCounts[0],
                pathCounts[1], opCounts[1],
                pathCounts[2], opCounts[2],
                pathCounts[3], opCounts[3]
            );
            openApi.getInfo().setDescription(BASE_DESCRIPTION + summary);
        };
    }

    private static Tag tag(String name, String description) {
        return new Tag().name(name).description(description);
    }

    private static int roleBucket(String path) {
        if (path.startsWith("/api/v1/me/")) return 1;
        if (path.startsWith("/api/v1/merchant/")) return 2;
        if (path.startsWith("/api/v1/admin/")) return 3;
        return 0;
    }

    private static void addCsrfHeader(Operation op) {
        var params = ensureParams(op);
        if (params.stream().anyMatch(p -> "X-CSRF-Token".equals(p.getName()))) return;
        var schema = new StringSchema();
        schema.setEnum(List.of("api"));
        schema.setDefault("api");
        params.add(new HeaderParameter()
            .name("X-CSRF-Token")
            .required(true)
            .description("변경 요청 필수 헤더")
            .schema(schema));
    }

    private static boolean isPagedResponse(ApiResponse ok) {
        if (ok == null || ok.getContent() == null) return false;
        MediaType json = ok.getContent().get("application/json");
        if (json == null || json.getSchema() == null) return false;
        String ref = json.getSchema().get$ref();
        return ref != null && ref.endsWith("Page");
    }

    private static void addPagingParameters(Operation op) {
        var params = ensureParams(op);
        if (params.stream().noneMatch(p -> "page".equals(p.getName()))) {
            var schema = new IntegerSchema().minimum(BigDecimal.ONE);
            schema.setDefault(1);
            params.add(new QueryParameter().name("page").schema(schema));
        }
        if (params.stream().noneMatch(p -> "size".equals(p.getName()))) {
            var schema = new IntegerSchema().minimum(BigDecimal.ONE).maximum(BigDecimal.valueOf(100));
            schema.setDefault(20);
            params.add(new QueryParameter().name("size").schema(schema));
        }
    }

    private static void enrichPathParameters(Operation op) {
        if (op.getParameters() == null) return;
        for (Parameter param : op.getParameters()) {
            if (!"path".equals(param.getIn()) || param.getSchema() == null) continue;
            switch (param.getName()) {
                case "id", "item", "from", "to" -> {
                    param.getSchema().setPattern("^[1-9][0-9]{0,18}$");
                    if (param.getExample() == null) param.setExample("1");
                    if ("item".equals(param.getName()) && param.getDescription() == null) {
                        param.setDescription("여행 카드 ID");
                    }
                }
                case "token" -> {
                    param.getSchema().setPattern("^[A-Za-z0-9_-]{22}$");
                    if (param.getDescription() == null) param.setDescription("조회 응답의 id");
                }
                case "type" -> {
                    for (String value : List.of("has-theme", "suitable-for", "sub-theme-of")) {
                        param.getSchema().addEnumItemObject(value);
                    }
                }
                default -> {}
            }
        }
    }

    private static List<Parameter> ensureParams(Operation op) {
        var params = op.getParameters();
        if (params == null) {
            params = new ArrayList<>();
            op.setParameters(params);
        }
        return params;
    }
}
