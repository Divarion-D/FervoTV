'use strict';

const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../../../web-ui');
const mime = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript',
  '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff' };
let browser;
before(async () => {
  browser = await chromium.launch({ headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? { executablePath: process.env.CHROMIUM_EXECUTABLE } : {}) });
});
after(async () => { if (browser) await browser.close(); });

async function site(t, mode, favorites = {}) {
  const context = await browser.newContext({ viewport: mode === 'mobile' ?
    { width: 360, height: 800 } : { width: 1280, height: 720 }, hasTouch: true,
    locale: 'ru-RU', timezoneId: 'Europe/Moscow', reducedMotion: 'reduce' });
  t.after(() => context.close());
  await context.route('**/*', async route => {
    const url = new URL(route.request().url());
    assert.equal(url.origin, 'http://fervo.test');
    const file = await fs.realpath(path.join(root, decodeURIComponent(url.pathname)));
    assert.ok(file.startsWith(root + path.sep));
    await route.fulfill({ body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream' });
  });
  await context.addInitScript(value => localStorage.setItem('fervo-tv.favorites', JSON.stringify(value)), favorites);
  const page = await context.newPage();
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', error => errors.push(error.name));
  t.after(() => assert.deepEqual(errors, [], 'no page errors'));
  await page.clock.setFixedTime(new Date('2026-12-12T09:00:00Z'));
  await page.goto('http://fervo.test/index.html?mode=' + mode);
  await page.locator('#nav-movies').waitFor();
  return page;
}

async function focused(page, id) {
  await page.waitForFunction(value => document.activeElement.id === value, id);
  const clipped = await page.locator('#' + id).evaluate(node => {
    const r = node.getBoundingClientRect();
    if (r.left < 0 || r.top < 0 || r.right > innerWidth || r.bottom > innerHeight) return 'viewport';
    for (let parent = node.parentElement; parent; parent = parent.parentElement) {
      const style = getComputedStyle(parent);
      const bounds = parent.getBoundingClientRect();
      const left = bounds.left + parent.clientLeft;
      const top = bounds.top + parent.clientTop;
      if ((style.overflowX !== 'visible' && (r.left < left || r.right > left + parent.clientWidth)) ||
          (style.overflowY !== 'visible' && (r.top < top || r.bottom > top + parent.clientHeight))) {
        return { parent: parent.id || parent.className, rect: r.toJSON(),
          clip: { left, top, right: left + parent.clientWidth, bottom: top + parent.clientHeight } };
      }
    }
    return null;
  });
  assert.equal(clipped, null, id + ' is inside viewport and all clipping ancestors: ' + JSON.stringify(clipped));
}

const scroll = page => page.locator('#main').evaluate(node => node.scrollTop);

test('focus visibility rejects clipping inside vertical and horizontal scrollers', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  for (const [id, axis] of [['card-movies-pisma', 'vertical'], ['genre-filter-3', 'horizontal']]) {
    const target = page.locator('#' + id);
    await target.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
    assert.ok(await target.evaluate((node, direction) => {
      node.focus({ preventScroll: true });
      const container = node.closest('[data-scroll]');
      const bounds = container.getBoundingClientRect();
      const before = node.getBoundingClientRect();
      if (direction === 'vertical') container.scrollTop += before.bottom - bounds.bottom - 10;
      else container.scrollLeft += before.right - bounds.right - 10;
      const r = node.getBoundingClientRect();
      return r.left >= 0 && r.top >= 0 && r.right <= innerWidth && r.bottom <= innerHeight &&
        (direction === 'vertical' ? r.bottom > bounds.bottom : r.right > bounds.right);
    }, axis), 'target is inside viewport but clipped by its scroller');
    await assert.rejects(() => focused(page, id), { code: 'ERR_ASSERTION' });
    await target.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
    await focused(page, id);
  }
});

test('touch: menu → scrolled movie card → Back restores focus and scroll', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  const card = page.locator('#card-movies-pisma');
  await card.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
  const beforeScroll = await scroll(page);
  assert.ok(beforeScroll > 0, 'exercise a scrolled catalog');
  await card.tap();
  await page.locator('#detail-back').tap();
  await focused(page, 'card-movies-pisma');
  assert.equal(await scroll(page), beforeScroll);
});

test('D-pad: rail → movies → card → Escape, host Back and browser history', async t => {
  const page = await site(t, 'tv');
  await focused(page, 'home-watch');
  for (const key of ['ArrowLeft', 'ArrowDown', 'ArrowDown', 'ArrowDown']) await page.keyboard.press(key);
  await focused(page, 'nav-movies');
  await page.keyboard.press('Enter');
  await focused(page, 'card-movies-pesok');
  await page.keyboard.press('ArrowRight');
  await focused(page, 'card-movies-neon');
  const beforeScroll = await scroll(page);
  for (const back of ['Escape', 'host', 'browser', 461, 10009]) {
    await page.keyboard.press('Enter');
    await focused(page, 'detail-play');
    if (back === 'host') assert.equal(await page.evaluate(() => window.fervoBack()), true);
    else if (back === 'browser') await page.goBack();
    else if (typeof back === 'number') await page.evaluate(keyCode => {
      document.dispatchEvent(new KeyboardEvent('keydown', { keyCode, bubbles: true, cancelable: true }));
    }, back);
    else await page.keyboard.press(back);
    await focused(page, 'card-movies-neon');
    assert.equal(await scroll(page), beforeScroll);
  }
  await page.keyboard.press('ArrowLeft');
  await page.keyboard.press('ArrowLeft');
  await focused(page, 'nav-movies');
  await page.keyboard.press('Escape');
  assert.ok(await page.locator('.screen-catalog').isVisible(), 'Back closes rail before leaving page');
  await focused(page, 'card-movies-pesok');
});

test('dialog: D-pad stays in overlay, Back restores initiating control', async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-interface').tap();
  await page.locator('#setting-theme').tap();
  await focused(page, 'theme-graphite');
  await page.keyboard.press('ArrowDown');
  await focused(page, 'theme-fjord');
  await page.keyboard.press('Escape');
  await focused(page, 'setting-theme');
  assert.equal(await page.locator('#overlay').isHidden(), true);
});

test('mobile: remove favorite directly in list keeps remaining film focused', async t => {
  const page = await site(t, 'mobile', { 'movies:pesok': true, 'movies:neon': true });
  await page.locator('#nav-favorites').tap();
  const remove = page.locator('#result-favorite-movies-neon');
  await remove.tap();
  await page.locator('#result-movies-neon').waitFor({ state: 'detached' });
  await focused(page, 'result-movies-pesok');
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.favorites'))),
    { 'movies:pesok': true });
});

for (const mode of ['mobile', 'tv']) {
  test(mode + ': remove selected favorite and final entry, keep usable focus', async t => {
    const page = await site(t, mode, { 'movies:pesok': true, 'movies:neon': true });
    await page.locator('#nav-favorites').tap();
    const remove = page.locator('#result-favorite-movies-neon');
    if (mode === 'mobile') {
      await page.locator('#result-movies-neon').tap();
      await page.locator('#detail-favorite').tap();
      await page.locator('#detail-back').tap();
    }
    else { await remove.focus(); await page.keyboard.press('Enter'); }
    await page.locator('#result-movies-neon').waitFor({ state: 'detached' });
    await focused(page, 'result-movies-pesok');
    if (mode === 'mobile') {
      const bounds = await page.locator('#result-movies-pesok').boundingBox();
      await page.touchscreen.tap(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
      await page.waitForFunction(() => document.getElementById('detail-favorite')?.getAttribute('data-id') === 'pesok');
      await page.locator('#detail-back').tap();
      await focused(page, 'result-movies-pesok');
    }
    const last = page.locator('#result-favorite-movies-pesok');
    if (mode === 'mobile') await last.tap();
    else { await last.focus(); await page.keyboard.press('Enter'); }
    await page.locator('#result-movies-pesok').waitFor({ state: 'detached' });
    await focused(page, 'nav-favorites');
    assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.favorites'))), {});
  });

  test(mode + ': Back after removing the initiating favorite has a visible fallback', async t => {
    const favorites = {};
    for (const id of ['gran', 'kadr', 'radius', 'ritm', 'meri', 'orbita', 'polunoch', 'tikho']) favorites['channels:' + id] = true;
    for (const id of ['pesok', 'neon', 'bereg', 'pisma']) favorites['movies:' + id] = true;
    const page = await site(t, mode, favorites);
    await page.locator('#nav-favorites').tap();
    await page.locator('#result-movies-pisma').tap();
    await page.locator('#detail-favorite').tap();
    await page.waitForFunction(() => document.getElementById('detail-favorite').getAttribute('aria-pressed') === 'false');
    await page.locator('#detail-back').tap();
    await page.locator('.screen-results').waitFor();
    await focused(page, 'result-channels-gran');
    assert.equal(await page.locator('#result-movies-pisma').count(), 0);
  });
}
