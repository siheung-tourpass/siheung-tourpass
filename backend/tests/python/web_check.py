"""Exercise actual JSP forms on a fresh seeded test DB; stdlib only."""
import base64
import html
import json
from datetime import datetime
from zoneinfo import ZoneInfo
from html.parser import HTMLParser
import re
import sys
from http_support import opener, send
import urllib.parse
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else 'http://localhost:8080/siheung-tourpass'

class Forms(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.forms = []
        self.current = None
        self.template_depth = 0
        self.feed(text)
    def handle_starttag(self, tag, attrs):
        if tag == 'template': self.template_depth += 1
        if self.template_depth: return
        a = dict(attrs)
        if tag == 'form':
            self.current = {'action': a['action'], 'fields': {}}
            self.forms.append(self.current)
        if tag == 'input' and self.current and a.get('type') == 'hidden':
            self.current['fields'][a['name']] = a.get('value', '')
    def handle_endtag(self, tag):
        if tag == 'template': self.template_depth -= 1; return
        if self.template_depth: return
        if tag == 'form': self.current = None

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args): return None

class Client:
    def __init__(self, login=None):
        self.login = login
        self.http = opener(NoRedirect())
        if login:
            self.get('/login')
            self.submit('/login', {'loginId':login, 'password':'DemoPass!2026'})
            assert self.location == ('/merchant/redeem' if login.startswith('staff') else '/')
            self.get(self.location)
    def api(self, path):
        headers = {}
        if self.login: headers['Authorization'] = 'Basic ' + base64.b64encode((self.login+':DemoPass!2026').encode()).decode()
        return self.http.open(urllib.request.Request(BASE+path, headers=headers))
    def request(self, path, body=None, expected=200):
        data = urllib.parse.urlencode(body, doseq=True).encode() if body is not None else None
        status, headers, raw = send(self.http, urllib.request.Request(BASE+path, data=data))
        self.text = raw.decode('utf-8')
        assert status == expected, (path, status, self.text[:300])
        self.location = headers.get('Location', '').removeprefix(urllib.parse.urlsplit(BASE).path)
        self.forms = Forms(self.text).forms
        if not path.startswith('/WEB-INF/'):
            assert headers.get('Cache-Control') == 'no-store'
        return self.text
    def get(self, path, expected=200): return self.request(path, expected=expected)
    def submit(self, suffix, values=None, expected=303):
        form = next(f for f in self.forms if f['action'].endswith(suffix))
        return self.request(suffix, form['fields'] | (values or {}), expected)

public, visitor, other, staff, admin = [Client(name) for name in (None,'visitor','visitor2','staff-a','admin')]
# OAuth entry requires form CSRF; unsolicited callbacks cannot create a session.
public.get('/login/kakao', 405)
public.request('/login/kakao', {}, 403)
public.get('/login')
token=next(f['fields']['csrf'] for f in public.forms if f['action'].endswith('/login'))
public.request('/login', {'csrf':[token,token]}, 403)
public.get('/login/kakao/callback?code=untrusted&state=untrusted', 401)
assert '카카오 로그인 요청이 만료' in public.text
public.get('/passes', 303); assert public.location == '/login'
# Tourism feedback forms use PRG, escape private opinions and expose aggregate statistics only.
assert '아직 피드백이 없습니다' in admin.get('/admin/place-feedback')
assert '/login' in public.get('/cards/detail?key=place:1')
text=visitor.get('/cards/detail?key=place:1')
visitor.submit('/feedback/places/save', {'rating':'5','comment':'<script>private_place_opinion</script>'})
assert visitor.location == '/cards/detail?key=place:1&feedback=saved#place-feedback'
assert '&lt;script&gt;private_place_opinion&lt;/script&gt;' in visitor.get('/places/detail?id=1')
assert 'private_place_opinion' not in other.get('/cards/detail?key=place:1')
assert 'private_place_opinion' not in admin.get('/admin/place-feedback')
assert '5.0 / 5점' in admin.text
visitor.get('/places/detail?id=1'); visitor.submit('/feedback/places/save', {'rating':'2'})
assert '2.0 / 5점' in admin.get('/admin/place-feedback')
visitor.get('/places/detail?id=1'); visitor.submit('/feedback/places/delete')
assert '아직 피드백이 없습니다' in admin.get('/admin/place-feedback')
visitor.get('/admin/place-feedback', 403)
staff.get('/admin/place-feedback', 403)
# Entry points and role redirects are HTTP/view contracts.
text=public.get('/')
assert '/login' in text and '/explore' in text
assert 'aria-label="주 메뉴"' not in text
assert 'aria-label="주 메뉴"' not in public.get('/login')
for client, destination in ((visitor, '/'), (admin, '/'), (staff, '/merchant/redeem')):
    client.get('/login', 303)
    assert client.location == destination
for client in (public, visitor, staff):
    text=client.get('/')
    assert 'class="home-background"' in text and 'class="home-card-track"' in text
    assert 'home-event-card' in text and '카드 이동 일시정지' in text
admin.get('/')
public.get('/missing',404)
public.request('/missing',{},403)
visitor.get('/missing',404)
visitor.request('/missing',{},403)
text = public.get('/explore')
assert all('data-card-kind="'+kind+'"' in text for kind in ('place', 'event', 'dining'))
assert 'id="save-journey"' not in text
assert 'id="builder-map"' in text and '/webjars/leaflet/1.9.4/dist/leaflet.js' in text and '/assets/js/builder-map.js' in text and 'id="deck-sheet-handle"' in text and '/assets/js/deck-sheet.js' in text
assert '4000원' in public.get('/products/detail?id=1')
public.get('/passes', 303); assert public.location == '/login'
visitor.get('/admin', 403)
public.get('/WEB-INF/views/page.jsp', 404)
public.get('/does-not-exist', 404)
public.request('/login', {'loginId':'visitor','password':'DemoPass!2026'}, 403)
assert '조건에 맞는 장소가 없습니다' in public.get('/recommendations?regionId=3')
text = public.get('/recommendations?themeId=2&companionId=1')
assert 'THEME_MARINE_EXPERIENCE' in text and '관광 추천' in text
text = public.get('/recommendations?regionId=1&themeId=1&themeId=2&companionId=1')
assert re.findall(r'name="themeId" value="([0-9]+)" checked', text) == ['1', '2']
assert all(re.search(r'<select name="' + field + r'">.*?<option value="1" selected', text)
           for field in ('regionId', 'companionId'))
text = public.get('/recommendations?themeId=&themeId=2')
assert re.findall(r'name="themeId" value="([0-9]+)" checked', text) == ['2']
assert '시연 자료' in public.get('/places/detail?id=1')
public.get('/merchants/detail?id=1')
# Guide lists keep the public detail's benefits without changing API list representations.
for collection, tab in (('products', 'products'), ('merchants', 'facilities')):
    with public.api('/api/v1/'+collection) as response:
        items = json.load(response)['items']
    guide = public.get('/merchants?tab='+tab)
    assert re.findall('/'+collection+r'/detail\?id=([0-9]+)', guide) == [item['id'] for item in items]
    for item in items:
        assert 'benefits' not in item
        with public.api('/api/v1/'+collection+'/'+item['id']) as response:
            detail = json.load(response)
        assert html.escape(detail['name']) in guide
        assert all(html.escape(benefit['name']) in guide for benefit in detail['benefits'])
for region in ('1', '2', '3'):
    with public.api('/api/v1/merchants?regionId='+region) as response:
        ids = [item['id'] for item in json.load(response)['items']]
    guide = public.get('/merchants?tab=facilities&regionId='+region)
    assert re.findall(r'/merchants/detail\?id=([0-9]+)', guide) == ids
assert '/passes/checkout' not in visitor.get('/products/detail?id=1')
assert 'product-price' not in visitor.text
assert '/journeys/new?productId=1' in visitor.text
checkout = visitor.get('/passes/checkout?productId=1'); assert '9,900원 결제하기' in checkout and '회권' not in checkout; visitor.submit('/passes/issue')
assert visitor.location == '/passes'
pid = re.search(r'/passes/detail\?id=([0-9]+)', visitor.get('/passes')).group(1)
text = visitor.get('/passes/detail?id='+pid)
assert '사용 가능' in text and 'ê' not in text
with visitor.api('/api/v1/me/passes/'+pid) as response:
    issued = json.load(response)
for key in ('startsAt','expiresAt'):
    kst = datetime.fromisoformat(issued[key]).astimezone(ZoneInfo('Asia/Seoul')).strftime('%Y-%m-%d %H:%M:%S 한국 시간')
    assert kst in text, (key, kst)
# Only a trip in progress presents the code; pass pages never do.
assert '혜택 사용 내역' in text and 'trip-pass-qr' not in text and 'class="code"' not in text
code = issued['code']
assert '/passes/refund' in text and '환불하기' in text
other.get('/passes/detail?id='+pid, 404)
text = visitor.get('/passes/checkout?productId=1')
assert 'role="status"' in text and '이용 기간이 겹치는' in text
assert not any(form['action'].endswith('/passes/issue') for form in visitor.forms)
assert f'href="{urllib.parse.urlsplit(BASE).path}/passes">내 투어패스 확인</a>' in text
text=visitor.get('/passes'); assert 'class="code"' not in text and 'trip-pass-qr' not in text and '구매 내역' in text
csrf=re.search(r'name="csrf" value="([^"]+)"',visitor.get('/profile')).group(1)
visitor.request('/passes/issue', {'csrf':csrf,'productId':'1'},409)
staff.get('/merchant/redeem'); text=staff.submit('/merchant/redeem/lookup', {'merchantId':'1','code':code}, 200)
assert code not in text
confirm = next(f['fields'] for f in staff.forms if f['action'].endswith('/merchant/redeem/confirm'))
staff.submit('/merchant/redeem/confirm')
assert '사용 성공' in staff.get(staff.location)
staff.request('/merchant/redeem/confirm', confirm, 409)
# A used pass cannot be refunded; an unused one is refunded once, by its owner only.
assert '/passes/refund' not in visitor.get('/passes/detail?id='+pid)
visitor.request('/passes/refund', {'csrf':csrf,'id':pid},409)
other.get('/passes/checkout?productId=1'); other.submit('/passes/issue')
pid2 = re.search(r'/passes/detail\?id=([0-9]+)', other.get('/passes')).group(1)
visitor.request('/passes/refund', {'csrf':csrf,'id':pid2},404)
other.get('/passes/detail?id='+pid2); other.submit('/passes/refund')
assert other.location == '/passes/detail?id='+pid2
text=other.get(other.location); assert '환불됨' in other.get('/passes') and '환불됨' in text and '방문객 환불' in text and '/passes/refund' not in text and 'class="code"' not in text
other.request('/passes/refund', {'csrf':re.search(r'name="csrf" value="([^"]+)"',other.get('/profile')).group(1),'id':pid2},409)
text=visitor.get('/feedback/history')
rid=re.search(r'/feedback/edit\?id=([0-9]+)',text).group(1)
text=visitor.get('/feedback/edit?id='+rid)
visitor.submit('/feedback/create', {'rating':'1','reasons':['INTEREST','COST'],'comment':'<script>alert(1)</script>'})
assert '본인 평가 1건' in visitor.get('/recommendations?themeId=2&companionId=1')
assert '&lt;script&gt;' in visitor.get('/feedback/edit?id='+rid)
other.get('/feedback/edit?id='+rid,404)
visitor.submit('/feedback/update', {'rating':'5','comment':'수정 의견'})
visitor.get('/feedback/edit?id='+rid); visitor.submit('/feedback/delete')
assert '본인 평가 1건' not in visitor.get('/recommendations?themeId=2&companionId=1')
# Personal travel forms and recommendation-to-journey flow.
public.get('/journeys',303)
staff.get('/journeys',403)
text=visitor.get('/journeys')
with visitor.api('/api/v1/me/journeys') as response:
    before_product_start=json.load(response)
text=visitor.get('/journeys/new?productId=1')
assert 'data-selection-order="place:1,place:2"' in text
assert 'value="시연용 1일 패스"' in text
with visitor.api('/api/v1/me/journeys') as response:
    assert json.load(response)==before_product_start
visitor.get('/journeys/new?productId=999999999',404)
visitor.get('/journeys/new?productId=unknown',400)
public.get('/journeys/new',303)
staff.get('/journeys/new',403)
text=visitor.get('/journeys/new')
visitor.submit('/journeys/create', {'name':'장소 없음','intent':'confirm'},400)
# Visitor navigation, tour pass guide, profile-only account controls, editable/deletable drafts.
text=visitor.get('/profile')
nav=text.split('aria-label="주 메뉴"')[1]
assert all('<span>'+label+'</span>' in nav for label in ('홈','내 투어패스','여행 만들기','내 여행','프로필'))
assert 'aria-label="투어패스 안내"' not in text and '/merchants?tab=' not in text
assert '/merchants?tab=facilities' in public.get('/merchants')
assert '구매 내역' in visitor.get('/passes') or '아직 투어패스가 없어요' in visitor.get('/passes')
for tab,title in (('products','전체 상품'),('facilities','이용 가능 시설')):
    guide=public.get('/merchants?tab='+tab)
    assert 'id="guide-'+tab+'-title">'+title+'</h1>' in guide and guide.count('<h1')==1
public.get('/merchants?tab=unknown',400)
public.get('/merchants?tab=usage',303); assert public.location == '/merchants'
assert '이렇게 이용해요' in public.get('/') and '<summary>이용 방법</summary>' in visitor.get('/')
assert '/merchants?tab=' not in staff.get('/merchant/redeem')
assert '혜택 사용 이력' in visitor.get('/passes') and '<summary>투어패스 유의사항</summary>' in visitor.get('/passes')
text=visitor.get('/journeys?status=ARCHIVED')
assert 'aria-label="내 여행 구분"' not in text and '/journeys?status=CONFIRMED' not in text
visitor.get('/journeys?status=CONFIRMED',303); assert visitor.location == '/passes'
visitor.get('/journeys/new');visitor.submit('/journeys/create', {'name':'임시 패스','placeId':['2','1']})
draft_url=visitor.location
assert draft_url.startswith('/journeys/edit?id=')
visitor.get('/journeys/photocards?id='+urllib.parse.parse_qs(urllib.parse.urlsplit(draft_url).query)['id'][0],409)
draft_id=urllib.parse.parse_qs(urllib.parse.urlsplit(draft_url).query)['id'][0]
text=visitor.get('/')
assert '임시 패스' in text
text=other.get('/')
assert '임시 패스' not in text
text=visitor.get(draft_url)
assert re.search(r'value="place:2"[^>]* checked', text)
other.get(draft_url,404)
other.get('/profile');other.submit('/logout')
other=Client('visitor2');other.get('/profile')
csrf=next(f['fields']['csrf'] for f in other.forms if f['action'].endswith('/logout'))
other.request('/journeys/delete', {'csrf':csrf,'id':draft_id},404)
visitor.get(draft_url);visitor.submit('/journeys/update', {'name':'수정 임시 패스','placeId':['1','2']})
visitor.get(visitor.location)
with visitor.api('/api/v1/me/journeys/'+draft_id) as response:
    edited=json.load(response)
assert edited['name']=='수정 임시 패스' and [p['placeId'] for p in edited['places']]==['1','2']
visitor.submit('/journeys/delete');visitor.get(draft_url,404)
assert '수정 임시 패스' not in visitor.get('/')
visitor.get('/journeys/new')
# The whole create rolls back if any place is unavailable.
with visitor.api('/api/v1/me/journeys') as response:
    before_journeys = json.load(response)
visitor.get('/journeys/new')
visitor.submit('/journeys/create', {'name':'실패 여행','placeId':['1','999999']},404)
with visitor.api('/api/v1/me/journeys') as response:
    assert json.load(response) == before_journeys
# The review step can confirm a trip and continue straight to buying its best-fitting pass.
text=other.get('/journeys/new'); assert 'id="purchase-journey"' in text and re.search(r'data-cards="[^"]*place:1\b', text)
other.submit('/journeys/create', {'name':'구매 여행','placeId':['1'],'intent':'purchase'})
assert re.fullmatch(r'/passes/checkout\?productId=1&journeyId=[0-9]+', other.location), other.location
assert '구매 여행' in other.get(other.location) and '결제하기' in other.text
visitor.get('/journeys/new')
visitor.submit('/journeys/create', {'name':'<script>나의 여행</script>','travelDate':'2026-10-01','placeId':['2','1','2'],'intent':'confirm'})
journey_url=visitor.location
jid=urllib.parse.parse_qs(urllib.parse.urlsplit(journey_url).query)['id'][0]
assert '&lt;script&gt;나의 여행' in visitor.get(journey_url)
with visitor.api('/api/v1/me/journeys/'+jid) as response:
    created=json.load(response)
assert [p['placeId'] for p in created['places']] == ['2','1']
photo_url='/journeys/photocards?id='+jid
assert '/journeys/photocards' not in visitor.get(journey_url)
visitor.get(photo_url,409)
other.get(photo_url,404)
public.get(photo_url,303)
staff.get(photo_url,403)
admin.get(photo_url,403)
other.get(journey_url,404)
visitor.get(journey_url)
csrf=next(f['fields']['csrf'] for f in visitor.forms if f['action'].endswith('/journeys/save'))
visitor.request('/journeys/delete', {'csrf':csrf,'id':jid},409)
visitor.get(journey_url)
# A trip in progress shows the visit order only; records are written after it is finished.
text=visitor.get(journey_url); assert 'journey-stops' in text and '여행 마치고 기록 남기기' in text
assert '/journeys/record' not in text and '/journeys/photo' not in text and 'class="code"' not in text and 'trip-pass-qr' not in text
# Once a pass is linked, the trip presents its QR and can no longer be reopened or deleted.
visitor.submit('/journeys/save', {'name':'나의 여행','travelDate':'2026-10-01','issuedPassId':pid})
text=visitor.get(journey_url); assert html.escape(code) not in text and 'class="code"' not in text and '남은 시간' in text and 'trip-pass-qr' in text
text=visitor.get('/passes/detail?id='+pid); assert 'class="code"' not in text and journey_url+'">QR 보기' in text
text=visitor.get('/passes'); assert '제작 중으로 보내기' not in text and '사용 완료 · 아카이브' in text
visitor.request('/journeys/save', {'csrf':csrf,'id':jid,'status':'PLANNING'},409)
visitor.get(journey_url); visitor.submit('/journeys/save', {'status':'ARCHIVED'})
assert visitor.location.endswith(journey_url)
text=visitor.get(journey_url); assert '방문 인증이 아니에요' in text and 'journey-stops' not in text and 'star-rating' in text
visitor.submit('/journeys/record', {'visitedOn':'2026-10-01','note':'<script>여행 메모</script>','rating':'4'})
assert '#record-' in visitor.location
assert '&lt;script&gt;여행 메모' in visitor.get(journey_url)
assert '/journeys/photocards' in visitor.get(journey_url)
text=visitor.get(photo_url)
assert '사진을 올리면 포토카드' in text
other.get(photo_url,404)
text=visitor.get(journey_url)
assert '이렇게 다녀왔어요' in text and '이 여행의 투어패스' not in text and '이름·날짜 바꾸기' not in text and html.escape(code) not in text and 'trip-pass-qr' not in text
with visitor.api('/api/v1/me/journeys/'+jid) as response:
    history=json.load(response)['benefitPassHistory']
assert history[0]['issuedPassId']==pid and history[0]['disconnectedAt'] is None
text=visitor.get('/journeys?status=ARCHIVED'); assert '나의 여행' in text and 'journey-ticket-action' not in text
# A finished trip stays finished.
for status in ('CONFIRMED','PLANNING'): visitor.request('/journeys/save', {'csrf':csrf,'id':jid,'status':status},409)
for values in ({'name':'바꾼 이름'},{'travelDate':'2026-10-02'}): visitor.request('/journeys/save', {'csrf':csrf,'id':jid,**values},409)
visitor.request('/journeys/delete', {'csrf':csrf,'id':jid},409)
text=visitor.get('/passes/detail?id='+pid); assert html.escape(code) not in text and 'trip-pass-qr' not in text and 'QR 보기' not in text
# All admin form variants render and retain their service contracts.
for collection in ('products','merchants','benefits'):
    admin.get('/admin/catalog?collection='+collection)
    admin.get('/admin/catalog?collection='+collection+'&id=1')
for collection in ('places','regions','themes','companion-types'):
    admin.get('/admin/ontology?collection='+collection)
    admin.get('/admin/ontology?collection='+collection+'&id=1')
for relation in ('has-theme','suitable-for','sub-theme-of'):
    admin.get('/admin/relations?type='+relation)
admin.get('/admin/catalog?collection=products&id=1')
admin.submit('/admin/catalog/save', {'name':'<script>상품</script>','description':'시연 상품','active':'true'})
assert '&lt;script&gt;' in public.get('/products/detail?id=1')
def revision():
    with public.api('/api/v1/recommendations') as response:
        return int(json.load(response)['modelRevision'])

# Create, revise and deactivate a concept through forms.
before=revision()
admin.get('/admin/ontology?collection=themes&create=1')
admin.submit('/admin/ontology/save', {'code':'WEB_THEME','name':'화면 검사 테마'})
assert revision()==before+1
theme_id=urllib.parse.parse_qs(urllib.parse.urlsplit(admin.location).query)['id'][0]
admin.get(admin.location); admin.submit('/admin/ontology/save', {'name':'화면 검사 테마 수정','active':'true'})
assert revision()==before+2
admin.get(admin.location); admin.submit('/admin/ontology/deactivate')
assert revision()==before+3
# Modify annotation, approve the DRAFT place and verify XSS escaping.
admin.get('/admin/ontology?collection=places&id=1')
admin.submit('/admin/ontology/save', {'name':'A 가상 체험','regionId':'1','description':'<script>소개</script>', 'locationDescription':'거북섬 가상 위치','active':'true','materialKind':'DEMO','sourceUrl':'','checkedOn':'','evidenceNote':'시연 근거','extraSourceUrl':'','extraCheckedOn':'','extraEvidenceNote':''})
public.get('/places/detail?id=1',404)
admin.get(admin.location); admin.submit('/admin/ontology/review', {'status':'APPROVED'})
assert '&lt;script&gt;' in public.get('/places/detail?id=1')
before=revision()
admin.get(admin.location); admin.submit('/admin/ontology/review', {'status':'APPROVED'})
assert revision()==before
admin.get('/admin/relations?type=has-theme&fromId=1&toId=1')
admin.submit('/admin/relations/save', {'fromId':'1','toId':'1','materialKind':'DEMO','sourceUrl':'','checkedOn':'','evidenceNote':'시연 관계 수정'})
admin.get(admin.location); admin.submit('/admin/relations/review', {'status':'APPROVED'})
assert revision()==before+2
before=revision()
# Reject a cycle via a form, not only via the API.
admin.get('/admin/relations?type=sub-theme-of')
admin.submit('/admin/relations/save', {'fromId':'2','toId':'1','materialKind':'DEMO','sourceUrl':'','checkedOn':'','evidenceNote':'시연 순환'},409)
assert revision()==before
admin.get('/admin/passes/detail?id='+pid); admin.submit('/admin/passes/cancel', {'reason':'화면 검사 취소'})
assert '취소됨' in visitor.get('/passes/detail?id='+pid)
visitor.get('/feedback/edit?id='+rid); visitor.submit('/feedback/create', {'rating':'4','comment':'취소 후 평가'})
visitor.get('/profile'); visitor.submit('/logout')
assert visitor.location == '/'
assert 'page-landing' in visitor.get('/')
visitor.get('/passes',303)
public.get('/login'); public.submit('/login', {'loginId':'visitor','password':'wrong'},401)
assert 'page-login' in public.text and 'role="alert"' in public.text
assert any(f['action'].endswith('/login') for f in public.forms)
print('PASS: JSP forms, UTF-8, KST, ownership, roles, CSRF, PRG, code confirmation, feedback XSS, admin CRUD/review/cycle/cancel')
