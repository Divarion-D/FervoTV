'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {chromium} = require('playwright');
const {createServer} = require('./server.cjs');

test('JSON locales: wizard, settings, restart, form focus and active playback', {timeout: 60000}, async t => {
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
  await page.locator('#startup-language:not(:disabled)').waitFor();
  assert.deepEqual(await page.locator('#startup-language option').evaluateAll(nodes => nodes.map(n => [n.value, n.textContent])),
    [['', 'Язык системы'], ['ru', 'Русский'], ['en', 'English']]);
  await page.locator('#playlist-url').fill('https://fixture.test/playlist.m3u');
  await page.locator('#startup-language').focus();
  await page.locator('#startup-language').selectOption('en');
  await page.waitForFunction(() => FervoI18n.selection() === 'en' && !document.getElementById('startup-language').disabled);
  assert.equal(await page.locator('#setup-title').textContent(), 'Add playlist');
  assert.equal(await page.locator('#playlist-url').inputValue(), 'https://fixture.test/playlist.m3u');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'startup-language');
  await page.reload();
  await page.locator('#startup-language:not(:disabled)').waitFor();
  assert.equal(await page.locator('#startup-language').inputValue(), 'en');
  await page.locator('#playlist-url').fill('https://fixture.test/playlist.m3u');
  await page.locator('#import-playlist').click();
  await page.locator('#nav-settings').click();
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
