package kr.ac.siheung.tourpass.controller;
import kr.ac.siheung.tourpass.service.Input;
import kr.ac.siheung.tourpass.service.Problem;
import kr.ac.siheung.tourpass.service.AdminService;
import kr.ac.siheung.tourpass.service.CatalogService;
import kr.ac.siheung.tourpass.service.EventCatalog;
import kr.ac.siheung.tourpass.service.GoodsService;
import kr.ac.siheung.tourpass.service.OntologyService;
import kr.ac.siheung.tourpass.service.PlaceImages;
import kr.ac.siheung.tourpass.service.FeedbackService;
import kr.ac.siheung.tourpass.service.PlaceFeedbackService;
import kr.ac.siheung.tourpass.service.AuthService;
import kr.ac.siheung.tourpass.service.KakaoLoginService;
import kr.ac.siheung.tourpass.service.JourneyPhotoService;
import kr.ac.siheung.tourpass.service.JourneyService;
import kr.ac.siheung.tourpass.service.PassService;
import kr.ac.siheung.tourpass.service.RedemptionService;
import kr.ac.siheung.tourpass.service.RecommendationService;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.sql.Connection;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import kr.ac.siheung.tourpass.config.Database;
import kr.ac.siheung.tourpass.filter.SecurityFilter;
import static kr.ac.siheung.tourpass.service.Problem.require;

/** Server-rendered forms share the API's services and transaction boundary. */
public final class WebHandler {
    private static final DateTimeFormatter KST=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss '한국 시간'").withZone(ZoneId.of("Asia/Seoul"));
    private static final Map<String,String> FIELD_LABELS=Map.ofEntries(
        Map.entry("code","고유 코드"),
        Map.entry("name","이름"),
        Map.entry("description","소개·내용"),
        Map.entry("locationDescription","위치 설명"),
        Map.entry("reservationNote","예약 조건"),
        Map.entry("benefitType","혜택 유형"),
        Map.entry("basePriceWon","기준 금액 · 무료 혜택이면 비움"),
        Map.entry("discountWon","할인 금액 · 무료 혜택이면 비움"),
        Map.entry("payableWon","본인 부담 금액"),
        Map.entry("placeId","연결 장소"),
        Map.entry("regionId","지역"),
        Map.entry("productId","상품"),
        Map.entry("merchantId","가맹점")
    );
    public record Page(String view,Object data,String redirect) {}
    private static Page page(String view,Object data){return new Page(view,data,null);}
    private static Page redirect(String path){return new Page(null,null,path);}
    private static void seeOther(HttpServletResponse out,String location){out.setStatus(303);out.setHeader("Location",location);}
    @FunctionalInterface public interface Action { Page run(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception; }
    public void handle(HttpServletRequest r,HttpServletResponse out,Action action) throws IOException,ServletException {
        try{
            var s=r.getSession();
            synchronized(s){
                Page result=Database.transaction(r.getMethod().equals("POST"),c->{
                    var user=SecurityFilter.authorize(c,r);
                    require(Set.of("GET","POST").contains(r.getMethod()),405,"METHOD_NOT_ALLOWED");
                    return action.run(c,r,user);
                });
                // Session changes happen only after the database transaction commits.
                if(r.getServletPath().equals("/login")&&r.getMethod().equals("POST")){
                    var user=Input.object(result.data());startSession(r,user);
                    result=redirect(loginDestination(user));
                }else if(r.getServletPath().equals("/logout"))s.invalidate();
                else if(result.data() instanceof RedemptionService.Lookup lookup){s.setAttribute("confirmation",lookup.confirmation());result=page("confirm",lookup.response());}
                else if(r.getServletPath().equals("/merchant/redeem/confirm"))s.setAttribute("confirmation",((RedemptionService.Confirmation)s.getAttribute("confirmation")).consume());
                if("photo".equals(result.view())){out.setContentType("image/jpeg");out.getOutputStream().write((byte[])result.data());return;}
                if("json".equals(result.view())){ApiHandler.json(out,result.data());return;}
                if(result.redirect()!=null){seeOther(out,r.getContextPath()+result.redirect());return;}
                r.setAttribute("view",result.view());r.setAttribute("data",display(result.data()));r.setAttribute("csrf",s.getAttribute("csrf"));
                out.setContentType("text/html;charset=UTF-8");r.getRequestDispatcher("/WEB-INF/views/page.jsp").forward(r,out);
            }
        }catch(Problem e){error(r,out,e);}catch(Exception e){r.getServletContext().log("Request failed: "+r.getServletPath(),e);error(r,out,new Problem(500,"INTERNAL_ERROR"));}
    }
    public void missing(HttpServletRequest r,HttpServletResponse out) throws IOException,ServletException {
        try{Database.transaction(c->SecurityFilter.authorize(c,r));error(r,out,new Problem(404,"NOT_FOUND"));}
        catch(Problem e){error(r,out,e);}
    }
    private static final KakaoLoginService kakao=new KakaoLoginService();
    public void kakaoLogin(HttpServletRequest r,HttpServletResponse out) throws IOException,ServletException {
        try{
            var session=r.getSession();
            synchronized(session){
                if(r.getServletPath().equals("/login/kakao")){
                    method(r,"POST");
                    var user=Database.transaction(c->SecurityFilter.authorize(c,r));
                    if(user!=null){seeOther(out,r.getContextPath()+loginDestination(user));return;}
                    var attempt=KakaoLoginService.Attempt.create();
                    String url=kakao.authorizationUrl(attempt.state());session.setAttribute("kakaoAttempt",attempt);
                    seeOther(out,url);return;
                }
                method(r,"GET");
                var attempt=(KakaoLoginService.Attempt)session.getAttribute("kakaoAttempt");
                session.removeAttribute("kakaoAttempt");
                require(attempt!=null,401,"KAKAO_STATE_INVALID");attempt.validate(param(r,"state"));
                require(param(r,"error")==null,401,"KAKAO_CANCELLED");
                long kakaoId=kakao.identify(param(r,"code"),attempt.state());
                var user=Database.transaction(true,c->{
                    var current=SecurityFilter.authorize(c,r);
                    require(current==null,409,"KAKAO_FAILED");
                    return new AuthService().kakaoLogin(c,kakaoId);
                });
                startSession(r,user);
                seeOther(out,r.getContextPath()+loginDestination(user));
            }
        }catch(Problem e){error(r,out,e);}
        catch(Exception e){error(r,out,new Problem(502,"KAKAO_FAILED"));}
    }
    public static void error(HttpServletRequest r,HttpServletResponse out,Problem e) throws IOException,ServletException {
        if(e.code.equals("AUTH_REQUIRED")){seeOther(out,r.getContextPath()+"/login");return;}
        r.setAttribute("kakaoEnabled",kakao.enabled());
        String path=r.getServletPath();
        String recovery=path.startsWith("/admin")?"/admin":path.startsWith("/merchant/")?"/merchant/redeem":path.startsWith("/journeys")?"/journeys":path.startsWith("/passes")?"/passes":path.startsWith("/feedback")?"/feedback/history":"/explore";
        if(e.code.equals("FORBIDDEN"))recovery="/explore";
        r.setAttribute("recoveryHref",recovery);
        r.setAttribute("recoveryLabel",switch(recovery){case "/admin"->"관리 화면으로 돌아가기";case "/merchant/redeem"->"이용권 코드 다시 조회";case "/journeys"->"내 여행 목록 확인";case "/passes"->"내 투어패스 확인";case "/feedback/history"->"사용 이력 확인";default->"여행 카드 둘러보기";});
        r.setAttribute("view",e.code.startsWith("KAKAO_") ? "login" : r.getServletPath().equals("/login") && Set.of("INVALID_CREDENTIALS","INVALID_INPUT","CSRF_INVALID").contains(e.code)?"login":"error");r.setAttribute("message",message(e.code));r.setAttribute("errorCode",e.code);r.setAttribute("csrf",r.getSession().getAttribute("csrf"));out.setStatus(e.status);out.setContentType("text/html;charset=UTF-8");r.getRequestDispatcher("/WEB-INF/views/page.jsp").forward(r,out);
    }
    public static String message(String code){return switch(code){
        case "KAKAO_UNAVAILABLE"->"카카오 로그인 설정을 준비 중입니다. 아이디와 비밀번호로 로그인해 주세요.";
        case "KAKAO_CANCELLED"->"카카오 로그인을 취소했습니다. 다시 시도할 수 있습니다.";
        case "KAKAO_STATE_INVALID"->"카카오 로그인 요청이 만료되었거나 유효하지 않습니다. 다시 시작해 주세요.";
        case "KAKAO_FAILED"->"카카오 로그인에 실패했습니다. 잠시 후 다시 시도해 주세요.";
        case "INVALID_PHOTO"->"JPEG·PNG 사진을 선택해 주세요. 8MB 이하, 1,600만 화소까지 저장할 수 있습니다.";
        case "INVALID_INPUT","INVALID_CONCEPT"->"입력값을 확인해 주세요.";
        case "INVALID_CREDENTIALS"->"아이디와 비밀번호를 확인해 주세요.";
        case "FORBIDDEN"->"이 작업을 수행할 권한이 없습니다.";
        case "CSRF_INVALID"->"폼이 만료되었습니다. 화면을 다시 열고 제출해 주세요.";
        case "NOT_FOUND","PASS_CODE_NOT_FOUND"->"조회할 수 있는 자료가 없습니다.";
        case "ACTIVE_PASS_EXISTS"->"이미 사용 예정이거나 사용 중인 투어패스가 있습니다. 내 투어패스를 확인해 주세요.";
        case "BENEFIT_ALREADY_USED"->"이미 사용한 혜택입니다.";
        case "PASS_EXPIRED"->"만료된 패스입니다.";case "EXPIRED"->"만료";
        case "PASS_USED"->"혜택을 사용한 투어패스는 환불할 수 없습니다.";
        case "PASS_TRIP_COMPLETED"->"사용 완료한 여행의 투어패스는 환불할 수 없습니다.";
        case "PASS_CANCELLED"->"취소된 패스입니다.";case "CANCELLED"->"취소됨";
        case "PASS_NOT_STARTED"->"사용 기간이 시작되지 않았습니다.";
        case "NOT_STARTED"->"사용 예정";
        case "MERCHANT_INACTIVE"->"비활성 가맹점입니다.";
        case "BENEFIT_INACTIVE"->"비활성 혜택입니다.";
        case "PRODUCT_INACTIVE","NO_ISSUABLE_BENEFITS"->"현재 발급할 수 없는 상품입니다.";
        case "CONFIRMATION_USED"->"이미 처리한 확인 요청입니다. 이력을 확인해 주세요.";
        case "CONFIRMATION_EXPIRED","CONFIRMATION_INVALID"->"확인이 만료되었습니다. 코드를 다시 조회해 주세요.";
        case "THEME_CYCLE"->"테마 관계에 순환이 생겨 저장할 수 없습니다.";
        case "DUPLICATE_RELATION","DUPLICATE_RESOURCE","DUPLICATE_FEEDBACK"->"이미 등록된 자료입니다.";
        case "REVIEW_REQUIRED"->"근거와 연결 자료의 승인을 확인해 주세요.";
        case "JOURNEY_NOT_COMPLETED"->"사용 완료한 여행에서만 포토카드를 확인할 수 있습니다.";
        case "JOURNEY_LOCKED"->"제작 중인 패스만 구성을 바꾸거나 삭제할 수 있고, 투어패스를 구매한 여행은 제작 중으로 되돌리거나 삭제할 수 없습니다.";
        case "PRODUCT_JOURNEY_UNAVAILABLE"->"이 상품의 혜택 장소 자료가 준비되지 않았습니다. 다른 상품이나 직접 카드 고르기로 시작해 주세요.";
        case "JOURNEY_COMPLETED"->"사용 완료한 여행은 이름과 날짜를 바꿀 수 없습니다.";
        case "JOURNEY_EMPTY"->"제작 확정 전에 카드를 한 장 이상 담아 주세요.";
        case "INVALID_JOURNEY_TRANSITION"->"제작 중 → 제작 확정 → 사용 완료 순서로 변경해 주세요. 사용 완료는 되돌릴 수 없습니다.";
        case "PLANNING"->"제작 중";case "CONFIRMED"->"제작 확정";case "ARCHIVED"->"사용 완료";
        case "AVAILABLE"->"사용 가능";case "ACTIVE"->"유효";case "SUCCESS"->"사용 성공";
        case "APPROVED"->"승인";case "DRAFT"->"검토 대기";case "REJECTED"->"반려";
        case "RETRY_LATER"->"잠시 후 다시 시도해 주세요.";
        default->"요청을 처리하지 못했습니다.";
    };}
    public static Object display(Object value){
        if(value instanceof Map<?,?> map){var copy=new LinkedHashMap<String,Object>();for(var e:map.entrySet()){
            String key=e.getKey().toString();Object v=e.getValue();copy.put(key,display(v));
            if(key.endsWith("At")&&v instanceof String text)try{copy.put(key+"Kst",KST.format(Instant.parse(text)));}catch(java.time.DateTimeException ignored){}
            if(Set.of("status","reason","reviewStatus","result").contains(key)&&v instanceof String text)copy.put(key+"Label",message(text));
        }
        if("CANCELLED".equals(map.get("status"))&&PassService.REFUND_REASON.equals(map.get("cancelReason")))copy.put("statusLabel","환불됨");
        return copy;}
        if(value instanceof List<?> list)return list.stream().map(WebHandler::display).toList();return value;
    }
    private static String param(HttpServletRequest r,String name){return Input.param(values(r,name));}
    private static List<String> values(HttpServletRequest r,String name){String[] values=r.getParameterValues(name);return values==null?null:Arrays.asList(values);}
    private static String id(HttpServletRequest r){return Input.id(param(r,"id"));}
    private static Map<String,List<String>> query(HttpServletRequest r){var q=new LinkedHashMap<String,List<String>>();r.getParameterMap().forEach((k,v)->{if(!v[0].isBlank())q.put(k,Arrays.asList(v));});return q;}
    private static Map<String,Object> form(HttpServletRequest r,String... fields){var b=new LinkedHashMap<String,Object>();for(String f:fields)b.put(f,param(r,f));return b;}
    private static void method(HttpServletRequest r,String expected){require(r.getMethod().equals(expected),405,"METHOD_NOT_ALLOWED");}
    private static String userId(Map<String,Object> user){return user==null?null:(String)user.get("id");}
    private static String role(Map<String,Object> user){return user==null?null:(String)user.get("role");}
    private final CatalogService catalog=new CatalogService();
    private final PassService passes=new PassService();
    private final JourneyService journeyService=new JourneyService();
    private final RedemptionService redemption=new RedemptionService();
    private final FeedbackService feedback=new FeedbackService();
    private final PlaceFeedbackService placeFeedback=new PlaceFeedbackService();
    private final OntologyService ontology=new OntologyService();
    private final AdminService admin=new AdminService();

    private static void startSession(HttpServletRequest request,Map<String,Object> user){
        request.changeSessionId();var session=request.getSession();
        session.setAttribute("userId",user.get("id"));session.setAttribute("csrf",AuthService.token());session.removeAttribute("confirmation");session.removeAttribute("kakaoAttempt");
    }

    private static String loginDestination(Map<String,Object> user){return "STAFF".equals(role(user))?"/merchant/redeem":"/";}

    public Page login(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        r.setAttribute("kakaoEnabled",kakao.enabled());
        boolean post=r.getMethod().equals("POST");
        if(!post && user!=null)return redirect(loginDestination(user));
        return post?page("login",new AuthService().login(c,form(r,"loginId","password"))):page("login",null);
    }
    public Page logout(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"POST");require(user!=null,401,"AUTH_REQUIRED");return redirect("/");
    }
    public Page home(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");
        if("ADMIN".equals(role(user)))return page("home",adminOverview(c));
        var available=catalog.cards(c);
        Collections.shuffle(available);
        var background=new ArrayList<Map<String,Object>>();
        for(String kind:List.of("place","event"))
            background.addAll(available.stream().filter(card->kind.equals(card.get("kind"))).limit(6).toList());
        Collections.shuffle(background);
        r.setAttribute("homeCards",display(background));
        if("VISITOR".equals(role(user))) {
            var journeys=journeyService.list(c,(String)user.get("id"),null);
            var drafts=journeys.stream().filter(j->"PLANNING".equals(j.get("status"))).toList();
            r.setAttribute("homeDraftCount",drafts.size());
            if(!drafts.isEmpty())r.setAttribute("homeLatestDraft",drafts.get(0));
            r.setAttribute("homePassCount",journeys.stream().filter(j->"CONFIRMED".equals(j.get("status"))).count());
        }
        return page(user==null?"landing":"home",null);
    }
    public Page profile(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");return page("profile",null);
    }
    public Page catalog(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        var q=query(r);
        method(r,"GET");
        var products=catalog.withBenefits(c,"products",null);
        var cards=catalog.cards(c);
        for(var product:products)productCover(product,cards);
        var directCover=new LinkedHashMap<String,Object>();directCover.put("code","direct");
        cardCover(directCover,cards);r.setAttribute("directCover",directCover);
        var merchants=catalog.withBenefits(c,"merchants",Input.param(q.get("regionId")));
        String tab=param(r,"tab");if("usage".equals(tab)||"notes".equals(tab))return redirect("/merchants");
        r.setAttribute("guideTab",tab==null?"products":Input.choice(tab,"products","facilities"));
        return page("catalog",Map.of("products",products,"merchants",merchants));
    }
    public Page product(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");
        var product=catalog.detail(c,"products",id(r));
        productCover(product,catalog.cards(c));
        return page("product",product);
    }
    public Page merchant(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");return page("merchant",catalog.detail(c,"merchants",id(r)));
    }
    public Page place(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        String role=role(user);
        method(r,"GET");journeyOptions(c,r,uid,role);var place=ontology.place(c,id(r));
        if("VISITOR".equals(role))r.setAttribute("placeFeedback",placeFeedback.current(c,uid,id(r)));
        return page("place",place);
    }
    public Page recommendations(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        String role=role(user);
        var q=query(r);
        method(r,"GET");
        var recommendations=new RecommendationService().recommend(c,uid,role,q);
        if("application/json".equals(r.getHeader("Accept")))return page("json",recommendations);
        journeyOptions(c,r,uid,role);r.setAttribute("options",ontology.options(c));r.setAttribute("selectedThemeIds",new HashSet<>(Objects.requireNonNullElse(values(r,"themeId"),List.of())));return page("recommendations",recommendations);
    }
    public Page journeys(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");String status=param(r,"status");if(status==null)status="PLANNING";
        if(status.equals("CONFIRMED"))return redirect("/passes");
        var journeys=journeyService.list(c,uid,status);journeyCovers(c,journeys);
        r.setAttribute("journeyStatus",status);r.setAttribute("journeyText",journeyText(status));return page("journeys",journeys);
    }
    public Page journeyBuilder(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");return builder(c,r,userId(user),r.getServletPath().equals("/journeys/edit")?id(r):null);
    }
    public Page journey(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");String journeyId=id(r);var journey=journeyService.detail(c,uid,journeyId);
        if(journey.get("status").equals("PLANNING"))return redirect("/journeys/edit?id="+journeyId);
        journeyCovers(c,List.of(journey));tourpassBenefits(c,r,journey);
        var benefitPass=(Map<?,?>)journey.get("benefitPass");
        // The code is presented from the trip in progress; a finished trip only names the pass it used.
        if(benefitPass!=null)r.setAttribute("passRefundable",Boolean.TRUE.equals(benefitPass.get("refundable")));
        if(benefitPass!=null&&usable(benefitPass)&&"CONFIRMED".equals(journey.get("status"))){
            r.setAttribute("benefitPassQr",GoodsService.qr((String)benefitPass.get("code")));
            if("ACTIVE".equals(benefitPass.get("status"))){long minutes=Math.max(0,Duration.between(Instant.now(),Instant.parse((String)benefitPass.get("expiresAt"))).toMinutes());
            r.setAttribute("benefitPassRemaining",minutes/60+"시간 "+minutes%60+"분");}
        }
        if("ARCHIVED".equals(journey.get("status")))r.setAttribute("tripStory",tripStory(journey));
        r.setAttribute("journeyStatus",journey.get("status"));return page("journey",journey);
    }
    /** A one-line account of a finished trip: when, where, how much was recorded and which pass benefits were used. */
    @SuppressWarnings("unchecked")
    private static Map<String,Object> tripStory(Map<String,Object> journey){
        var places=(List<Map<String,Object>>)journey.get("places");
        var regions=places.stream().map(p->(String)p.get("regionName")).filter(Objects::nonNull).distinct().toList();
        String when=journey.get("travelDate")==null?"":LocalDate.parse((String)journey.get("travelDate")).format(DateTimeFormatter.ofPattern("M월 d일"))+"에 ";
        String where=regions.isEmpty()?"":String.join("·",regions)+" 일대 ";
        for(var p:places)if(p.get("visitedOn")!=null)p.put("visitedLabel",LocalDate.parse((String)p.get("visitedOn")).format(DateTimeFormatter.ofPattern("M월 d일")));
        long visited=places.stream().filter(p->p.get("visitedOn")!=null).count(),photos=places.stream().filter(p->Boolean.TRUE.equals(p.get("hasPhoto"))).count();
        var pass=(Map<String,Object>)journey.get("benefitPass");
        long used=pass==null?0:((List<Map<String,Object>>)pass.get("benefits")).stream().filter(b->b.get("usedAt")!=null).count();
        var story=new LinkedHashMap<String,Object>();
        story.put("lead",when+where+places.size()+"곳을 돌아다녔어요.");
        story.put("stats","방문 기록 "+visited+"/"+places.size()+"곳 · 사진 "+photos+"장"+(pass==null?"":" · 투어패스 혜택 "+used+"곳 사용"));
        String travel=(String)journey.get("travelDate"),today=LocalDate.now(KST_ZONE).toString();
        story.put("today",today);
        story.put("defaultVisit",travel==null||travel.compareTo(today)>0?today:travel);
        return story;
    }
    private static final ZoneId KST_ZONE=ZoneId.of("Asia/Seoul");
    /** Benefits per trip card: the linked pass's issued benefits, otherwise what each card offers and the best-fitting product. */
    @SuppressWarnings("unchecked")
    private void tourpassBenefits(Connection c,HttpServletRequest r,Map<String,Object> journey) throws java.sql.SQLException {
        var places=(List<Map<String,Object>>)journey.get("places");
        var pass=(Map<String,Object>)journey.get("benefitPass");
        var byCard=pass==null?catalog.benefitsByCard(c):CatalogService.groupBenefits((List<Map<String,Object>>)pass.get("benefits"));
        for(var place:places){var list=byCard.get(place.get("cardKey"));if(list!=null)place.put("tourpassBenefits",list);}
        if(pass==null&&!"ARCHIVED".equals(journey.get("status"))){
            var product=catalog.productFor(c,places.stream().map(p->(String)p.get("cardKey")).toList());
            if(product!=null)r.setAttribute("recommendedProduct",display(product));
        }
    }
    public Page saveDraft(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String path=r.getServletPath();
        String uid=userId(user);
        method(r,"POST");String intent=param(r,"intent");if(intent==null)intent="draft";
        Input.choice(intent,"draft","confirm","purchase");String journeyId=path.endsWith("update")?id(r):null;
        var cards=values(r,"cardKey");
        var journey=journeyService.saveDraft(c,uid,journeyId,form(r,"name","travelDate"),
            cards!=null?cards:values(r,"placeId"),!intent.equals("draft"));
        if(journey.get("status").equals("PLANNING"))return redirect("/journeys/edit?id="+journey.get("id"));
        if(intent.equals("purchase")){
            var product=catalog.productFor(c,((List<?>)journey.get("places")).stream().map(p->(String)Input.object(p).get("cardKey")).toList());
            if(product!=null)return redirect("/passes/checkout?productId="+product.get("id")+"&journeyId="+journey.get("id"));
        }
        return redirect("/journeys/detail?id="+journey.get("id"));
    }
    public Page deleteJourney(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");journeyService.delete(c,uid,id(r));return redirect("/journeys");
    }
    public Page saveJourney(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");var b=form(r,"name","travelDate","status","issuedPassId");b.keySet().removeIf(key->!r.getParameterMap().containsKey(key));if("".equals(b.get("issuedPassId")))b.put("issuedPassId",null);
        String journeyId=id(r);
        var journey=journeyService.save(c,uid,journeyId,b);String status=b.containsKey("status")?(String)journey.get("status"):null;
        // A finished trip opens on its records; other status changes return to that status's list.
        return redirect(status==null||status.equals("ARCHIVED")?"/journeys/detail?id="+journeyId:status.equals("CONFIRMED")?"/passes":"/journeys?status="+status);
    }
    public Page addPlace(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");String journeyId=id(r);journeyService.add(c,uid,journeyId,form(r,"placeId"));return redirect("/journeys/detail?id="+journeyId);
    }
    public Page journeyItem(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String path=r.getServletPath();
        String uid=userId(user);
        method(r,"POST");String action=path.endsWith("record")?"record":path.equals("/journeys/move")?"move":"delete";Map<String,Object> b;
        if(action.equals("record")){b=form(r,"visitedOn","note");String rating=param(r,"rating");b.put("rating",rating==null||rating.isBlank()?null:Input.parseInteger(rating));}
        else b=action.equals("move")?form(r,"direction"):Map.of();
        String journeyId=id(r);
        String itemId=Input.id(param(r,"itemId"));
        journeyService.item(c,uid,journeyId,itemId,action,b);return redirect("/journeys/detail?id="+journeyId+(action.equals("record")?"#record-"+itemId:""));
    }
    public Page passes(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        var q=query(r);
        method(r,"GET");var list=passes.list(c,uid,q);
        var activeJourneys=journeyService.list(c,uid,"CONFIRMED");journeyCovers(c,activeJourneys);
        r.setAttribute("activeJourneys",display(activeJourneys));
        r.setAttribute("benefitHistory",display(redemption.history(c,uid,false,null)));
        return page("passes",list);
    }
    public Page passDetail(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");var pass=passes.detail(c,uid,id(r),false);
        r.setAttribute("passRefundable",Boolean.TRUE.equals(pass.get("refundable")));
        if(usable(pass)){
            // Only a trip in progress presents the code; the pass page links there.
            var trip=journeyService.list(c,uid,"CONFIRMED").stream().filter(j->String.valueOf(pass.get("id")).equals(String.valueOf(j.get("issuedPassId")))).findFirst();
            if(trip.isPresent())r.setAttribute("passJourneyHref","/journeys/detail?id="+trip.get().get("id"));
        }
        return page("pass",pass);
    }
    public Page refundPass(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"POST");String passId=id(r);passes.refund(c,userId(user),passId);return redirect("/passes/detail?id="+passId);
    }
    private static boolean usable(Map<?,?> pass){return "ACTIVE".equals(pass.get("status"))||"NOT_STARTED".equals(pass.get("status"));}
    public Page issuePass(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");String journey=param(r,"journeyId");if(journey!=null)journey=Input.id(journey);
        passes.issue(c,uid,Input.id(param(r,"productId")),journey);
        return redirect(journey==null?"/passes":"/journeys/detail?id="+journey);
    }
    public Page checkout(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");String uid=userId(user);var product=catalog.detail(c,"products",Input.id(param(r,"productId")));
        require(CatalogService.onSale(product),409,"PRODUCT_INACTIVE");
        String journeyId=param(r,"journeyId");Map<String,Object> journey=null;
        if(journeyId!=null){journey=journeyService.cards(c,uid,Input.id(journeyId));r.setAttribute("checkoutJourney",display(journey));}
        Instant now=Instant.now(),start=PassService.start(journey,now);
        r.setAttribute("checkoutStart",start.equals(now)?"결제 즉시 시작 · 24시간":journey.get("travelDate")+" 하루(0시~24시)");
        r.setAttribute("checkoutConflict",passes.overlaps(c,uid,start,start.plus(Duration.ofHours(24))));
        return page("checkout",product);
    }
    public Page history(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");return page("history",redemption.history(c,uid,false,null));
    }
    public Page savePlaceFeedback(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"POST");String place=id(r);
        boolean delete=r.getServletPath().endsWith("delete");
        if(delete)placeFeedback.delete(c,userId(user),place);
        else {var body=form(r,"comment");body.put("rating",Input.parseInteger(param(r,"rating")));placeFeedback.save(c,userId(user),place,body);}
        return redirect("/cards/detail?key=place:"+place+"&feedback="+(delete?"deleted":"saved")+"#place-feedback");
    }
    public Page placeFeedbackStatistics(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");return page("place-feedback-statistics",placeFeedback.statistics(c));
    }
    public Page editFeedback(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");String rid=id(r);var history=redemption.detail(c,uid,rid,false);
        var existing=Boolean.TRUE.equals(history.get("hasFeedback"))?feedback.get(c,uid,rid):Map.of();
        r.setAttribute("feedbackReasons",FeedbackService.REASONS);
        return page("feedback",Map.of("redemption",history,"feedback",existing));
    }
    public Page saveFeedback(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String path=r.getServletPath();
        String uid=userId(user);
        method(r,"POST");String rid=id(r);if(path.endsWith("delete"))feedback.delete(c,uid,rid);else{
            var b=form(r,"comment");b.put("rating",Input.parseInteger(param(r,"rating")));b.put("reasons",Objects.requireNonNullElse(values(r,"reasons"),List.of()));feedback.save(c,uid,rid,b,path.endsWith("create"));
        }return redirect("/feedback/history");
    }
    public Page redeem(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");return page("redeem",redemption.assignments(c,uid));
    }
    public Page lookup(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");return page("confirm",redemption.lookup(c,uid,form(r,"merchantId","code")));
    }
    public Page confirm(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");redemption.confirm(c,uid,(RedemptionService.Confirmation)r.getSession().getAttribute("confirmation"),form(r,"confirmationToken","issuedBenefitId"));return redirect("/merchant/history");
    }
    public Page merchantHistory(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"GET");var assignments=redemption.assignments(c,uid);r.setAttribute("assignments",assignments);String merchant=param(r,"merchantId");if(merchant==null&&!assignments.isEmpty())merchant=(String)assignments.get(0).get("merchantId");return page("history",merchant==null?List.of():redemption.history(c,uid,true,merchant));
    }
    public Page admin(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");r.setAttribute("adminCards",display(catalog.cards(c)));return page("admin",adminOverview(c));
    }
    private Map<String,Object> adminOverview(Connection c) throws Exception {
        var places=admin.list(c,"places",Map.of());
        var events=EventCatalog.list(null);
        return Map.of("places",places.size(),"pending",places.stream().filter(p->"DRAFT".equals(p.get("reviewStatus"))&&Boolean.TRUE.equals(p.get("active"))).count(),
            "events",events.current().size()+events.past().size(),"dining",catalog.diningCards(c).size());
    }
    public Page journeyPhotocards(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");
        var journey=journeyService.photocards(c,(String)user.get("id"),id(r));
        var photoCards=new ArrayList<Map<String,Object>>();
        for(var item:(List<Map<String,Object>>)journey.get("places")){
            if(!Boolean.TRUE.equals(item.get("hasPhoto")))continue;
            var card=new LinkedHashMap<String,Object>();card.put("name",item.get("placeName"));card.put("kindLabel","여행 기록");
            card.put("visitedOn",item.get("visitedOn"));card.put("credit","직접 촬영한 사진");
            card.put("image",Map.of("path","/journeys/photo?id="+journey.get("id")+"&itemId="+item.get("id"),"alt",item.get("placeName")));
            photoCards.add(card);
        }
        r.setAttribute("photoCards",photoCards);
        r.setAttribute("journeyStatus","ARCHIVED");
        return page("journey-photocards",journey);
    }
    public Page journeyPhoto(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        var photos=new JourneyPhotoService();String journey=id(r),item=Input.id(param(r,"itemId")),uid=userId(user);
        if(r.getMethod().equals("GET"))return page("photo",photos.image(c,uid,journey,item));
        if("delete".equals(param(r,"intent")))photos.delete(c,uid,journey,item);
        else {
            var photo=r.getPart("photo");require(photo!=null&&photo.getSize()>0&&photo.getSize()<=JourneyPhotoService.MAX_BYTES,400,"INVALID_PHOTO");
            try(var input=photo.getInputStream()){photos.save(c,uid,journey,item,input.readNBytes(JourneyPhotoService.MAX_BYTES+1));}
        }
        return redirect("/journeys/detail?id="+journey+"#record-"+item);
    }
    private static final List<Map<String,String>> OIDO_STOPS = List.of(
        Map.of("id", "mudflat", "name", "황새바위길 입구", "stamp", "관찰", "task", "제방에서 갯벌 관찰하기"),
        Map.of("id", "tree", "name", "생명의나무 전망대", "stamp", "갯벌", "task", "밀물과 썰물 비교하기"),
        Map.of("id", "lighthouse", "name", "빨강등대", "stamp", "등대", "task", "등대의 랜턴 찾기")
    );
    public Page oido(Connection c, HttpServletRequest r, Map<String,Object> user) {
        method(r, "GET");
        String selected = param(r, "mission");
        r.setAttribute("oidoStops", OIDO_STOPS);

        if (r.getServletPath().endsWith("/signs")) {
            String signsUrl = r.getRequestURL().toString();
            String courseUrl = GoodsService.baseUrl(signsUrl.substring(0, signsUrl.lastIndexOf('/')));
            var signs = OIDO_STOPS.stream().map(stop -> {
                String url = courseUrl + "?mission=" + stop.get("id");
                return Map.of("stop", stop, "url", url, "qr", GoodsService.qr(url));
            }).toList();
            return page("oido-signs", signs);
        }
        if (selected != null) {
            var stop = OIDO_STOPS.stream().filter(candidate -> candidate.get("id").equals(selected)).findFirst()
                .orElseThrow(() -> new Problem(404, "NOT_FOUND"));
            int index = OIDO_STOPS.indexOf(stop);
            r.setAttribute("oidoStep", index + 1);
            if (index + 1 < OIDO_STOPS.size()) r.setAttribute("oidoNext", OIDO_STOPS.get(index + 1));
            return page("oido", stop);
        }
        return page("oido", null);
    }
    public Page goods(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String key=param(r,"key");
        if(key==null)return redirect("/admin");
        var card=GoodsService.find(catalog.cards(c),key);
        r.setAttribute("selectedCard",display(card));
        if(r.getMethod().equals("POST")){
            var preview=GoodsService.preview(card,param(r,"baseUrl"),param(r,"caption"),param(r,"copies"));
            r.setAttribute("preview",display(preview));
            r.setAttribute("goodsBase",preview.get("baseUrl"));
        }
        return page("goods",null);
    }
    public Page publicCard(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");var card=GoodsService.find(catalog.cards(c),param(r,"key"));
        if("place".equals(card.get("kind"))&&"VISITOR".equals(role(user)))r.setAttribute("placeFeedback",placeFeedback.current(c,userId(user),(String)card.get("id")));
        return page("public-card",card);
    }
    public Page adminPasses(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        var q=query(r);
        method(r,"GET");return page("passes",passes.list(c,null,q));
    }
    public Page adminPass(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        method(r,"GET");return page("pass",passes.detail(c,null,id(r),true));
    }
    public Page cancelPass(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String uid=userId(user);
        method(r,"POST");String passId=id(r);passes.cancel(c,uid,passId,form(r,"reason"));return redirect("/admin/passes/detail?id="+passId);
    }
    public Page editor(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String path=r.getServletPath();
        String uid=userId(user);
        boolean post=r.getMethod().equals("POST");
        var q=query(r);
        String collection=param(r,"collection");boolean semantic=path.startsWith("/admin/ontology");
        require((semantic?Set.of("places","regions","themes","companion-types"):Set.of("products","merchants","benefits")).contains(collection==null?"":collection),404,"NOT_FOUND");
        String raw=param(r,"id"),item=raw==null||raw.isBlank()?null:Input.id(raw);r.setAttribute("collection",collection);r.setAttribute("semantic",semantic);
        r.setAttribute("collectionLabel",switch(collection){case "products"->"상품";case "merchants"->"가맹점";case "benefits"->"혜택";case "places"->"관광지·검토";case "regions"->"지역";case "themes"->"테마";default->"동반 유형";});
        if(post){require(!path.equals("/admin/catalog")&&!path.equals("/admin/ontology"),405,"METHOD_NOT_ALLOWED");Map<String,Object> result;
            if(path.endsWith("review")){require(collection.equals("places")&&item!=null,400,"INVALID_INPUT");result=ontology.reviewPlace(c,uid,item,form(r,"status"));}
            else if(path.endsWith("deactivate")){require(item!=null,400,"INVALID_INPUT");result=admin.save(c,collection,item,Map.of("active",false));}
            else result=admin.save(c,collection,item,adminBody(r,collection,item==null));
            return redirect((semantic?"/admin/ontology":"/admin/catalog")+"?collection="+collection+"&id="+result.get("id")+"&saved=1");
        }
        require(path.equals("/admin/catalog")||path.equals("/admin/ontology"),405,"METHOD_NOT_ALLOWED");
        var current=item==null?Map.<String,Object>of():admin.get(c,collection,item);r.setAttribute("current",display(current));var editorFields=fields(collection,item==null);r.setAttribute("fields",editorFields);r.setAttribute("fieldLabels",FIELD_LABELS);var options=new LinkedHashMap<String,Object>();
        for(String field:editorFields){
            String target=switch(field){case "placeId"->"places";case "regionId"->"regions";case "productId"->"products";case "merchantId"->"merchants";default->null;};
            if(target!=null)options.put(field,admin.list(c,target,Map.of()));
        }
        r.setAttribute("options",options);
        var records=admin.list(c,collection,q);
        if(collection.equals("places"))records.forEach(PlaceImages::attach);
        if(!semantic){
            if(!collection.equals("benefits")){
                var linked=new HashMap<Object,List<Map<String,Object>>>();
                for(var benefit:admin.list(c,"benefits",Map.of()))
                    linked.computeIfAbsent(benefit.get(collection.equals("products")?"productId":"merchantId"),key->new ArrayList<>()).add(benefit);
                r.setAttribute("catalogBenefits",display(linked));
            }
            var merchants=new LinkedHashMap<Object,Object>();
            for(var merchant:admin.list(c,"merchants",Map.of()))merchants.put(merchant.get("id"),merchant.get("name"));
            r.setAttribute("merchantNames",merchants);
        }
        return page("editor",records);
    }
    public Page relations(Connection c,HttpServletRequest r,Map<String,Object> user) throws Exception {
        String path=r.getServletPath();
        String uid=userId(user);
        boolean post=r.getMethod().equals("POST");
        String type=param(r,"type");if(type==null)type="has-theme";var fields=OntologyService.relationFields(type);String from=param(r,"fromId"),to=param(r,"toId");
        r.setAttribute("relationType",type);
        if(post){from=Input.id(from);to=Input.id(to);
            if(path.endsWith("review"))ontology.reviewRelation(c,uid,type,from,to,form(r,"status"));
            else {require(path.endsWith("save")||path.endsWith("deactivate"),405,"METHOD_NOT_ALLOWED");boolean create="create".equals(param(r,"operation"));ontology.relationSave(c,type,from,to,path.endsWith("deactivate")?Map.of("active",false):Map.of("annotation",annotation(r)),create);}
            return redirect("/admin/relations?type="+type+"&fromId="+from+"&toId="+to);
        }
        require(path.equals("/admin/relations"),405,"METHOD_NOT_ALLOWED");
        String fromCollection=type.equals("sub-theme-of")?"themes":"places",toCollection=type.equals("suitable-for")?"companion-types":"themes";
        var options=new LinkedHashMap<String,List<Map<String,Object>>>();
        for(String collection:new LinkedHashSet<>(List.of(fromCollection,toCollection)))options.put(collection,admin.list(c,collection,Map.of()));
        r.setAttribute("options",options);r.setAttribute("current",from==null&&to==null?Map.of():display(ontology.relationGet(c,type,Input.id(from),Input.id(to))));
        r.setAttribute("fromKey",fields.get("fromKey"));r.setAttribute("toKey",fields.get("toKey"));
        var names=new HashMap<String,Map<Object,Object>>();
        for(var entry:options.entrySet()){
            var labels=new HashMap<Object,Object>();
            for(var item:entry.getValue())labels.put(item.get("id"),item.get("name"));
            names.put(entry.getKey(),labels);
        }
        var relations=ontology.relations(c,type);
        for(var item:relations){item.put("fromName",names.get(fromCollection).get(item.get(fields.get("fromKey"))));item.put("toName",names.get(toCollection).get(item.get(fields.get("toKey"))));}
        return page("relations",relations);
    }
    /** Products with the card keys their benefits cover, for the review step's recommendation. */
    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> passOffers(Connection c) throws java.sql.SQLException {
        var offers=new ArrayList<Map<String,Object>>();
        for(var product:catalog.withBenefits(c,"products",null)){
            var keys=((List<Map<String,Object>>)product.get("benefits")).stream().map(CatalogService::cardKey).distinct().toList();
            if(!keys.isEmpty()&&CatalogService.onSale(product))offers.add(Map.of("id",product.get("id"),"name",product.get("name"),"priceWon",product.get("priceWon"),"cards",String.join(" ",keys)));
        }
        return offers;
    }
    private Page builder(Connection c,HttpServletRequest r,String uid,String id) throws Exception {
        var cards=catalog.cards(c);
        r.setAttribute("passOffers",passOffers(c));
        var selectedOrder=new ArrayList<String>();
        var byKey=new LinkedHashMap<String,Map<String,Object>>();
        for(var card:cards)byKey.put((String)card.get("key"),card);
        if(id!=null){
            var draft=journeyService.cards(c,uid,id);require(draft.get("status").equals("PLANNING"),409,"JOURNEY_LOCKED");r.setAttribute("draft",display(draft));
            for(var saved:(List<?>)draft.get("places")){
                var item=Input.object(saved);String key=(String)item.get("cardKey");selectedOrder.add(key);
                String kind=(String)item.get("cardKind"),source=JourneyService.CardKey.parse(key).source();
                boolean savedOnly=!byKey.containsKey(key);
                var card=byKey.computeIfAbsent(key,k->new LinkedHashMap<>());
                if(savedOnly){
                    card.put(Set.of("EVENT","DINING").contains(kind)?"code":"id",source);card.put("savedOnly",true);
                    if(!kind.equals("PLACE")){
                        card.put("benefits",List.of());card.put("sources",List.of());
                        card.put("description","현재 공개되지 않은 카드입니다. 담을 당시 정보를 표시합니다.");
                    }
                }
                card.put("key",key);card.put("kind",kind.toLowerCase(Locale.ROOT));
                card.put("selected",true);card.put("name",item.get("placeName"));card.put("regionName",item.get("regionName"));
                card.put("locationDescription",item.get("locationDescription"));card.put("materialKind",item.get("materialKind"));
            }
        }
        String productId=param(r,"productId");
        if(id==null&&productId!=null){
            var product=catalog.detail(c,"products",Input.id(productId));
            var keys=CatalogService.journeyCardKeys(product,cards);
            require(!keys.isEmpty(),409,"PRODUCT_JOURNEY_UNAVAILABLE");
            r.setAttribute("builderName",product.get("name"));r.setAttribute("builderProduct",product.get("name"));
            for(String key:keys){byKey.get(key).put("selected",true);selectedOrder.add(key);}
        }
        var order=new LinkedHashSet<String>();selectedOrder.stream().filter(key->key.startsWith("place:")).forEach(order::add);order.addAll(byKey.keySet());
        r.setAttribute("journeyStatus","PLANNING");r.setAttribute("options",ontology.options(c));
        r.setAttribute("selectedCardOrder",String.join(",",selectedOrder));
        return page("journey-builder",order.stream().map(byKey::get).sorted(Comparator.comparingInt(card->switch((String)card.get("kind")){
            case "place"->0;case "merchant","dining"->3;default->"일정 종료".equals(card.get("scheduleLabel"))?2:1;
        })).toList());
    }
    private static Map<String,String> journeyText(String status){
        return switch(status){
            case "ARCHIVED"->Map.of("title","여행 기록","intro","사용을 마친 여행과 기록을 보관합니다.","section","여행 기록","empty","사용 완료한 패스가 없습니다","emptyHint","확정한 패스에서 사용 완료를 누르면 여기에 보관됩니다.");
            default->Map.of("title","여행 만들기","intro","카드를 탐색해 새 패스를 제작하거나 임시 저장한 패스를 이어 만드세요.","section","제작 중","empty","제작 중인 패스가 없습니다","emptyHint","여행 만들기에서 카드를 골라 임시 저장하거나 제작을 확정해 보세요.");
        };
    }
    private static void productCover(Map<String,Object> product,List<Map<String,Object>> cards){
        var keys=CatalogService.journeyCardKeys(product,cards);
        product.put("journeyAvailable",!keys.isEmpty());
        var byKey=new HashMap<Object,Map<String,Object>>();cards.forEach(card->byKey.put(card.get("key"),card));
        cardCover(product,keys.stream().map(byKey::get).toList());
    }
    private static void cardCover(Map<String,Object> cover,List<Map<String,Object>> cards){
        for(var card:cards)if(card.get("image")!=null){
            cover.put("coverImage",card.get("image"));cover.put("coverKind",((String)card.get("kind")).toUpperCase(Locale.ROOT));return;
        }
    }
    private void journeyCovers(Connection c,List<Map<String,Object>> journeys) throws java.sql.SQLException {
        if(journeys.isEmpty())return;
        var byId=new HashMap<Object,Map<String,Object>>();journeys.forEach(journey->byId.put(journey.get("id"),journey));
        var cards=journeyService.coverCards(c,journeys.stream().map(journey->(String)journey.get("id")).toList());
        for(var card:cards){
            var journey=byId.get(card.get("journeyId"));
            if(journey.containsKey("coverImage"))continue;
            Map<String,Object> source=null;
            if("PLACE".equals(card.get("cardKind"))&&card.get("code")!=null)source=PlaceImages.attach(card);
            else if("EVENT".equals(card.get("cardKind")))source=EventCatalog.find(JourneyService.CardKey.parse(card.get("cardKey")).source());
            if(source!=null&&source.get("image")!=null){
                journey.put("coverImage",source.get("image"));journey.put("coverKind",card.get("cardKind"));
            }
        }
    }
    private void journeyOptions(Connection c,HttpServletRequest r,String uid,String role) throws java.sql.SQLException {
        if("VISITOR".equals(role))r.setAttribute("journeys",journeyService.list(c,uid,"PLANNING"));
    }
    private static Map<String,Object> annotation(HttpServletRequest r){return form(r,"materialKind","sourceUrl","checkedOn","evidenceNote");}
    // Structured place metadata has its own form controls.
    private static List<String> fields(String collection,boolean create){return AdminService.fields(collection,create).stream().filter(f->!Set.of("annotation","sources").contains(f)).toList();}
    private static Map<String,Object> adminBody(HttpServletRequest r,String collection,boolean create){
        var b=new LinkedHashMap<String,Object>();for(String f:fields(collection,create)){String v=param(r,f);b.put(f,f.endsWith("Won")?v==null||v.isBlank()?null:Input.parseInteger(v):v);}
        if(!create)b.put("active","true".equals(Input.choice(param(r,"active"),"true","false")));
        if(collection.equals("places")){
            b.put("annotation",annotation(r));var sources=new ArrayList<Map<String,Object>>();String[] urls=r.getParameterValues("extraSourceUrl"),dates=r.getParameterValues("extraCheckedOn"),notes=r.getParameterValues("extraEvidenceNote");
            if(urls!=null){require(dates!=null&&notes!=null&&urls.length==dates.length&&urls.length==notes.length,400,"INVALID_INPUT");for(int i=0;i<urls.length;i++)if(!urls[i].isBlank()||!dates[i].isBlank()||!notes[i].isBlank())sources.add(Map.of("sourceUrl",urls[i],"checkedOn",dates[i],"evidenceNote",notes[i]));}b.put("sources",sources);
        }return b;
    }
}
