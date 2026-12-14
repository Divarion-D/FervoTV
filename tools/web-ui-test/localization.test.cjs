'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {chromium} = require('playwright');
const {createServer} = require('./server.cjs');

test('JSON locales: empty Home, settings, restart, form focus and active playback', {timeout: 60000}, async t => {
  const server = createServer();
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const browser = await chromium.launch({headless: true, ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(async () => {
    await browser.close();
    await new Promise(resolve => {server.closeAllConnections(); server.close(resolve);});
  });
  const context = await browser.newContext({locale: 'ru-RU', viewport: {width: 390, height: 844}});
  const page = await context.newPage();
  page.setDefaultTimeout(8000);
  const origin = 'http://127.0.0.1:' + server.address().port;
  const errors = [], external = [];
  page.on('pageerror', error => errors.push(error.message));
  await page.route('**/*', route => {
    if (route.request().url().startsWith(origin)) return route.continue();
    external.push(route.request().url()); return route.abort();
  });
  await page.goto(origin);
  await page.locator('.screen-home').waitFor();
  assert.match(await page.locator('#main').textContent(), /Настройки → Источники/);
  assert.equal(await page.locator('#startup-language').count(), 0);
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-interface').click();
  await page.locator('#setting-language').click(); await page.locator('#settings-option-2').click();
  await page.waitForFunction(() => FervoI18n.selection() === 'en');
  await page.reload(); await page.locator('#nav-home').click();
  await page.locator('.screen-home').waitFor();
  assert.match(await page.locator('#main').textContent(), /Settings → Sources/);
  await page.locator('#nav-settings').click(); await page.locator('#settings-tab-sources').click();
  await page.locator('#source-add-m3u').click();
  await page.locator('#playlist-name').fill('Fixture');
  await page.locator('#playlist-draft-url').fill('https://fixture.test/playlist.m3u');
  await page.locator('#playlist-save').click();
  await page.waitForFunction(() => !window.fervoSources.isBusy() && FervoData.catalogs.channels.length === 3);
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-interface').click();
  await page.locator('#setting-language').click();
  await page.locator('#settings-option-1').click();
  await page.waitForFunction(() => FervoI18n.selection() === 'ru' && document.getElementById('overlay').hidden);
  assert.equal(await page.evaluate(() => document.activeElement.id), 'setting-language');
  assert.match(await page.locator('#main').textContent(), /Язык интерфейса/);
  await page.reload();
  await page.locator('#nav-settings').waitFor();
  assert.equal(await page.evaluate(() => FervoI18n.selection()), 'ru');
  await page.locator('#nav-search').click();
  await page.locator('#search-input').fill('Тестовый');
  const route = page.url();
  await page.evaluate(() => FervoData.settings.write({language: 'en'}));
  assert.equal(page.url(), route);
  assert.equal(await page.locator('#search-input').inputValue(), 'Тестовый');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'search-input');
  await page.locator('#nav-channels').click();
  await page.locator('#ch-ch-1').click();
  await page.waitForFunction(() => {
    const video = document.querySelector('video[aria-hidden="true"]');
    return video && video.currentTime > 0.1 && video.getVideoPlaybackQuality().totalVideoFrames > 0;
  });
  const before = await page.evaluate(() => {
    window.localizationVideo = document.querySelector('video[aria-hidden="true"]');
    return {ref: FervoData.live.state().ref, generation: FervoData.live.state().generation};
  });
  await page.evaluate(() => FervoData.settings.write({language: 'ru'}));
  await page.locator('#player-label').filter({hasText: 'В эфире'}).waitFor();
  assert.deepEqual(await page.evaluate(() => ({ref: FervoData.live.state().ref, generation: FervoData.live.state().generation})), before);
  assert.equal(await page.evaluate(() => window.localizationVideo === document.querySelector('video[aria-hidden="true"]')), true);
  assert.deepEqual(errors, []);
  assert.deepEqual(external, []);
});

for (const mode of ['mobile', 'tv']) test('review: late bridge applies persisted appearance with the same language (' + mode + ')', {timeout: 30000}, async t => {
  const server = createServer(); await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const browser = await chromium.launch({headless: true, ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(async () => {await browser.close(); await new Promise(resolve => {server.closeAllConnections(); server.close(resolve);});});
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  const origin = 'http://127.0.0.1:' + server.address().port;
  await context.request.get(origin);
  await context.request.post(origin + '/__test/api', {data: {v: 1, id: '1', op: 'settings.set', args: {values: {language: 'ru', theme: 'fjord', shadows: false, cover: true}}}});
  await context.addInitScript(() => {
    if (location.protocol === 'http:') localStorage.setItem('fervo-tv.language', 'ru');
    const send = window.postMessage.bind(window);
    window.postMessage = function (...args) {
      if (args[0] === 'fervo-design-v1') window.attachReviewBridge = () => send(...args);
      else send(...args);
    };
  });
  const page = await context.newPage(); page.setDefaultTimeout(12000);
  const errors = []; page.on('pageerror', e => errors.push(e.message));
  await page.goto(origin + '/?mode=' + mode);
  await page.locator('.screen-home').waitFor(); // The real eight-second startup timeout has elapsed.
  assert.equal(await page.evaluate(() => FervoI18n.selection()), 'ru');
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'graphite');
  const url = page.url();
  await page.evaluate(() => {window.reviewDocument = 88; window.attachReviewBridge();});
  await page.waitForFunction(() => FervoData.settings.values.theme === 'fjord');
  await page.waitForFunction(() => document.documentElement.dataset.theme === 'fjord' &&
    document.documentElement.classList.contains('no-shadows') && document.documentElement.classList.contains('video-cover'));
  assert.equal(page.url(), url);
  assert.equal(await page.evaluate(() => window.reviewDocument), 88);
  assert.equal(await page.locator('script[src="app.js"]').count(), 1);
  assert.deepEqual(errors, []);
});
