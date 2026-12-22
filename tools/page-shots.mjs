// Screenshots of the live page at exactly the same viewport the emulator runs at:
// 390 x 844 CSS px, deviceScaleFactor 3  ->  1170 x 2532 px, matching adb screencap.
import fs from 'node:fs';
import puppeteer from 'puppeteer-core';

const URL_BASE = 'https://tomdev920.github.io/tom-chat/';
const OUT = 'shots';
const CHROME = ['/usr/bin/google-chrome', '/usr/bin/google-chrome-stable', '/opt/google/chrome/chrome']
  .find((p) => fs.existsSync(p));

fs.mkdirSync(OUT, { recursive: true });

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

const browser = await puppeteer.launch({
  executablePath: CHROME,
  headless: 'new',
  args: ['--no-sandbox', '--disable-dev-shm-usage', '--hide-scrollbars', '--force-color-profile=srgb'],
});

const page = await browser.newPage();
await page.setViewport({ width: 390, height: 844, deviceScaleFactor: 3, isMobile: true, hasTouch: true });

async function shot(name, query, opts = {}) {
  await page.goto(URL_BASE + (query || ''), { waitUntil: 'networkidle2', timeout: 90000 });
  await sleep(opts.settle ?? 3500);
  if (opts.freeze !== false) {
    await page.evaluate(() => {
      document.querySelectorAll('video').forEach((v) => {
        try { v.pause(); v.currentTime = 0; } catch (e) { /* ignore */ }
      });
    });
    await sleep(600);
  }
  if (opts.offline) {
    await page.evaluate(() => window.dispatchEvent(new Event('offline')));
    await sleep(600);
  }
  await page.screenshot({ path: `${OUT}/page-${name}.png` });
  const meta = await page.evaluate(() => {
    const out = {};
    const v = document.querySelector('#homeSlot video') || document.querySelector('#bandSlot video');
    const img = document.querySelector('#homeSlot img') || document.querySelector('#bandSlot img');
    const el = v || img;
    if (el) {
      const r = el.getBoundingClientRect();
      out.char = { x: r.x, y: r.y, w: r.width, h: r.height, tag: el.tagName };
      const slot = el.parentElement.getBoundingClientRect();
      out.slot = { x: slot.x, y: slot.y, w: slot.width, h: slot.height };
    }
    const off = document.getElementById('screenOff');
    out.offlineVisible = off ? !off.hidden : null;
    out.onLine = navigator.onLine;
    return out;
  });
  console.log(name, JSON.stringify(meta));
  return meta;
}

const metas = {};
metas['home-sleepy'] = await shot('home-sleepy', '?snap=home-sleepy');
metas['home-wave'] = await shot('home-wave', '?snap=home-wave');
metas['chat-sleepy'] = await shot('chat-sleepy', '?snap=chat-sleepy');
metas['chat-wave'] = await shot('chat-wave', '?snap=chat-wave');
metas['offline'] = await shot('offline', '', { offline: true });

fs.writeFileSync(`${OUT}/page-meta.json`, JSON.stringify(metas, null, 2));
await browser.close();
