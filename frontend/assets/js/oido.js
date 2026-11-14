'use strict';

document.querySelector('[data-oido-print]')?.addEventListener('click', () => window.print());

const oido = document.querySelector('[data-oido]');
if (oido) {
  const mission = oido.dataset.mission;
  const missionPanel = oido.querySelector('[data-oido-mission]');
  const earnedPanel = oido.querySelector('[data-oido-earned]');
  const answerStatus = oido.querySelector('[data-answer-status]');
  const stops = [...oido.querySelectorAll('[data-stop]')];
  const count = oido.querySelector('[data-oido-count]');
  const finish = oido.querySelector('[data-oido-finish]');
  const storageStatus = oido.querySelector('[data-storage-status]');
  const earnedThisPage = new Set();
  const stampKey = (id) => 'tourpass.oido.stamp.' + id;
  let replay = false;
  const tideViewer = mission === 'tree' ? setupOidoTideViewer(oido) : null;

  function hasStamp(id) {
    try {
      return earnedThisPage.has(id) || localStorage.getItem(stampKey(id)) === '1';
    } catch {
      return earnedThisPage.has(id);
    }
  }

  function renderProgress() {
    let total = 0;
    for (const stop of stops) {
      const earned = hasStamp(stop.dataset.stop);
      total += Number(earned);
      stop.classList.toggle('is-earned', earned);
      const badge = stop.querySelector('[data-stamp]');
      badge.textContent = badge.dataset.stamp + (earned ? ' · 획득' : ' · 미획득');
    }
    count.textContent = total + ' / ' + stops.length + '개';
    finish.hidden = total !== stops.length;
    oido.querySelector('[data-oido-guide]').hidden = total === stops.length;
    if (mission) {
      const earned = hasStamp(mission);
      missionPanel.hidden = earned && !replay;
      earnedPanel.hidden = !earned;
      if (missionPanel.hidden) tideViewer?.showPicture();
    }
  }

  for (const option of oido.querySelectorAll('[data-answer]')) {
    option.addEventListener('click', () => {
      if (option.dataset.answer === 'retry') {
        answerStatus.textContent = mission === 'tree'
          ? '두 물때를 비교하고 갯벌이 더 많이 보이는 때를 골라보세요.'
          : '등대에서 가장 높은 곳을 살펴보세요.';
        return;
      }

      earnedThisPage.add(mission);
      try {
        localStorage.setItem(stampKey(mission), '1');
      } catch {
        storageStatus.textContent = '이 브라우저에서 저장할 수 없어 페이지를 닫으면 이 스탬프가 사라져요.';
      }
      replay = false;
      renderProgress();
      earnedPanel.focus();
    });
  }

  oido.querySelector('[data-oido-replay]')?.addEventListener('click', () => {
    replay = true;
    missionPanel.querySelector('fieldset').hidden = true;
    renderProgress();
    oido.querySelector('[data-mode="picture"]').focus();
  });

  window.addEventListener('pageshow', renderProgress);
  window.addEventListener('storage', renderProgress);
  renderProgress();
}

function drawOidoTide(context, width, height, lowTide) {
  context.save();
  context.scale(width / 320, height / 160);
  context.fillStyle = '#dcefed';
  context.fillRect(0, 0, 320, 160);
  context.fillStyle = '#7ba8a1';
  context.beginPath();
  context.moveTo(0, 59);
  context.quadraticCurveTo(51, 27, 110, 58);
  context.quadraticCurveTo(154, 21, 216, 57);
  context.quadraticCurveTo(261, 37, 320, 61);
  context.lineTo(320, 100);
  context.lineTo(0, 100);
  context.fill();
  context.fillStyle = '#34887f';
  context.fillRect(0, 65, 320, 95);

  if (lowTide) {
    context.fillStyle = '#b38d65';
    context.beginPath();
    context.moveTo(0, 106);
    context.bezierCurveTo(62, 130, 116, 78, 185, 108);
    context.bezierCurveTo(228, 128, 270, 96, 320, 114);
    context.lineTo(320, 160);
    context.lineTo(0, 160);
    context.fill();
  }

  context.strokeStyle = lowTide ? '#7f573f' : '#b5e2da';
  context.lineCap = 'round';
  context.lineWidth = 3;
  for (const [x, y] of [[21, 137], [91, 119], [149, 141], [228, 135], [265, 120]]) {
    context.beginPath();
    context.moveTo(x, y);
    context.quadraticCurveTo(x + 12, y - 4, x + 23, y);
    context.stroke();
  }
  context.restore();
}

function findOidoMarker(frame) {
  const pink = { x: 0, y: 0, pixels: 0 };
  const teal = { x: 0, y: 0, pixels: 0 };

  // shortcut: two-color tracking assumes a clear, front-facing print, use an image tracker if field tests need more tolerance
  for (let pixel = 0; pixel < frame.width * frame.height; pixel++) {
    const offset = pixel * 4;
    const r = frame.data[offset], g = frame.data[offset + 1], b = frame.data[offset + 2];
    let point;
    if (r > 125 && r - g > 70 && b - g > 50 && r - b > 25) point = pink;
    if (g > 100 && g - r > 65 && b - r > 75 && Math.abs(b - g) < 48) point = teal;
    if (point) {
      point.x += pixel % frame.width;
      point.y += Math.floor(pixel / frame.width);
      point.pixels++;
    }
  }
  if (pink.pixels < 22 || teal.pixels < 22) return null;

  const dx = teal.x / teal.pixels - pink.x / pink.pixels;
  const dy = teal.y / teal.pixels - pink.y / pink.pixels;
  const distance = Math.hypot(dx, dy);
  const area = distance ** 2;
  if (distance < 20 || [pink, teal].some((point) => point.pixels < area * 0.065 || point.pixels > area * 0.24)) return null;

  return {
    x: pink.x / pink.pixels + dx / 2,
    y: pink.y / pink.pixels + dy / 2,
    width: distance * 1.55,
    angle: Math.atan2(dy, dx)
  };
}

function setupOidoTideViewer(root) {
  const picture = root.querySelector('#oido-picture');
  const pictureContext = picture.getContext('2d');
  const camera = root.querySelector('#oido-camera');
  const video = camera.querySelector('video');
  const overlay = camera.querySelector('canvas');
  const overlayContext = overlay.getContext('2d');
  const sample = document.createElement('canvas');
  const sampleContext = sample.getContext('2d', { willReadFrequently: true });
  const cameraStatus = root.querySelector('[data-camera-status]');
  const caption = root.querySelector('[data-tide-caption]');
  const cameraButton = root.querySelector('[data-mode="camera"]');
  const pictureButton = root.querySelector('[data-mode="picture"]');
  let lowTide = false;
  let stream;
  let timer;
  let request = 0;

  function report(message) {
    if (cameraStatus.textContent !== message) cameraStatus.textContent = message;
  }

  function showPicture(message = '') {
    request++;
    clearInterval(timer);
    stream?.getTracks().forEach((track) => track.stop());
    stream = undefined;
    video.srcObject = null;
    camera.hidden = true;
    picture.hidden = false;
    cameraButton.setAttribute('aria-pressed', 'false');
    pictureButton.setAttribute('aria-pressed', 'true');
    report(message);
  }

  function trackMarker() {
    if (video.readyState < 2) return;
    if (sample.width !== 192 || sample.height !== Math.round(192 * video.videoHeight / video.videoWidth)) {
      sample.width = 192;
      sample.height = Math.round(192 * video.videoHeight / video.videoWidth);
      overlay.width = sample.width * 2;
      overlay.height = sample.height * 2;
    }
    sampleContext.drawImage(video, 0, 0, sample.width, sample.height);
    const marker = findOidoMarker(sampleContext.getImageData(0, 0, sample.width, sample.height));
    overlayContext.clearRect(0, 0, overlay.width, overlay.height);

    if (!marker) {
      report('표지판의 분홍 원과 청록 원이 화면에 함께 들어오게 비춰주세요.');
      return;
    }
    report('표식을 찾았어요. 밀물과 썰물을 바꿔보세요.');
    overlayContext.save();
    overlayContext.translate(marker.x * 2, marker.y * 2);
    overlayContext.rotate(marker.angle);
    overlayContext.translate(-marker.width, -marker.width / 2);
    drawOidoTide(overlayContext, marker.width * 2, marker.width, lowTide);
    overlayContext.restore();
  }

  cameraButton.addEventListener('click', async () => {
    if (!camera.hidden) return;
    if (!navigator.mediaDevices?.getUserMedia || !sampleContext || !overlayContext) {
      showPicture('이 환경에서는 카메라를 사용할 수 없어요. 그림으로 계속할 수 있어요.');
      return;
    }
    const current = ++request;
    camera.hidden = false;
    overlayContext.clearRect(0, 0, overlay.width, overlay.height);
    picture.hidden = true;
    cameraButton.setAttribute('aria-pressed', 'true');
    pictureButton.setAttribute('aria-pressed', 'false');
    report('카메라를 열고 있어요.');
    try {
      const opened = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false });
      if (current !== request) {
        opened.getTracks().forEach((track) => track.stop());
        return;
      }
      stream = opened;
      stream.getVideoTracks()[0].addEventListener('ended', () => {
        if (current === request) showPicture('카메라가 종료됐어요. 그림으로 계속할 수 있어요.');
      });
      video.srcObject = stream;
      await video.play();
      if (current === request) timer = setInterval(trackMarker, 100);
    } catch {
      if (current === request) showPicture('카메라를 열 수 없어요. 그림으로 계속할 수 있어요.');
    }
  });

  pictureButton.addEventListener('click', () => showPicture());
  const tideButtons = [...root.querySelectorAll('[data-tide]')];
  for (const button of tideButtons) {
    button.addEventListener('click', () => {
      lowTide = button.dataset.tide === 'low';
      for (const choice of tideButtons) choice.setAttribute('aria-pressed', String(choice === button));
      if (pictureContext) drawOidoTide(pictureContext, picture.width, picture.height, lowTide);
      caption.textContent = lowTide ? '썰물 · 바닷물이 빠지며 갯벌이 드러나요.' : '밀물 · 바닷물이 들어와 갯벌을 덮어요.';
    });
  }
  if (pictureContext) drawOidoTide(pictureContext, picture.width, picture.height, lowTide);
  window.addEventListener('pagehide', () => showPicture());
  document.addEventListener('visibilitychange', () => {
    if (document.hidden && !camera.hidden) showPicture();
  });
  return { showPicture };
}
