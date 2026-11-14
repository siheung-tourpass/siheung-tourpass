"""Compare the OpenAPI document with ApiController/ApiHandler and (optionally) a live API.

Usage:
  python3 backend/tests/python/openapi_check.py --static        # Offline contract verification
  python3 backend/tests/python/openapi_check.py [API base URL]  # Static + live HTTP verification
"""
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
SPEC = ROOT / 'frontend/assets/api-docs/openapi.yaml'
CONTROLLER = ROOT / 'backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiController.java'
HANDLER = ROOT / 'backend/src/main/java/kr/ac/siheung/tourpass/controller/ApiHandler.java'
STRICT_POLICY = "default-src 'self'; img-src 'self' data: https://tile.openstreetmap.org; frame-ancestors 'none'; base-uri 'none'"
METHODS = {'get', 'post', 'put', 'patch', 'delete'}
SAMPLES = {'token': 'x', 'type': 'has-theme'}
ACCOUNTS = {'/me/': 'visitor', '/merchant/': 'staff-a', '/admin/': 'admin'}


def spec_operations(text):
    """Read paths and methods by indentation so the check needs no YAML package."""
    body = text.split('\npaths:\n', 1)[1].split('\ncomponents:\n', 1)[0]
    operations, path = {}, None
    for line in body.splitlines():
        if match := re.fullmatch(r'  (/\S*):', line):
            path = match[1]
            operations[path] = set()
        elif (match := re.fullmatch(r'    (\w+):', line)) and match[1] in METHODS:
            operations[path].add(match[1].upper())
    return operations


def check_overview(text, operations):
    """The overview table in info.description states counts, so keep them true."""
    prefixes = {'방문객': '/me/', '담당자': '/merchant/', '관리자': '/admin/'}
    for role, paths, requests in re.findall(r'\| (공개|방문객|담당자|관리자) \| (\d+) \| (\d+) \|', text):
        if role == '공개':
            selected = [path for path in operations if not path.startswith(tuple(prefixes.values()))]
        else:
            selected = [path for path in operations if path.startswith(prefixes[role])]
        assert (int(paths), int(requests)) == (len(selected), sum(len(operations[path]) for path in selected)), role
    total = re.search(r'\*\*(\d+)개 경로, (\d+)개 요청\*\*', text)
    assert (int(total[1]), int(total[2])) == (len(operations), sum(map(len, operations.values()))), total[0]


def normalize(path):
    return re.sub(r'\{[^}]*\}', '{}', path)


def expand(path):
    match = re.search(r'\{\w+:([^}]+)\}', path)
    if not match:
        return [path]
    return [item for choice in match[1].split('|') for item in expand(path[:match.start()] + choice + path[match.end():])]


def _parse_method_expr(expr, expanded_path):
    expr = expr.strip()
    if match := re.fullmatch(r'"([^"]*)"', expr):
        return {m.strip() for m in match[1].split(',') if m.strip()}
    if match := re.fullmatch(r'action\.equals\("(\w+)"\)\s*\?\s*"([^"]+)"\s*:\s*"([^"]+)"', expr):
        branch = match[2] if expanded_path.rstrip('/').endswith('/' + match[1]) else match[3]
        return {m.strip() for m in branch.split(',') if m.strip()}
    if match := re.fullmatch(r'id\s*==\s*null\s*\?\s*"([^"]+)"\s*:\s*"([^"]+)"', expr):
        has_id = expanded_path.rstrip('/').endswith('/{id}')
        branch = match[2] if has_id else match[1]
        return {m.strip() for m in branch.split(',') if m.strip()}
    raise AssertionError(f'Unsupported api.handle methods expression: {expr!r} for {expanded_path}')


def controller_operations(text):
    """Extract normalized (path -> allowed HTTP methods) pairs from ApiController."""
    class_idx = text.index('public class ApiController')
    body = text[class_idx:]
    annotations = list(re.finditer(r'@RequestMapping\((?:\{)?("[^)]*?")\}?\)', body))
    assert annotations, 'No @RequestMapping handlers found in ApiController'

    implemented = {}
    for index, match in enumerate(annotations):
        end = annotations[index + 1].start() if index + 1 < len(annotations) else len(body)
        chunk = body[match.end():end]
        handle_match = re.search(r'api\.handle\(\s*request\s*,\s*response\s*,\s*(.+?)\s*,\s*x\s*->', chunk)
        assert handle_match, f'Missing api.handle(...) call for mapping: {match[0]}'
        method_expr = handle_match[1]
        for raw_path in re.findall(r'"([^"]*)"', match[1]):
            if raw_path == '/**':
                continue
            for expanded in expand(raw_path):
                norm = normalize(expanded.rstrip('/') or '/')
                methods = _parse_method_expr(method_expr, expanded)
                implemented.setdefault(norm, set()).update(methods)
    return implemented


def controller_paths(text):
    return set(controller_operations(text))


def check_prefix_contract(controller_text, handler_text, spec_text):
    """Ensure ApiController, ApiHandler, and openapi.yaml agree on the /api/v1 base path."""
    controller_prefix = re.search(r'@RequestMapping\(value\s*=\s*"([^"]+)"', controller_text)
    assert controller_prefix and controller_prefix[1] == '/api/v1', controller_prefix
    assert '"/api/v1"' in handler_text, 'ApiHandler must strip the /api/v1 base prefix'
    assert re.search(r'^\s*-\s+url:\s+\S*/api/v1\s*$', spec_text, re.M), 'openapi.yaml server URL must target /api/v1'


def check_paths(operations):
    documented = {normalize(path): methods for path, methods in operations.items()}
    implemented = controller_operations(CONTROLLER.read_text(encoding='utf-8'))
    assert set(documented) == set(implemented), {
        'missing from spec': sorted(set(implemented) - set(documented)),
        'missing from API': sorted(set(documented) - set(implemented)),
    }
    mismatches = {
        path: {'API': sorted(implemented[path]), 'spec': sorted(documented[path])}
        for path in sorted(documented)
        if documented[path] != implemented[path]
    }
    assert not mismatches, f'HTTP method mismatches between ApiController and openapi.yaml: {mismatches}'


def check_static():
    spec_text = SPEC.read_text(encoding='utf-8')
    controller_text = CONTROLLER.read_text(encoding='utf-8')
    handler_text = HANDLER.read_text(encoding='utf-8')
    operations = spec_operations(spec_text)
    check_prefix_contract(controller_text, handler_text, spec_text)
    check_overview(spec_text, operations)
    check_paths(operations)
    return operations


def check_methods(operations):
    from api_check import Client

    clients = {}
    for path, methods in operations.items():
        login = next((name for prefix, name in ACCOUNTS.items() if path.startswith(prefix)), None)
        client = clients.setdefault(login, Client(login))
        url = re.sub(r'\{(\w+)\}', lambda match: SAMPLES.get(match[1], '1'), path)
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
    assert headers['Content-Security-Policy'] == "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'"
    html = page.decode()
    assets = re.findall(r'(?:src|href)="\.\./\.\./(webjars/[^"]+)"', html)
    assert len(assets) == 1, assets
    for asset in assets:
        status, headers, _ = send(http, urllib.request.Request(web + '/' + asset))
        assert status == 200, asset
        assert 'Set-Cookie' not in headers, asset
    for name in ('init.js', 'openapi.yaml'):
        status, headers, _ = send(http, urllib.request.Request(web + '/assets/api-docs/' + name))
        assert status == 200, name
        assert headers['Content-Security-Policy'] == STRICT_POLICY, name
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
    operations = check_static()
    if static_only:
        total_ops = sum(len(methods) for methods in operations.values())
        print(f'PASS: OpenAPI contract matches {len(operations)} paths and {total_ops} operations statically')
    else:
        check_methods(operations)
        check_page()
        print(f'OpenAPI document matches {len(operations)} paths')
