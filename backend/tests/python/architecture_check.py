"""Guard the source boundaries of the layered monolith and MVC application."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[3]
JAVA = ROOT / 'backend/src/main/java/kr/ac/siheung/tourpass'
SQL = re.compile(r'"\s*(?:SELECT\s|INSERT\s+INTO\s|UPDATE\s|DELETE\s+FROM\s)', re.I)
JDBC = re.compile(r'\.(?:prepareStatement|createStatement|executeQuery|executeUpdate)\s*\(')
LAYERS = ('controller', 'filter', 'service', 'dao')


def check():
    errors = []
    for layer in LAYERS:
        assert list((JAVA / layer).glob('*.java')), f'No {layer} sources found'
    for path in JAVA.rglob('*.java'):
        source = path.read_text()
        label = path.relative_to(ROOT)
        parts = path.relative_to(JAVA).parts
        package = '.'.join(('kr.ac.siheung.tourpass', *parts[:-1]))
        assert f'package {package};' in source, f'{label}: wrong package'
        layer = parts[0]
        assert layer in ('config', *LAYERS, 'TourpassApplication.java'), label
        if layer in ('controller', 'filter', 'service') and (SQL.search(source) or JDBC.search(source)):
            errors.append(f'{label}: SQL execution belongs in DAO')
        if layer in ('controller', 'filter') and re.search(r'\bdao\.|\b\w+Dao\b|\bSql\b', source):
            errors.append(f'{label}: presentation must call service, not DAO')
        if layer == 'service' and re.search(r'\bSql\b|jakarta\.servlet|tourpass\.(?:controller|filter|config)\b', source):
            errors.append(f'{label}: service must use DAO and stay independent of HTTP and configuration')
        if layer == 'dao' and re.search(r'tourpass\.(?:controller|filter|service|config)\b|jakarta\.servlet', source):
            errors.append(f'{label}: DAO must stay independent of service, HTTP and configuration')
    views = sorted((ROOT / 'frontend/WEB-INF/views').rglob('*.jsp*'))
    assert views, 'No JSP views found'
    for path in views:
        if re.search(r'<%(?![@-])|<sql:|kr\.ac\.siheung\.tourpass|java\.sql', path.read_text()):
            errors.append(f'{path.relative_to(ROOT)}: view must not contain Java or SQL tags')
    assert not errors, '\n'.join(errors)


if __name__ == '__main__':
    check()
    print('PASS: layered monolith / MVC source boundaries')
