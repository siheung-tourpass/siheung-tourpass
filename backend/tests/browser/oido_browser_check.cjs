const assert = require('node:assert/strict');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const root = process.argv[2] || 'http://localhost:8080/siheung-tourpass';

(async () => {
  const browser = await chromium.launch({channel: 'chrome', headless: true});
  try {
    const page = await browser.newPage({viewport: {width: 360, height: 784}, isMobile: true, hasTouch: true});
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto(root + '/');
    await page.getByRole('link', {name: '오이도 갯벌 탐험', exact: true}).click();
    const count = page.locator('[data-oido-count]');
    assert.equal(await count.textContent(), '0 / 3개');
    await page.getByRole('link', {name: '현장 QR 표지 보기'}).click();
    const missionLinks = await page.locator('.oido-code').evaluateAll(links => links.map(link => link.href));
    assert.deepEqual(missionLinks, ['mudflat', 'tree', 'lighthouse'].map(id => root + '/explore/oido?mission=' + id));
    assert.equal(await page.locator('.oido-code svg path').count(), 3);
    assert.equal(await page.locator('.oido-marker').count(), 1);

    await page.goto(missionLinks[0]);
    await page.getByRole('button', {name: '넓게 보여요'}).tap();
    assert.equal(await count.textContent(), '1 / 3개');
    await page.reload();
    assert.equal(await count.textContent(), '1 / 3개');
    assert(await page.getByRole('heading', {name: '관찰 스탬프를 받았어요'}).isVisible());

    await page.goto(missionLinks[1]);
    const camera = page.locator('#oido-camera');
    const picture = page.locator('#oido-picture');
    const cameraButton = page.getByRole('button', {name: '카메라로 보기 (AR)'});
    const pictureButton = page.getByRole('button', {name: '그림으로 보기'});
    await page.evaluate(() => {
      navigator.mediaDevices.getUserMedia = async () => { throw new DOMException('Denied', 'NotAllowedError'); };
    });
    await cameraButton.tap();
    await page.waitForFunction(() => document.querySelector('[data-camera-status]').textContent.includes('카메라를 열 수 없어요'));
    assert(await picture.isVisible());
    assert.equal(await pictureButton.getAttribute('aria-pressed'), 'true');
    await page.locator('[data-tide="low"]').tap();
    assert.match(await page.locator('[data-tide-caption]').textContent(), /갯벌이 드러나요/);

    await page.evaluate(() => {
      const input = document.createElement('canvas');
      input.width = 320;
      input.height = 240;
      const ctx = input.getContext('2d');
      let markerVisible = false;
      window.drawTestMarker = () => { markerVisible = true; };
      function drawCameraFrame() {
        ctx.fillStyle = 'white';
        ctx.fillRect(0, 0, 320, 240);
        if (!markerVisible) return;
        for (const [x, color] of [[105, '#df239b'], [215, '#00bfc7']]) {
          ctx.fillStyle = color;
          ctx.beginPath();
          ctx.arc(x, 120, 20, 0, 2 * Math.PI);
          ctx.fill();
        }
      }
      navigator.mediaDevices.getUserMedia = async () => {
        window.testVideoTrack = input.captureStream(12).getVideoTracks()[0];
        const frameTimer = window.setInterval(() => {
          if (window.testVideoTrack.readyState === 'live') drawCameraFrame();
          else window.clearInterval(frameTimer);
        }, 50);
        return new MediaStream([window.testVideoTrack]);
      };
    });
    await cameraButton.tap();
    await page.waitForFunction(() => document.querySelector('[data-camera-status]').textContent.includes('함께 들어오게'), null, {timeout: 5000})
      .catch(async error => { throw new Error(await page.locator('[data-camera-status]').textContent(), {cause: error}); });
    assert(await camera.isVisible());
    await page.evaluate(() => window.drawTestMarker());
    await page.waitForFunction(() => document.querySelector('[data-camera-status]').textContent.includes('표식을 찾았어요'), null, {timeout: 5000});
    assert(await camera.locator('canvas').evaluate(canvas =>
      canvas.getContext('2d').getImageData(canvas.width / 2, canvas.height / 2, 1, 1).data[3] > 0));
    await pictureButton.tap();
    assert.equal(await page.evaluate(() => window.testVideoTrack.readyState), 'ended');

    const answers = page.locator('.oido-answers');
    await answers.getByRole('button', {name: '밀물', exact: true}).tap();
    assert.equal(await count.textContent(), '1 / 3개');
    await answers.getByRole('button', {name: '썰물', exact: true}).tap();
    assert.equal(await count.textContent(), '2 / 3개');
    await page.getByRole('button', {name: '밀물·썰물 다시 보기'}).tap();
    assert(await picture.isVisible());

    await page.goto(missionLinks[2]);
    await answers.getByRole('button', {name: '몸통'}).tap();
    assert.equal(await count.textContent(), '2 / 3개');
    await answers.getByRole('button', {name: '꼭대기'}).tap();
    assert.equal(await count.textContent(), '3 / 3개');
    assert(await page.getByRole('link', {name: '투어패스 혜택 보기'}).isVisible());

    await page.goto(root + '/explore/oido');
    assert.equal(await count.textContent(), '3 / 3개');
    assert(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    const invalid = await page.goto(root + '/explore/oido?mission=unknown');
    assert.equal(invalid.status(), 404);
    assert.deepEqual(errors, []);
    console.log('PASS: Oido QR targets, three mobile missions, camera denial, marker overlay, camera release, stamps and completion');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
