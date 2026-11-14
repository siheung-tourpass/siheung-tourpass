const assert = require('node:assert/strict');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');

const root = (process.argv[2] || 'http://localhost:8080/siheung-tourpass').replace(/\/$/, '');

async function openRequest(page, group, operation, method, path) {
  const toggle = page.getByRole('button', { name: `Open Group - ${group}`, exact: true });
  if (await toggle.isVisible()) await toggle.click();
  await page.getByRole('link', { name: operation }).click();
  await page.getByRole('button', { name: `Test Request (${method.toLowerCase()} ${path})`, exact: true }).click();
}

async function send(page, method, path, status, query = '') {
  const url = `${root}/api/v1${path}`;
  const [response] = await Promise.all([
    page.waitForResponse(response => response.url() === url + query && response.request().method() === method),
    page.getByRole('button', { name: `Send ${method.toLowerCase()} request to ${new URL(url).pathname}`, exact: true }).click(),
  ]);
  assert.equal(response.status(), status, `${method} ${path}`);
  return response;
}

(async () => {
  const browser = await chromium.launch({ headless: true, channel: 'chrome' });
  try {
    const page = await browser.newPage();
    page.setDefaultTimeout(10000);
    const request = page.getByRole('region', { name: /^Request:/ });
    await page.goto(root + '/api-docs');
    await page.getByRole('heading', { name: '시흥 투어패스 API', exact: true }).waitFor();

    await openRequest(page, '공개 · 시작점', /^현재 인증 상태와/, 'GET', '/');
    const index = await send(page, 'GET', '/', 200);
    assert.equal((await index.json()).user, null);
    await page.getByRole('button', { name: 'Close Client', exact: true }).click();

    await openRequest(page, '방문객 · 여행', /^내 여행 목록을/, 'GET', '/me/journeys');
    await request.getByRole('tab', { name: 'Auth', exact: true }).click();
    await request.getByRole('combobox').fill('visitor');
    await request.getByRole('textbox', { name: 'Password', exact: true }).fill('DemoPass!2026');
    await send(page, 'GET', '/me/journeys', 200, '?page=1&size=20');
    await page.getByRole('button', { name: 'Close Client', exact: true }).click();

    await openRequest(page, '방문객 · 여행', /^이름과 여행 날짜로/, 'POST', '/me/journeys');
    await request.getByRole('tab', { name: 'Headers', exact: true }).click();
    assert(await request.getByRole('checkbox', { name: 'Include X-CSRF-Token in request' }).isChecked());
    const created = await send(page, 'POST', '/me/journeys', 201);
    assert.equal((await created.request().allHeaders())['x-csrf-token'], 'api');
    assert.equal((await created.json()).name, created.request().postDataJSON().name);
    console.log('Scalar public GET, Basic authentication and CSRF-protected POST passed');
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
