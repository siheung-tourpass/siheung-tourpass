package kr.ac.siheung.tourpass.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import kr.ac.siheung.tourpass.controller.ApiHandler.Reply;
import kr.ac.siheung.tourpass.service.AdminService;
import kr.ac.siheung.tourpass.service.CatalogService;
import kr.ac.siheung.tourpass.service.FeedbackService;
import kr.ac.siheung.tourpass.service.Input;
import kr.ac.siheung.tourpass.service.JourneyService;
import kr.ac.siheung.tourpass.service.OntologyService;
import kr.ac.siheung.tourpass.service.PassService;
import kr.ac.siheung.tourpass.service.PlaceFeedbackService;
import kr.ac.siheung.tourpass.service.RecommendationService;
import kr.ac.siheung.tourpass.service.RedemptionService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import static kr.ac.siheung.tourpass.controller.ApiHandler.*;

@RestController
@RequestMapping("/api/v1")
public class ApiController {
    private static final String ID_PATTERN = "^[1-9][0-9]{0,18}$";
    private final ApiHandler api = new ApiHandler();
    private final CatalogService catalog = new CatalogService();
    private final PassService passes = new PassService();
    private final JourneyService journeys = new JourneyService();
    private final RedemptionService redemption = new RedemptionService();
    private final FeedbackService feedback = new FeedbackService();
    private final OntologyService ontology = new OntologyService();
    private final AdminService admin = new AdminService();

    // ── 공개 ──────────────────────────────────────────────────────────────────

    @GetMapping("")
    @Operation(tags = "공개 · 시작점", summary = "현재 인증 상태와 이어서 호출할 수 있는 API 링크를 알려 준다.",
        description = "현재 인증 상태와 이어서 호출할 수 있는 API 링크를 알려 준다.\n\n인증하면 `user`에 계정 정보를, 아니면 null을 반환한다. `_links`는 역할별로 다르다.",
        responses = @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Index.class))))
    public void index(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(Collections.singletonMap("user", x.user())));
    }

    @GetMapping("/products")
    @Operation(tags = "공개 · 상품", summary = "활성 투어패스 상품 목록을 페이지로 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.ProductPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void products(HttpServletRequest request, HttpServletResponse response) throws IOException {
        catalogList("products", request, response);
    }

    @GetMapping("/products/{id}")
    @Operation(tags = "공개 · 상품", summary = "상품 정보와 포함된 혜택을 함께 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Product.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void product(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        catalogDetail("products", id, request, response);
    }

    @GetMapping("/merchants")
    @Operation(tags = "공개 · 가맹점", summary = "가맹점 목록을 조회한다. 지역으로 좁힐 수 있다.",
        parameters = @Parameter(name = "regionId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.MerchantPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_CONCEPT")
        })
    public void merchants(HttpServletRequest request, HttpServletResponse response) throws IOException {
        catalogList("merchants", request, response);
    }

    @GetMapping("/merchants/{id}")
    @Operation(tags = "공개 · 가맹점", summary = "가맹점 정보와 제공 혜택을 함께 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Merchant.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void merchant(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        catalogDetail("merchants", id, request, response);
    }

    @GetMapping("/places/{id}")
    @Operation(tags = "공개 · 장소·추천", summary = "승인된 장소의 소개, 지역, 테마, 동반 유형, 출처를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Place.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND (승인되지 않은 장소 포함)")
        })
    public void place(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(ontology.place(x.connection(), Input.id(id))));
    }

    @GetMapping("/recommendation-options")
    @Operation(tags = "공개 · 장소·추천", summary = "추천 조건으로 고를 수 있는 테마·동반 유형·지역을 알려 준다.",
        responses = @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RecommendationOptions.class))))
    public void options(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(ontology.options(x.connection())));
    }

    @GetMapping("/recommendations")
    @Operation(tags = "공개 · 장소·추천", summary = "장소 추천",
        description = "지역·테마·동반 유형에 맞는 장소를 점수순으로 최대 3곳 추천하고 추천 이유와 관련 혜택을 함께 준다. 지역은 필터, 테마·동반 유형은 순위 기준이다.\n\n인증한 방문객에게는 개인화 점수와 `myPassAvailability`를 포함한다.",
        parameters = {
            @Parameter(name = "regionId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
            @Parameter(name = "themeId", in = ParameterIn.QUERY, description = "여러 번 지정할 수 있다.", array = @ArraySchema(schema = @Schema(type = "string", pattern = ID_PATTERN))),
            @Parameter(name = "companionId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Recommendations.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_CONCEPT")
        })
    public void recommend(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(new RecommendationService().recommend(x.connection(), x.userId(), x.role(), x.query())));
    }

    // ── 방문객 ────────────────────────────────────────────────────────────────

    @GetMapping("/me/journeys")
    @Operation(tags = "방문객 · 여행", summary = "내 여행 목록을 상태별로 조회한다.",
        parameters = @Parameter(name = "status", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"PLANNING", "CONFIRMED", "ARCHIVED"})),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.JourneySummaryPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void listJourneys(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> ok(CatalogService.page(journeys.list(x.connection(), x.userId(), Input.param(x.query().get("status"))), x.query())));
    }

    @PostMapping("/me/journeys")
    @Operation(tags = "방문객 · 여행", summary = "이름과 여행 날짜로 새 여행을 제작 중(PLANNING) 상태로 만든다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyCreate.class),
            examples = @ExampleObject(value = "{\"name\": \"시흥 하루 여행\", \"travelDate\": \"2026-12-01\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void createJourney(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var journey = journeys.create(x.connection(), x.userId(), x.body());
            return created(journey, x.path() + "/" + journey.get("id"));
        });
    }

    @GetMapping("/me/journeys/{id}")
    @Operation(tags = "방문객 · 여행", summary = "내 여행의 카드 목록, 연결된 이용권, 연결 이력을 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void getJourney(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH,DELETE", x -> ok(journeys.detail(x.connection(), x.userId(), Input.id(id))));
    }

    @PatchMapping("/me/journeys/{id}")
    @Operation(tags = "방문객 · 여행", summary = "여행 수정·상태 전환·이용권 연결",
        description = "이름·날짜를 바꾸거나, 확정·보관 상태로 전환하거나, 이용권을 연결·해제한다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 여행\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, JOURNEY_EMPTY"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "INVALID_JOURNEY_TRANSITION, JOURNEY_LOCKED, JOURNEY_COMPLETED (사용 완료한 여행의 이름·날짜 변경)")
        })
    public void updateJourney(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH,DELETE", x -> ok(journeys.save(x.connection(), x.userId(), Input.id(id), x.body())));
    }

    @DeleteMapping("/me/journeys/{id}")
    @Operation(tags = "방문객 · 여행", summary = "제작 중인 여행을 삭제한다.",
        responses = {
            @ApiResponse(responseCode = "204", description = "성공(본문 없음)"),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "JOURNEY_LOCKED (제작 중이 아닌 여행)")
        })
    public void deleteJourney(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH,DELETE", x -> {
            Input.fields(x.body(), "");
            journeys.delete(x.connection(), x.userId(), Input.id(id));
            return new Reply(204, null, null);
        });
    }

    @PostMapping("/me/journeys/{id}/places")
    @Operation(tags = "방문객 · 여행 카드", summary = "제작 중인 여행에 장소·가맹점·행사·음식점 카드를 담는다.",
        description = "제작 중인 여행에 카드를 새로 담으면 201과 카드 조회 경로를 담은 Location 헤더를 반환한다. 이미 담긴 카드라면 200을 반환한다. 두 응답 모두 여행 전체를 담는다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyCardAdd.class),
            examples = @ExampleObject(value = "{\"placeId\": \"1\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "이미 담긴 카드가 있어 현재 여행을 반환함", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "201", description = "카드를 생성하고 갱신된 여행을 반환함", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "JOURNEY_LOCKED")
        })
    public void addCard(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "POST", x -> {
            var added = journeys.add(x.connection(), x.userId(), Input.id(id), x.body());
            return added.createdId() == null ? ok(added.journey()) : created(added.journey(), x.path() + "/" + added.createdId());
        });
    }

    @GetMapping("/me/journeys/{id}/places/{item}")
    @Operation(tags = "방문객 · 여행 카드", summary = "내 여행에 담긴 카드 한 장을 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "카드 조회 성공", content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyPlace.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void getCard(@PathVariable String id, @PathVariable String item, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,DELETE", x -> ok(journeys.card(x.connection(), x.userId(), Input.id(id), Input.id(item))));
    }

    @DeleteMapping("/me/journeys/{id}/places/{item}")
    @Operation(tags = "방문객 · 여행 카드", summary = "제작 중인 여행에서 카드를 뺀다.",
        description = "제작 중인 여행에서 카드를 뺀다.\n\n현재 동작: 204가 아니라 200과 여행 전체를 반환한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "JOURNEY_LOCKED")
        })
    public void deleteCard(@PathVariable String id, @PathVariable String item, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,DELETE", x -> ok(journeys.item(x.connection(), x.userId(), Input.id(id), Input.id(item), "delete", x.body())));
    }

    @PutMapping("/me/journeys/{id}/places/{item}/record")
    @Operation(tags = "방문객 · 여행 카드", summary = "카드에 방문일·메모·별점을 기록한다. 방문 인증은 아니다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyRecord.class),
            examples = @ExampleObject(value = "{\"visitedOn\": \"2026-10-01\", \"note\": \"좋았던 곳\", \"rating\": 5}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void recordCard(@PathVariable String id, @PathVariable String item, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "PUT", x -> ok(journeys.item(x.connection(), x.userId(), Input.id(id), Input.id(item), "record", x.body())));
    }

    @PostMapping("/me/journeys/{id}/places/{item}/move")
    @Operation(tags = "방문객 · 여행 카드", summary = "카드를 위나 아래로 한 칸 옮긴다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.JourneyMove.class),
            examples = @ExampleObject(value = "{\"direction\": \"UP\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Journey.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "JOURNEY_LOCKED")
        })
    public void moveCard(@PathVariable String id, @PathVariable String item, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "POST", x -> ok(journeys.item(x.connection(), x.userId(), Input.id(id), Input.id(item), "move", x.body())));
    }

    @GetMapping("/me/passes")
    @Operation(tags = "방문객 · 이용권", summary = "내 이용권 목록을 상태별로 조회한다.",
        parameters = @Parameter(name = "status", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"ACTIVE", "EXPIRED", "CANCELLED", "NOT_STARTED"})),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassSummaryPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void listPasses(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> ok(CatalogService.page(passes.list(x.connection(), x.userId(), x.query()), x.query())));
    }

    @PostMapping("/me/passes")
    @Operation(tags = "방문객 · 이용권", summary = "상품으로 24시간 이용권을 발급한다. 사용 중인 이용권이 있으면 거절한다.",
        description = "상품 가격으로 24시간 이용권을 시연 결제로 발급한다. 포함 혜택은 각 1회 쓸 수 있다. 0원 상품은 PRODUCT_INACTIVE로 거절한다. journeyId를 주면 그 여행에 연결하고, 오늘 이후 여행 날짜면 그날 0시(한국 시간)에 시작한다. 기간이 겹치는 취소되지 않은 이용권이 있으면 ACTIVE_PASS_EXISTS로 거절한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PassIssue.class),
            examples = @ExampleObject(value = "{\"productId\": \"1\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "ACTIVE_PASS_EXISTS, PRODUCT_INACTIVE, NO_ISSUABLE_BENEFITS")
        })
    public void issuePass(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var pass = passes.issue(x.connection(), x.userId(), x.body());
            return created(pass, "/me/passes/" + pass.get("id"));
        });
    }

    @GetMapping("/me/passes/{id}")
    @Operation(tags = "방문객 · 이용권", summary = "이용권 코드와 혜택별 사용 가능 여부·잔여 횟수를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void passDetail(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(passes.detail(x.connection(), x.userId(), Input.id(id), false)));
    }

    @PutMapping("/me/passes/{id}/refund")
    @Operation(tags = "방문객 · 이용권", summary = "혜택을 쓰지 않은 만료 전 이용권을 환불(취소)한다.",
        description = "혜택을 하나도 쓰지 않은 만료 전 이용권을 환불(취소)한다. 연결된 여행을 사용 완료했으면 거부한다. 시연 결제의 취소이며 연결된 여행에서 해제된다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Cancellation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "PASS_USED, PASS_EXPIRED, PASS_CANCELLED, PASS_TRIP_COMPLETED")
        })
    public void refund(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "PUT", x -> {
            Input.fields(x.body(), "");
            return ok(passes.refund(x.connection(), x.userId(), Input.id(id)));
        });
    }

    @GetMapping("/me/redemptions")
    @Operation(tags = "방문객 · 혜택 사용 이력", summary = "내 혜택 사용 내역을 조회한다. 이용권으로 좁힐 수 있다.",
        parameters = @Parameter(name = "passId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void history(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(CatalogService.page(redemption.history(x.connection(), x.userId(), false, Input.param(x.query().get("passId"))), x.query())));
    }

    @GetMapping("/me/redemptions/{id}")
    @Operation(tags = "방문객 · 혜택 사용 이력", summary = "혜택 사용 한 건의 내용과 평가 작성 여부를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Redemption.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void redemption(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(redemption.detail(x.connection(), x.userId(), Input.id(id), false)));
    }

    @GetMapping("/me/redemptions/{id}/feedback")
    @Operation(tags = "방문객 · 혜택 평가", summary = "내가 작성한 혜택 평가를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionFeedback.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void getFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST,PUT,DELETE", x -> ok(feedback.get(x.connection(), x.userId(), Input.id(id))));
    }

    @PostMapping("/me/redemptions/{id}/feedback")
    @Operation(tags = "방문객 · 혜택 평가", summary = "사용한 혜택에 별점·이유·의견을 처음 작성한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionFeedbackSave.class),
            examples = @ExampleObject(value = "{\"rating\": 5, \"reasons\": [\"INTEREST\"], \"comment\": \"만족\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionFeedback.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_FEEDBACK")
        })
    public void createFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST,PUT,DELETE", x -> created(feedback.save(x.connection(), x.userId(), Input.id(id), x.body(), true), x.path()));
    }

    @PutMapping("/me/redemptions/{id}/feedback")
    @Operation(tags = "방문객 · 혜택 평가", summary = "작성한 혜택 평가를 전체 교체한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionFeedbackSave.class),
            examples = @ExampleObject(value = "{\"rating\": 5, \"reasons\": [\"INTEREST\"], \"comment\": \"만족\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionFeedback.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void replaceFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST,PUT,DELETE", x -> ok(feedback.save(x.connection(), x.userId(), Input.id(id), x.body(), false)));
    }

    @DeleteMapping("/me/redemptions/{id}/feedback")
    @Operation(tags = "방문객 · 혜택 평가", summary = "작성한 혜택 평가를 삭제한다.",
        responses = {
            @ApiResponse(responseCode = "204", description = "성공(본문 없음)"),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void deleteFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST,PUT,DELETE", x -> {
            Input.fields(x.body(), "");
            feedback.delete(x.connection(), x.userId(), Input.id(id));
            return new Reply(204, null, null);
        });
    }

    @GetMapping("/me/places/{id}/feedback")
    @Operation(tags = "방문객 · 관광지 평가", summary = "장소에 남긴 내 평가를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceFeedback.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void getPlaceFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PUT,DELETE", x -> ok(new PlaceFeedbackService().get(x.connection(), x.userId(), Input.id(id))));
    }

    @PutMapping("/me/places/{id}/feedback")
    @Operation(tags = "방문객 · 관광지 평가", summary = "장소에 별점·의견을 작성하거나 수정한다.",
        description = "장소에 별점·의견을 작성하거나 수정한다.\n\n처음 저장하면 201과 `Location`, 이후에는 200을 반환한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceFeedbackSave.class),
            examples = @ExampleObject(value = "{\"rating\": 5, \"comment\": \"다시 가고 싶어요\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceFeedback.class))),
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceFeedback.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void savePlaceFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PUT,DELETE", x -> {
            var key = Input.id(id);
            var service = new PlaceFeedbackService();
            boolean exists = !service.current(x.connection(), x.userId(), key).isEmpty();
            var result = service.save(x.connection(), x.userId(), key, x.body());
            return exists ? ok(result) : created(result, x.path());
        });
    }

    @DeleteMapping("/me/places/{id}/feedback")
    @Operation(tags = "방문객 · 관광지 평가", summary = "장소에 남긴 내 평가를 삭제한다.",
        responses = {
            @ApiResponse(responseCode = "204", description = "성공(본문 없음)"),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void deletePlaceFeedback(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PUT,DELETE", x -> {
            Input.fields(x.body(), "");
            new PlaceFeedbackService().delete(x.connection(), x.userId(), Input.id(id));
            return new Reply(204, null, null);
        });
    }

    // ── 담당자 ────────────────────────────────────────────────────────────────

    @GetMapping("/merchant/assignments")
    @Operation(tags = "담당자 · 담당 가맹점", summary = "로그인한 담당자에게 배정된 가맹점을 조회한다.",
        responses = @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Assignments.class))))
    public void assignments(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(redemption.assignments(x.connection(), x.userId())));
    }

    @PostMapping("/merchant/pass-lookups")
    @Operation(tags = "담당자 · 이용권 확인", summary = "이용권 코드 조회",
        description = "이용권 코드로 이 가맹점의 혜택을 조회하고 사용 확정에 쓸 5분짜리 확인 토큰을 만든다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PassLookupCreate.class),
            examples = @ExampleObject(value = "{\"merchantId\": \"1\", \"code\": \"이용권 코드\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassLookup.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN (역할 불일치), 담당하지 않는 가맹점도 FORBIDDEN, CSRF_INVALID"),
            @ApiResponse(responseCode = "404", description = "PASS_CODE_NOT_FOUND")
        })
    public void lookup(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "POST", x -> {
            var result = redemption.createLookup(x.connection(), x.userId(), x.body());
            return created(result, "/merchant/pass-lookups/" + result.get("id"));
        });
    }

    @GetMapping("/merchant/pass-lookups/{token}")
    @Operation(tags = "담당자 · 이용권 확인", summary = "만들어 둔 확인 토큰과 혜택 상태를 다시 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassLookup.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN (역할 불일치), 담당이 해제된 가맹점도 FORBIDDEN"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void passLookup(@PathVariable String token, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(redemption.getLookup(x.connection(), x.userId(), token)));
    }

    @GetMapping("/merchant/redemptions")
    @Operation(tags = "담당자 · 혜택 사용 처리", summary = "담당 가맹점의 혜택 사용 이력을 조회한다.",
        parameters = @Parameter(name = "merchantId", in = ParameterIn.QUERY, required = true, schema = @Schema(type = "string", pattern = ID_PATTERN)),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN (역할 불일치), 담당하지 않는 가맹점도 FORBIDDEN")
        })
    public void listMerchantRedemptions(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> ok(CatalogService.page(redemption.history(x.connection(), x.userId(), true, Input.param(x.query().get("merchantId"))), x.query())));
    }

    @PostMapping("/merchant/redemptions")
    @Operation(tags = "담당자 · 혜택 사용 처리", summary = "혜택 사용 확정",
        description = "확인 토큰으로 혜택을 사용 처리해 잔여 횟수를 차감한다. 토큰은 한 번만 쓸 수 있다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.RedemptionCreate.class),
            examples = @ExampleObject(value = "{\"confirmationToken\": \"조회 응답의 토큰\", \"issuedBenefitId\": \"1\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Redemption.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN (역할 불일치), 담당하지 않거나 다른 이용권의 혜택도 FORBIDDEN, CSRF_INVALID"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "CONFIRMATION_INVALID, CONFIRMATION_USED, CONFIRMATION_EXPIRED, BENEFIT_ALREADY_USED, MERCHANT_INACTIVE, BENEFIT_INACTIVE, PASS_EXPIRED, PASS_CANCELLED, PASS_NOT_STARTED")
        })
    public void confirmMerchantRedemption(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var result = redemption.confirmLookup(x.connection(), x.userId(), x.body());
            return created(result, "/merchant/redemptions/" + result.get("id"));
        });
    }

    @GetMapping("/merchant/redemptions/{id}")
    @Operation(tags = "담당자 · 혜택 사용 처리", summary = "담당 가맹점의 혜택 사용 한 건을 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Redemption.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void merchantRedemption(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(redemption.detail(x.connection(), x.userId(), Input.id(id), true)));
    }

    // ── 관리자 ────────────────────────────────────────────────────────────────

    @GetMapping("/admin/passes")
    @Operation(tags = "관리자 · 이용권", summary = "전체 이용권을 소유자·상태로 조회한다.",
        parameters = {
            @Parameter(name = "ownerId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
            @Parameter(name = "status", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"ACTIVE", "EXPIRED", "CANCELLED", "NOT_STARTED"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassSummaryPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminPasses(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> {
            var owner = Input.param(x.query().get("ownerId"));
            if (owner != null) Input.id(owner);
            return ok(CatalogService.page(passes.list(x.connection(), owner, x.query()), x.query()));
        });
    }

    @GetMapping("/admin/passes/{id}")
    @Operation(tags = "관리자 · 이용권", summary = "이용권의 혜택과 사용 이력을 조회한다. 이용권 코드는 보여 주지 않는다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PassDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminPass(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(passes.detail(x.connection(), null, Input.id(id), true)));
    }

    @PutMapping("/admin/passes/{id}/cancellation")
    @Operation(tags = "관리자 · 이용권", summary = "사유를 남기고 이용권을 취소한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PassCancel.class),
            examples = @ExampleObject(value = "{\"reason\": \"시연 취소\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Cancellation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "PASS_EXPIRED")
        })
    public void cancel(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "PUT", x -> ok(passes.cancel(x.connection(), x.userId(), Input.id(id), x.body())));
    }

    @GetMapping("/admin/place-feedback")
    @Operation(tags = "관리자 · 평가 통계", summary = "장소별 응답 수, 평균 별점(소수 첫째 자리), 별점 분포를 조회한다. 응답이 없는 장소는 제외한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceFeedbackStatisticPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void placeFeedbackStatistics(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(CatalogService.page(new PlaceFeedbackService().statistics(x.connection()), x.query())));
    }

    @GetMapping("/admin/products")
    @Operation(tags = "관리자 · 상품", summary = "비활성을 포함한 상품 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminProductPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminProducts(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("products", request, response);
    }

    @PostMapping("/admin/products")
    @Operation(tags = "관리자 · 상품", summary = "새 상품을 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ProductCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"P_SAMPLE\", \"name\": \"시연 상품\", \"description\": \"설명\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminProduct.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminProduct(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("products", request, response);
    }

    @GetMapping("/admin/products/{id}")
    @Operation(tags = "관리자 · 상품", summary = "상품 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminProduct.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminProduct(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("products", id, request, response);
    }

    @PatchMapping("/admin/products/{id}")
    @Operation(tags = "관리자 · 상품", summary = "상품을 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ProductUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminProduct.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminProduct(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("products", id, request, response);
    }

    @GetMapping("/admin/merchants")
    @Operation(tags = "관리자 · 가맹점", summary = "비활성을 포함한 가맹점 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminMerchantPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminMerchants(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("merchants", request, response);
    }

    @PostMapping("/admin/merchants")
    @Operation(tags = "관리자 · 가맹점", summary = "새 가맹점을 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.MerchantCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"M_SAMPLE\", \"placeId\": \"1\", \"name\": \"시연 가맹점\", \"locationDescription\": \"가상 위치\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminMerchant.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE, REVIEW_REQUIRED")
        })
    public void createAdminMerchant(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("merchants", request, response);
    }

    @GetMapping("/admin/merchants/{id}")
    @Operation(tags = "관리자 · 가맹점", summary = "가맹점 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminMerchant.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminMerchant(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("merchants", id, request, response);
    }

    @PatchMapping("/admin/merchants/{id}")
    @Operation(tags = "관리자 · 가맹점", summary = "가맹점을 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.MerchantUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminMerchant.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "REVIEW_REQUIRED")
        })
    public void updateAdminMerchant(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("merchants", id, request, response);
    }

    @GetMapping("/admin/benefits")
    @Operation(tags = "관리자 · 혜택", summary = "비활성을 포함한 혜택 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"})),
            @Parameter(name = "productId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
            @Parameter(name = "merchantId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminBenefitPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminBenefits(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("benefits", request, response);
    }

    @PostMapping("/admin/benefits")
    @Operation(tags = "관리자 · 혜택", summary = "새 혜택을 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.BenefitCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"B_SAMPLE\", \"productId\": \"1\", \"merchantId\": \"1\", \"name\": \"무료 이용\", \"description\": \"설명\", \"benefitType\": \"FREE_ONCE\", \"basePriceWon\": null, \"discountWon\": null, \"payableWon\": 0, \"reservationNote\": \"예약 불필요\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminBenefit.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_CONCEPT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminBenefit(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("benefits", request, response);
    }

    @GetMapping("/admin/benefits/{id}")
    @Operation(tags = "관리자 · 혜택", summary = "혜택 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminBenefit.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminBenefit(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("benefits", id, request, response);
    }

    @PatchMapping("/admin/benefits/{id}")
    @Operation(tags = "관리자 · 혜택", summary = "혜택을 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.BenefitUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.AdminBenefit.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminBenefit(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("benefits", id, request, response);
    }

    @GetMapping("/admin/ontology/places")
    @Operation(tags = "관리자 · 온톨로지 장소", summary = "비활성을 포함한 장소 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"})),
            @Parameter(name = "regionId", in = ParameterIn.QUERY, schema = @Schema(type = "string", pattern = ID_PATTERN)),
            @Parameter(name = "reviewStatus", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"DRAFT", "APPROVED", "REJECTED"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.PlacePage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminPlaces(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("places", request, response);
    }

    @PostMapping("/admin/ontology/places")
    @Operation(tags = "관리자 · 온톨로지 장소", summary = "새 장소를 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"PLACE_SAMPLE\", \"name\": \"시연 장소\", \"regionId\": \"1\", \"description\": \"설명\", \"locationDescription\": \"가상 위치\", \"annotation\": {\"materialKind\": \"DEMO\", \"sourceUrl\": null, \"checkedOn\": null, \"evidenceNote\": \"시연 근거\"}, \"sources\": []}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Place.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_CONCEPT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminPlace(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("places", request, response);
    }

    @GetMapping("/admin/ontology/places/{id}")
    @Operation(tags = "관리자 · 온톨로지 장소", summary = "장소 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Place.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminPlace(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("places", id, request, response);
    }

    @PatchMapping("/admin/ontology/places/{id}")
    @Operation(tags = "관리자 · 온톨로지 장소", summary = "장소를 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.PlaceUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Place.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_CONCEPT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminPlace(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("places", id, request, response);
    }

    @PutMapping("/admin/ontology/places/{id}/review")
    @Operation(tags = "관리자 · 온톨로지 장소", summary = "장소를 승인·반려한다. 승인된 활성 장소만 공개·추천에 쓰인다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ReviewDecision.class),
            examples = @ExampleObject(value = "{\"status\": \"APPROVED\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Place.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "REVIEW_REQUIRED (근거·출처 부족)")
        })
    public void reviewPlace(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "PUT", x -> ok(ontology.reviewPlace(x.connection(), x.userId(), Input.id(id), x.body())));
    }

    @GetMapping("/admin/ontology/regions")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "비활성을 포함한 지역 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminRegions(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("regions", request, response);
    }

    @PostMapping("/admin/ontology/regions")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "새 지역을 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"REGION_SAMPLE\", \"name\": \"시연 지역\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminRegion(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("regions", request, response);
    }

    @GetMapping("/admin/ontology/regions/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "지역 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminRegion(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("regions", id, request, response);
    }

    @PatchMapping("/admin/ontology/regions/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "지역을 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminRegion(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("regions", id, request, response);
    }

    @GetMapping("/admin/ontology/themes")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "비활성을 포함한 테마 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminThemes(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("themes", request, response);
    }

    @PostMapping("/admin/ontology/themes")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "새 테마를 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"THEME_SAMPLE\", \"name\": \"시연 테마\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminTheme(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("themes", request, response);
    }

    @GetMapping("/admin/ontology/themes/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "테마 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminTheme(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("themes", id, request, response);
    }

    @PatchMapping("/admin/ontology/themes/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "테마를 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminTheme(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("themes", id, request, response);
    }

    @GetMapping("/admin/ontology/companion-types")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "비활성을 포함한 동반 유형 전체를 검색·필터로 조회한다.",
        parameters = {
            @Parameter(name = "q", in = ParameterIn.QUERY, description = "이름·코드 부분 일치(최대 100자)", schema = @Schema(type = "string")),
            @Parameter(name = "active", in = ParameterIn.QUERY, schema = @Schema(allowableValues = {"true", "false"}))
        },
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT")
        })
    public void adminCompanionTypes(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminList("companion-types", request, response);
    }

    @PostMapping("/admin/ontology/companion-types")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "새 동반 유형을 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptCreate.class),
            examples = @ExampleObject(value = "{\"code\": \"COMPANION_SAMPLE\", \"name\": \"시연 동반 유형\"}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RESOURCE")
        })
    public void createAdminCompanionType(HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminCreate("companion-types", request, response);
    }

    @GetMapping("/admin/ontology/companion-types/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "동반 유형 하나를 관리 정보까지 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void adminCompanionType(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminGet("companion-types", id, request, response);
    }

    @PatchMapping("/admin/ontology/companion-types/{id}")
    @Operation(tags = "관리자 · 온톨로지 분류", summary = "동반 유형을 수정하거나 활성·비활성으로 바꾼다. 보내는 필드만 바뀐다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ConceptUpdate.class),
            examples = @ExampleObject(value = "{\"name\": \"수정한 이름\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Concept.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void updateAdminCompanionType(@PathVariable String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        adminPatch("companion-types", id, request, response);
    }

    @GetMapping("/admin/ontology/relations")
    @Operation(tags = "관리자 · 온톨로지 관계", summary = "관계 유형별 목록을 조회한다.",
        parameters = @Parameter(name = "type", in = ParameterIn.QUERY, required = true, schema = @Schema(allowableValues = {"has-theme", "suitable-for", "sub-theme-of"})),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.RelationPage.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_RELATION_TYPE (type 누락 포함)")
        })
    public void listRelations(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var type = Input.param(x.query().get("type"));
            return ok(CatalogService.page(ontology.relations(x.connection(), type == null ? "" : type), x.query()));
        });
    }

    @PostMapping("/admin/ontology/relations")
    @Operation(tags = "관리자 · 온톨로지 관계", summary = "장소-테마, 장소-동반 유형, 테마 상하 관계를 등록한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.RelationCreate.class),
            examples = @ExampleObject(value = "{\"type\": \"has-theme\", \"fromId\": \"1\", \"toId\": \"1\", \"annotation\": {\"materialKind\": \"DEMO\", \"sourceUrl\": null, \"checkedOn\": null, \"evidenceNote\": \"시연 근거\"}}"))),
        responses = {
            @ApiResponse(responseCode = "201", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Relation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_RELATION_TYPE, INVALID_CONCEPT"),
            @ApiResponse(responseCode = "409", description = "DUPLICATE_RELATION, THEME_CYCLE")
        })
    public void createRelation(HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var body = x.body();
            Input.fields(body, "type,fromId,toId,annotation");
            var type = Input.text(body.get("type"), 30, false);
            var from = Input.id(body.get("fromId"));
            var to = Input.id(body.get("toId"));
            var result = ontology.relationSave(x.connection(), type, from, to, Collections.singletonMap("annotation", body.get("annotation")), true);
            return created(result, x.path() + "/" + type + "/" + from + "/" + to);
        });
    }

    @GetMapping("/admin/ontology/relations/{type}/{from}/{to}")
    @Operation(tags = "관리자 · 온톨로지 관계", summary = "관계 하나의 근거와 검토 상태를 조회한다.",
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Relation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_RELATION_TYPE"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND")
        })
    public void getRelation(@PathVariable String type, @PathVariable String from, @PathVariable String to, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH", x -> {
            OntologyService.validateRelation(type);
            return ok(ontology.relationGet(x.connection(), type, Input.id(from), Input.id(to)));
        });
    }

    @PatchMapping("/admin/ontology/relations/{type}/{from}/{to}")
    @Operation(tags = "관리자 · 온톨로지 관계", summary = "관계의 근거나 활성 여부를 수정한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.RelationUpdate.class),
            examples = @ExampleObject(value = "{\"active\": false}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Relation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_RELATION_TYPE, INVALID_CONCEPT"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "THEME_CYCLE")
        })
    public void updateRelation(@PathVariable String type, @PathVariable String from, @PathVariable String to, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH", x -> {
            OntologyService.validateRelation(type);
            return ok(ontology.relationSave(x.connection(), type, Input.id(from), Input.id(to), x.body(), false));
        });
    }

    @PutMapping("/admin/ontology/relations/{type}/{from}/{to}/review")
    @Operation(tags = "관리자 · 온톨로지 관계", summary = "관계를 승인·반려한다.",
        requestBody = @RequestBody(required = true, content = @Content(schema = @Schema(implementation = ApiSchemas.ReviewDecision.class),
            examples = @ExampleObject(value = "{\"status\": \"APPROVED\"}"))),
        responses = {
            @ApiResponse(responseCode = "200", description = "성공", content = @Content(schema = @Schema(implementation = ApiSchemas.Relation.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_INPUT, INVALID_RELATION_TYPE"),
            @ApiResponse(responseCode = "404", description = "NOT_FOUND"),
            @ApiResponse(responseCode = "409", description = "REVIEW_REQUIRED, THEME_CYCLE")
        })
    public void reviewRelation(@PathVariable String type, @PathVariable String from, @PathVariable String to, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "PUT", x -> {
            OntologyService.validateRelation(type);
            return ok(ontology.reviewRelation(x.connection(), x.userId(), type, Input.id(from), Input.id(to), x.body()));
        });
    }

    // ── 공통 위임 ──────────────────────────────────────────────────────────────

    private void catalogList(String collection, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(CatalogService.page(catalog.list(x.connection(), collection, Input.param(x.query().get("regionId"))), x.query())));
    }

    private void catalogDetail(String collection, String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET", x -> ok(catalog.detail(x.connection(), collection, Input.id(id))));
    }

    private void adminList(String collection, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> ok(CatalogService.page(admin.list(x.connection(), collection, x.query()), x.query())));
    }

    private void adminCreate(String collection, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,POST", x -> {
            var result = admin.save(x.connection(), collection, null, x.body());
            return created(result, x.path() + "/" + result.get("id"));
        });
    }

    private void adminGet(String collection, String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH", x -> ok(admin.get(x.connection(), collection, Input.id(id))));
    }

    private void adminPatch(String collection, String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        api.handle(request, response, "GET,PATCH", x -> ok(admin.save(x.connection(), collection, Input.id(id), x.body())));
    }
}
