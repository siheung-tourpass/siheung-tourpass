package kr.ac.siheung.tourpass.controller;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

/** Request and response schemas for Springdoc OpenAPI generation. */
public final class ApiSchemas {
    private ApiSchemas() {}

    public record Link(String href, String method) {}
    public record ErrorDetail(String code, String message, List<Object> fieldErrors) {}
    public record ErrorResponse(ErrorDetail error) {}
    public record IndexUser(String id, String displayName, @Schema(allowableValues = {"VISITOR", "STAFF", "ADMIN"}) String role) {}
    public record Index(@Schema(nullable = true) IndexUser user, Map<String, Link> _links) {}

    public record ConceptRef(String id, String code, String name) {}
    public record RegionRef(String id, String name) {}
    public record PlaceSource(String id, String placeId, String sourceUrl, String checkedOn, String evidenceNote, String createdAt, String updatedAt) {}

    public record Benefit(
        String id, String code, String productId, String merchantId, String name, String description,
        @Schema(allowableValues = {"FREE_ONCE", "DISCOUNT"}) String benefitType, int useLimit,
        @Schema(nullable = true) Integer basePriceWon, @Schema(nullable = true) Integer discountWon,
        int payableWon, boolean reservationRequired, @Schema(nullable = true) String reservationNote,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice,
        String merchantName, String placeId, String locationDescription, String placeName, String regionName,
        Map<String, Link> _links
    ) {}

    public record Product(
        String id, String code, String name, String description, int durationHours,
        @Schema(description = "상품 가격. 0원이면 판매 준비 중") int priceWon,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice,
        List<Benefit> benefits, Map<String, Link> _links
    ) {}

    public record Merchant(
        String id, String code, String placeId, String name, String locationDescription,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice,
        String regionId, String regionName, List<Benefit> benefits, Map<String, Link> _links
    ) {}

    public record Place(
        String id, String code, String regionId, String name, String description, String locationDescription,
        @Schema(allowableValues = {"REAL", "DEMO"}) String materialKind,
        @Schema(nullable = true) String sourceUrl, @Schema(nullable = true) String checkedOn,
        String evidenceNote, @Schema(allowableValues = {"DRAFT", "APPROVED", "REJECTED"}) String reviewStatus,
        @Schema(nullable = true) String reviewedBy, @Schema(nullable = true) String reviewedAt,
        boolean active, String updatedAt, String createdAt, String notice, String regionName,
        Map<String, List<String>> themes, List<ConceptRef> companions, List<PlaceSource> sources,
        String modelRevision, RegionRef region, Map<String, Link> _links
    ) {}

    public record RecommendationOptions(List<ConceptRef> themes, List<ConceptRef> companionTypes, List<ConceptRef> regions, Map<String, Link> _links) {}
    public record MatchedTheme(List<String> path, String matchType, String selectedThemeId) {}
    public record RecommendationScore(double personal, double total, int feedbackCount, double base) {}
    public record PassBenefitRef(String benefitId, boolean demoOnly, String notice) {}
    public record MyPassAvailability(
        String checkedAt, boolean usable, String issuedBenefitId, String passId,
        @Schema(allowableValues = {"AVAILABLE", "MERCHANT_INACTIVE", "BENEFIT_INACTIVE", "PASS_EXPIRED", "PASS_CANCELLED", "PASS_NOT_STARTED", "BENEFIT_ALREADY_USED"}) String reason
    ) {}
    @Schema(description = "myPassAvailability는 비로그인이면 null, 방문객이면 배열이다.")
    public record RecommendationItem(
        Place place, List<MatchedTheme> matchedThemes, boolean companionMatched, RecommendationScore score,
        String personalizationReason, String explanation, List<PassBenefitRef> passBenefits,
        @Schema(nullable = true) List<MyPassAvailability> myPassAvailability, Map<String, Link> _links
    ) {}
    public record Recommendations(
        String modelRevision, List<RecommendationItem> items,
        @Schema(nullable = true, allowableValues = {"NO_MATCHING_PLACE"}) String emptyReason,
        String message, String notice, Map<String, Link> _links
    ) {}

    public record JourneySummary(
        String id, String ownerId, String name, @Schema(nullable = true) String travelDate,
        @Schema(allowableValues = {"PLANNING", "CONFIRMED", "ARCHIVED"}) String status,
        @Schema(nullable = true) String issuedPassId, String createdAt, String updatedAt, int placeCount,
        Map<String, Link> _links
    ) {}

    public record JourneyPlace(
        String id, String journeyId, @Schema(nullable = true) String placeId,
        @Schema(allowableValues = {"PLACE", "MERCHANT", "EVENT", "DINING"}) String cardKind,
        String cardKey, int position, String placeName, String regionName, String locationDescription,
        String materialKind, @Schema(nullable = true) String visitedOn, @Schema(nullable = true) String note,
        @Schema(nullable = true) Integer rating, boolean hasPhoto, Map<String, Link> _links
    ) {}

    public record BenefitPassLink(
        String id, String journeyId, String issuedPassId, String linkedAt,
        @Schema(nullable = true) String disconnectedAt, String productName, String startsAt, String expiresAt,
        @Schema(nullable = true) String cancelledAt, boolean demoOnly,
        @Schema(allowableValues = {"ACTIVE", "EXPIRED", "CANCELLED", "NOT_STARTED"}) String status, String notice
    ) {}

    @Schema(description = "benefitPass는 이용권이 연결된 경우에만 포함한다.")
    public record Journey(
        String id, String ownerId, String name, @Schema(nullable = true) String travelDate,
        @Schema(allowableValues = {"PLANNING", "CONFIRMED", "ARCHIVED"}) String status,
        @Schema(nullable = true) String issuedPassId, String createdAt, String updatedAt,
        List<JourneyPlace> places, PassDetail benefitPass, List<BenefitPassLink> benefitPassHistory,
        Map<String, Link> _links
    ) {}

    public record PassSummary(
        String id, String ownerId, String productId, String productName, String startsAt, String expiresAt,
        @Schema(nullable = true) String cancelledAt,
        @Schema(nullable = true, description = "방문객이 환불한 이용권은 '방문객 환불'.") String cancelReason,
        boolean demoOnly, @Schema(allowableValues = {"ACTIVE", "EXPIRED", "CANCELLED", "NOT_STARTED"}) String status,
        String notice, Map<String, Link> _links
    ) {}

    public record IssuedBenefit(
        String id, String passId, String benefitId, String merchantId, String placeId, String merchantName,
        String placeName, String regionName, String locationDescription, String benefitName, String description,
        @Schema(allowableValues = {"FREE_ONCE", "DISCOUNT"}) String benefitType, int useLimit,
        @Schema(nullable = true) Integer basePriceWon, @Schema(nullable = true) Integer discountWon,
        int payableWon, boolean reservationRequired, @Schema(nullable = true) String reservationNote,
        boolean demoOnly, int remainingCount, String createdAt, @Schema(nullable = true) String usedAt,
        boolean usable,
        @Schema(allowableValues = {"AVAILABLE", "MERCHANT_INACTIVE", "BENEFIT_INACTIVE", "PASS_EXPIRED", "PASS_CANCELLED", "PASS_NOT_STARTED", "BENEFIT_ALREADY_USED"}) String reason,
        String notice
    ) {}

    @Schema(description = "code는 방문객 본인 조회에만 포함하고, redemptions는 관리자 조회에만 포함한다.")
    public record PassDetail(
        String id, String ownerId, String productId, String code, String productName, int durationHours,
        @Schema(description = "구매 시 가격") int priceWon, String startsAt, String expiresAt, boolean demoOnly,
        @Schema(nullable = true) String cancelledAt, @Schema(nullable = true) String cancelledBy,
        @Schema(nullable = true) String cancelReason, String createdAt,
        @Schema(allowableValues = {"ACTIVE", "EXPIRED", "CANCELLED", "NOT_STARTED"}) String status,
        List<IssuedBenefit> benefits, List<Redemption> redemptions,
        @Schema(description = "방문객 조회에만 포함한다. 지금 환불할 수 있으면 true.") Boolean refundable,
        String notice, Map<String, Link> _links
    ) {}

    @Schema(description = "hasFeedback은 방문객 조회에만 포함한다.")
    public record Redemption(
        String id, String passId, String issuedBenefitId, String merchantId, String merchantName,
        String benefitName, String usedAt, Boolean hasFeedback, @Schema(allowableValues = {"SUCCESS"}) String result,
        Map<String, Link> _links
    ) {}

    public record RedemptionFeedback(
        String id, String redemptionId, int rating, @Schema(nullable = true) String comment,
        String createdAt, String updatedAt, List<String> reasons, List<ConceptRef> preservedThemes,
        Map<String, Link> _links
    ) {}

    public record PlaceFeedback(
        String placeId, int rating, @Schema(nullable = true) String comment, String updatedAt,
        Map<String, Link> _links
    ) {}

    public record Assignment(String merchantId, String name, boolean active, Map<String, Link> _links) {}
    @Schema(description = "페이지 정보 없이 담당 가맹점 전체를 반환한다.")
    public record Assignments(List<Assignment> items, Map<String, Link> _links) {}

    public record LookupBenefit(
        String issuedBenefitId, String benefitName, int remainingCount, boolean usable,
        @Schema(allowableValues = {"AVAILABLE", "MERCHANT_INACTIVE", "BENEFIT_INACTIVE", "PASS_EXPIRED", "PASS_CANCELLED", "PASS_NOT_STARTED", "BENEFIT_ALREADY_USED"}) String reason
    ) {}
    @Schema(description = "id와 confirmationToken은 같은 값이며 5분간 유효하다.")
    public record PassLookup(
        String id, String confirmationToken, String confirmationExpiresAt, boolean used,
        List<LookupBenefit> benefits, Map<String, Link> _links
    ) {}

    public record Cancellation(String passId, String cancelledBy, String reason, String cancelledAt, Map<String, Link> _links) {}

    public record AdminProduct(
        String id, String code, String name, String description, int durationHours,
        @Schema(description = "상품 가격. 0원이면 판매 준비 중") int priceWon,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice, Map<String, Link> _links
    ) {}

    public record AdminMerchant(
        String id, String code, String placeId, String name, String locationDescription,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice, Map<String, Link> _links
    ) {}

    public record AdminBenefit(
        String id, String code, String productId, String merchantId, String name, String description,
        @Schema(allowableValues = {"FREE_ONCE", "DISCOUNT"}) String benefitType, int useLimit,
        @Schema(nullable = true) Integer basePriceWon, @Schema(nullable = true) Integer discountWon,
        int payableWon, boolean reservationRequired, @Schema(nullable = true) String reservationNote,
        boolean demoOnly, boolean active, String createdAt, String updatedAt, String notice, Map<String, Link> _links
    ) {}

    @Schema(description = "지역·테마·동반 유형.")
    public record Concept(
        String id, String code, String name, boolean active, String createdAt, String updatedAt,
        String modelRevision, Map<String, Link> _links
    ) {}

    @Schema(description = "관계 유형에 따라 키가 다르다. has-theme은 placeId·themeId, suitable-for는 placeId·companionTypeId, sub-theme-of는 childThemeId·parentThemeId다.")
    public record Relation(
        String placeId, String themeId, String companionTypeId, String childThemeId, String parentThemeId,
        @Schema(allowableValues = {"REAL", "DEMO"}) String materialKind,
        @Schema(nullable = true) String sourceUrl, @Schema(nullable = true) String checkedOn,
        String evidenceNote, @Schema(allowableValues = {"DRAFT", "APPROVED", "REJECTED"}) String reviewStatus,
        @Schema(nullable = true) String reviewedBy, @Schema(nullable = true) String reviewedAt,
        boolean active, String updatedAt, String modelRevision, Map<String, Link> _links
    ) {}

    public record PlaceFeedbackStatistic(
        String placeId, String placeName, String regionName, int responseCount, double averageRating,
        int rating1, int rating2, int rating3, int rating4, int rating5
    ) {}

    public record ProductPage(List<Product> items, int page, int size, int total, Map<String, Link> _links) {}
    public record MerchantPage(List<Merchant> items, int page, int size, int total, Map<String, Link> _links) {}
    public record JourneySummaryPage(List<JourneySummary> items, int page, int size, int total, Map<String, Link> _links) {}
    public record PassSummaryPage(List<PassSummary> items, int page, int size, int total, Map<String, Link> _links) {}
    public record RedemptionPage(List<Redemption> items, int page, int size, int total, Map<String, Link> _links) {}
    public record AdminProductPage(List<AdminProduct> items, int page, int size, int total, Map<String, Link> _links) {}
    public record AdminMerchantPage(List<AdminMerchant> items, int page, int size, int total, Map<String, Link> _links) {}
    public record AdminBenefitPage(List<AdminBenefit> items, int page, int size, int total, Map<String, Link> _links) {}
    public record PlacePage(List<Place> items, int page, int size, int total, Map<String, Link> _links) {}
    public record ConceptPage(List<Concept> items, int page, int size, int total, Map<String, Link> _links) {}
    public record RelationPage(List<Relation> items, int page, int size, int total, Map<String, Link> _links) {}
    public record PlaceFeedbackStatisticPage(List<PlaceFeedbackStatistic> items, int page, int size, int total, Map<String, Link> _links) {}

    // Request bodies
    public record JourneyCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "시흥 하루 여행") String name,
        @Schema(format = "date", nullable = true, example = "2026-12-01") String travelDate
    ) {}

    @Schema(description = "PLANNING↔CONFIRMED→ARCHIVED 순서로만 전환한다. ARCHIVED는 되돌릴 수 없고, 이용권이 연결된 여행은 PLANNING으로 되돌리거나 삭제할 수 없다(JOURNEY_LOCKED). 장소가 없으면 CONFIRMED로 바꿀 수 없다.")
    public record JourneyUpdate(
        @Schema(maxLength = 100, example = "수정한 여행") String name,
        @Schema(format = "date", nullable = true) String travelDate,
        @Schema(allowableValues = {"PLANNING", "CONFIRMED", "ARCHIVED"}) String status,
        @Schema(nullable = true, pattern = "^[1-9][0-9]{0,18}$") String issuedPassId
    ) {}

    @Schema(description = "placeId와 cardKey 중 하나만 보낸다. cardKey는 `place:1`, `merchant:1`, `event:키`, `dining:키` 형식이다.")
    public record JourneyCardAdd(
        @Schema(pattern = "^[1-9][0-9]{0,18}$", example = "1") String placeId,
        @Schema(maxLength = 150) String cardKey
    ) {}

    @Schema(description = "세 필드 모두 필수이며 null을 보낼 수 있다. visitedOn은 오늘 이후일 수 없고 rating(1~5)은 visitedOn이 있어야 한다.")
    public record JourneyRecord(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "date", nullable = true, example = "2026-10-01") String visitedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, nullable = true, example = "좋았던 곳") String note,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "5", nullable = true, example = "5") Integer rating
    ) {}

    public record JourneyMove(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"UP", "DOWN"}, example = "UP") String direction
    ) {}

    public record PassIssue(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String productId,
        @Schema(pattern = "^[1-9][0-9]{0,18}$") String journeyId
    ) {}

    @Schema(description = "세 필드 모두 필수다. rating은 1~5, comment는 최대 500자다.")
    public record RedemptionFeedbackSave(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "5", example = "5") int rating,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"INTEREST\"]") List<String> reasons,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, nullable = true, example = "만족") String comment
    ) {}

    @Schema(description = "rating은 1~5, comment는 최대 500자다.")
    public record PlaceFeedbackSave(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "5", example = "5") int rating,
        @Schema(maxLength = 500, nullable = true, example = "다시 가고 싶어요") String comment
    ) {}

    public record PassLookupCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String merchantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 32, example = "이용권 코드") String code
    ) {}

    public record RedemptionCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 32, example = "조회 응답의 토큰") String confirmationToken,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String issuedBenefitId
    ) {}

    @Schema(description = "최대 500자.")
    public record PassCancel(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, example = "시연 취소") String reason
    ) {}

    public record ProductCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64, example = "P_SAMPLE") String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "시연 상품") String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 1000, example = "설명") String description
    ) {}

    public record ProductUpdate(
        @Schema(maxLength = 100, example = "수정한 이름") String name,
        @Schema(maxLength = 1000) String description,
        Boolean active
    ) {}

    @Schema(description = "placeId는 승인된 시연 장소여야 하고 locationDescription에는 `가상`이 포함되어야 한다.")
    public record MerchantCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64, example = "M_SAMPLE") String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String placeId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "시연 가맹점") String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, example = "가상 위치") String locationDescription
    ) {}

    public record MerchantUpdate(
        @Schema(pattern = "^[1-9][0-9]{0,18}$") String placeId,
        @Schema(maxLength = 100, example = "수정한 이름") String name,
        @Schema(maxLength = 500) String locationDescription,
        Boolean active
    ) {}

    @Schema(description = "FREE_ONCE는 basePriceWon·discountWon이 null, payableWon이 0이다. DISCOUNT는 payableWon이 basePriceWon - discountWon이어야 한다.")
    public record BenefitCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64, example = "B_SAMPLE") String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String productId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String merchantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "무료 이용") String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 1000, example = "설명") String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"FREE_ONCE", "DISCOUNT"}, example = "FREE_ONCE") String benefitType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Integer basePriceWon,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true) Integer discountWon,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "0") int payableWon,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, example = "예약 불필요") String reservationNote
    ) {}

    @Schema(description = "가격 규칙은 BenefitCreate와 같다.")
    public record BenefitUpdate(
        @Schema(maxLength = 100, example = "수정한 이름") String name,
        @Schema(maxLength = 1000) String description,
        @Schema(allowableValues = {"FREE_ONCE", "DISCOUNT"}) String benefitType,
        @Schema(nullable = true) Integer basePriceWon,
        @Schema(nullable = true) Integer discountWon,
        Integer payableWon,
        @Schema(maxLength = 500) String reservationNote,
        Boolean active
    ) {}

    @Schema(description = "DEMO는 sourceUrl·checkedOn이 null이어야 한다. REAL은 승인 전에 둘 다 필요하다.")
    public record Annotation(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"REAL", "DEMO"}, example = "DEMO") String materialKind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri", maxLength = 2048, nullable = true) String sourceUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "date", nullable = true) String checkedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 1000, example = "시연 근거") String evidenceNote
    ) {}

    public record SourceInput(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "uri", maxLength = 2048) String sourceUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "date") String checkedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 1000) String evidenceNote
    ) {}

    public record PlaceCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64, example = "PLACE_SAMPLE") String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "시연 장소") String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String regionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 2000, example = "설명") String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 500, example = "가상 위치") String locationDescription,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Annotation annotation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<SourceInput> sources
    ) {}

    @Schema(description = "active 외 필드를 바꾸면 검토 상태가 DRAFT로 돌아간다. materialKind는 바꿀 수 없다.")
    public record PlaceUpdate(
        @Schema(maxLength = 100, example = "수정한 이름") String name,
        @Schema(pattern = "^[1-9][0-9]{0,18}$") String regionId,
        @Schema(maxLength = 2000) String description,
        @Schema(maxLength = 500) String locationDescription,
        Annotation annotation,
        List<SourceInput> sources,
        Boolean active
    ) {}

    public record ConceptCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 64, example = "SAMPLE") String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100, example = "시연 분류") String name
    ) {}

    public record ConceptUpdate(
        @Schema(maxLength = 100, example = "수정한 이름") String name,
        Boolean active
    ) {}

    public record ReviewDecision(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"APPROVED", "REJECTED"}, example = "APPROVED") String status
    ) {}

    public record RelationCreate(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"has-theme", "suitable-for", "sub-theme-of"}, example = "has-theme") String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String fromId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, pattern = "^[1-9][0-9]{0,18}$", example = "1") String toId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Annotation annotation
    ) {}

    public record RelationUpdate(Annotation annotation, Boolean active) {}
}
