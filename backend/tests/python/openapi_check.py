"""Verify Springdoc OpenAPI generation against ApiController/ApiHandler and (optionally) a live API.

Usage:
  python3 backend/tests/python/openapi_check.py --static        # Offline contract verification
  python3 backend/tests/python/openapi_check.py [API base URL]  # Static + live HTTP verification
"""
import base64
import hashlib
import json
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
LEGACY_SPEC = ROOT / 'frontend/assets/api-docs/openapi.yaml'
PROPERTIES = ROOT / 'backend/src/main/resources/application.properties'
CONTROLLER = ROOT / 'backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiController.java'
HANDLER = ROOT / 'backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiHandler.java'
STRICT_POLICY = "default-src 'self'; img-src 'self' data: https://tile.openstreetmap.org; frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'self' https://kauth.kakao.com https://accounts.kakao.com"
METHODS = {'get', 'post', 'put', 'patch', 'delete'}
MUTATING = {'POST', 'PUT', 'PATCH', 'DELETE'}
SAMPLES = {'token': 'x', 'type': 'has-theme'}
ACCOUNTS = {'/me/': 'visitor', '/merchant/': 'staff-a', '/admin/': 'admin'}
HELPER_ALLOWED = {
    'catalogList': {'GET'},
    'catalogDetail': {'GET'},
    'adminList': {'GET', 'POST'},
    'adminCreate': {'GET', 'POST'},
    'adminGet': {'GET', 'PATCH'},
    'adminPatch': {'GET', 'PATCH'},
}


def normalize(path):
    return re.sub(r'\{[^}]*\}', '{}', path)


def controller_operations(text):
    """Extract (path -> HTTP methods) from Spring MVC method mappings and verify api.handle consistency."""
    class_idx = text.index('public class ApiController')
    body = text[class_idx:]
    mappings = list(re.finditer(r'@(Get|Post|Put|Patch|Delete)Mapping\("([^"]*)"\)', body))
    assert mappings, 'No HTTP method mappings found in ApiController'
    assert '@RequestMapping("/**")' not in body, 'ApiController must not declare a wildcard catch-all mapping'

    implemented = {}
    declared_allowed = {}
    for index, match in enumerate(mappings):
        end = mappings[index + 1].start() if index + 1 < len(mappings) else len(body)
        chunk = body[match.end():end]
        method = match[1].upper()
        raw_path = match[2]
        assert not raw_path.endswith('/'), f'Trailing-slash mapping should be normalized by UrlHandlerFilter: {raw_path!r}'
        assert '@Operation(' in chunk, f'Missing @Operation annotation on {method} {raw_path}'
        norm = normalize(raw_path or '/')
        implemented.setdefault(norm, set()).add(method)

        if handle_match := re.search(r'api\.handle\(\s*request\s*,\s*response\s*,\s*"([^"]*)"', chunk):
            allowed = {m.strip() for m in handle_match[1].split(',') if m.strip()}
        elif helper_match := re.search(r'\b(catalogList|catalogDetail|adminList|adminCreate|adminGet|adminPatch)\(', chunk):
            allowed = HELPER_ALLOWED[helper_match[1]]
        else:
            raise AssertionError(f'Missing api.handle(...) or helper delegation for {method} {raw_path}')
        assert method in allowed, f'{method} {raw_path} is not in allowed methods {allowed}'
        declared_allowed.setdefault(norm, []).append(allowed)

    for path, methods in implemented.items():
        for allowed in declared_allowed[path]:
            assert allowed == methods, f'Allow mismatch on {path}: mappings={sorted(methods)}, api.handle={sorted(allowed)}'
    return implemented


def check_static():
    assert not LEGACY_SPEC.exists(), f'Static YAML spec must be removed: {LEGACY_SPEC}'
    props = PROPERTIES.read_text(encoding='utf-8')
    assert 'scalar.path=/api-docs' in props
    assert 'springdoc.paths-to-match=/api/v1,/api/v1/**' in props
    assert 'spring.mvc.dispatch-options-request=true' in props
    assert not re.search(r'^\s*scalar\.url\s*=', props, re.M), 'scalar.url must not override Springdoc auto-generation'

    controller_text = CONTROLLER.read_text(encoding='utf-8')
    handler_text = HANDLER.read_text(encoding='utf-8')
    assert '@RestController' in controller_text
    assert '@RequestMapping("/api/v1")' in controller_text
    assert '"/api/v1"' in handler_text, 'ApiHandler must strip the /api/v1 base prefix'
    return controller_operations(controller_text)


def check_overview(description, operations):
    prefixes = {'방문객': '/me/', '담당자': '/merchant/', '관리자': '/admin/'}
    for role, paths, requests in re.findall(r'\| (공개|방문객|담당자|관리자) \| (\d+) \| (\d+) \|', description):
        if role == '공개':
            selected = [path for path in operations if not path.startswith(tuple(prefixes.values()))]
        else:
            selected = [path for path in operations if path.startswith(prefixes[role])]
        assert (int(paths), int(requests)) == (len(selected), sum(len(operations[path]) for path in selected)), role
    total = re.search(r'\*\*(\d+)개 경로, (\d+)개 요청\*\*', description)
    assert total and (int(total[1]), int(total[2])) == (len(operations), sum(map(len, operations.values()))), total


def fetch_generated_spec():
    from api_check import BASE
    from http_support import opener, send

    web = BASE.removesuffix('/api/v1')
    http = opener()
    status, headers, raw = send(http, urllib.request.Request(web + '/v3/api-docs'))
    assert status == 200, status
    assert headers['Content-Type'].startswith('application/json'), headers['Content-Type']
    assert headers['Content-Security-Policy'] == STRICT_POLICY
    assert 'Set-Cookie' not in headers
    spec = json.loads(raw.decode('utf-8'))
    assert spec['openapi'].startswith('3.1'), spec['openapi']
    assert spec['info']['title'] == '시흥 투어패스 API'
    assert spec['components']['securitySchemes']['basicAuth']['scheme'] == 'basic'
    assert 'ErrorResponse' in spec['components']['schemas']
    return spec


def check_live_spec(implemented):
    spec = fetch_generated_spec()
    operations = {}
    for full_path, item in spec['paths'].items():
        assert full_path == '/api/v1' or full_path.startswith('/api/v1/'), full_path
        rel_path = full_path.removeprefix('/api/v1') or '/'
        methods = set()
        for method_name, op in item.items():
            if method_name.lower() not in METHODS:
                continue
            method = method_name.upper()
            methods.add(method)
            if method in MUTATING:
                csrf = [p for p in op.get('parameters', []) if p.get('in') == 'header' and p.get('name') == 'X-CSRF-Token']
                assert csrf and csrf[0].get('required') is True and csrf[0]['schema'].get('default') == 'api', (full_path, method)
        operations[rel_path] = methods

    check_overview(spec['info']['description'], operations)
    documented = {normalize(path): methods for path, methods in operations.items()}
    assert set(documented) == set(implemented), {
        'missing from spec': sorted(set(implemented) - set(documented)),
        'missing from API': sorted(set(documented) - set(implemented)),
    }
    mismatches = {
        path: {'API': sorted(implemented[path]), 'spec': sorted(documented[path])}
        for path in sorted(documented)
        if documented[path] != implemented[path]
    }
    assert not mismatches, f'HTTP method mismatches between ApiController and /v3/api-docs: {mismatches}'
    return operations


def check_methods(operations):
    from api_check import Client

    clients = {}
    for path, methods in operations.items():
        login = next((name for prefix, name in ACCOUNTS.items() if path.startswith(prefix)), None)
        client = clients.setdefault(login, Client(login))
        url = '' if path == '/' else re.sub(r'\{(\w+)\}', lambda match: SAMPLES.get(match[1], '1'), path)
        client.request('OPTIONS', url, expected=204)
        allowed = {method.strip() for method in client.headers['Allow'].split(',')} - {'HEAD', 'OPTIONS'}
        assert allowed == methods, (path, 'API', sorted(allowed), 'spec', sorted(methods))


def check_page():
    from api_check import BASE
    from http_support import opener, send

    web = BASE.removesuffix('/api/v1')
    http = opener()
    status, headers, page = send(http, urllib.request.Request(web + '/docs'))
    assert status == 200, status
    html = page.decode()
    assert '<title>시흥 투어패스 API</title>' in html
    script, = re.findall(r'<script>(\s*Scalar\.createApiReference\(.*?)</script>', html, re.S)
    digest = base64.b64encode(hashlib.sha256(script.encode()).digest()).decode()
    assert headers['Content-Security-Policy'] == (
        f"default-src 'self'; script-src 'self' 'sha256-{digest}'; "
        "style-src 'self' 'unsafe-inline'; img-src 'self' data:; "
        "frame-ancestors 'none'; base-uri 'none'; object-src 'none'; form-action 'self'"
    )
    assert f'"url":"{web}/v3/api-docs"' in script, script
    context_path = urllib.parse.urlsplit(web).path
    assert f'src="{context_path}/api-docs/scalar.js"' in html
    status, headers, bundle = send(http, urllib.request.Request(web + '/api-docs/scalar.js'))
    assert status == 200 and bundle
    assert headers['Content-Type'].startswith('application/javascript')
    assert headers['Content-Security-Policy'] == STRICT_POLICY
    assert 'Set-Cookie' not in headers
    status, _, _ = send(http, urllib.request.Request(web + '/assets/api-docs/openapi.yaml'))
    assert status == 404, status
    for path in ('/', '/assets/css/style.css', '/api/v1/'):
        _, headers, _ = send(http, urllib.request.Request(web + path))
        assert headers['Content-Security-Policy'] == STRICT_POLICY, path
    for name in ('leaflet.js', 'leaflet.css'):
        status, _, _ = send(http, urllib.request.Request(web + '/webjars/leaflet/1.9.4/dist/' + name))
        assert status == 200, name
    status, _, _ = send(http, urllib.request.Request(web + '/webjars/scalar__api-reference/none.js'))
    assert status == 404


if __name__ == '__main__':
    static_only = '--static' in sys.argv[1:]
    implemented = check_static()
    if static_only:
        total_ops = sum(len(methods) for methods in implemented.values())
        print(f'PASS: OpenAPI contract matches {len(implemented)} paths and {total_ops} operations statically')
    else:
        operations = check_live_spec(implemented)
        check_methods(operations)
        check_page()
        print(f'OpenAPI document matches {len(operations)} paths')
