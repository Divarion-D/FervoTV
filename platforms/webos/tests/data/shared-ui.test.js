const {test} = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs/promises');
const {chromium} = require('../../tools/node_modules/playwright');
const app = path.resolve(__dirname, '../../build/app');

test('packaged startup imports real sources and shares episode history with the existing UI', {timeout: 30000}, async t => {
  const browser = await chromium.launch({headless: true, executablePath: process.env.CHROMIUM_EXECUTABLE});
  t.after(() => browser.close());
  const page = await browser.newPage({viewport: {width: 1280, height: 720}});
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  await page.route('http://fervo.test/**', async route => {
    const file = path.resolve(app, '.' + new URL(route.request().url()).pathname);
    assert.ok(file.startsWith(app + path.sep));
    await route.fulfill({body: await fs.readFile(file), contentType: ({'.html': 'text/html', '.js': 'application/javascript',
      '.css': 'text/css', '.svg': 'image/svg+xml', '.woff': 'font/woff'})[path.extname(file)] || 'application/octet-stream'});
  });
  await page.route('http://provider.test/**', route => {
    const action = new URL(route.request().url()).searchParams.get('action');
    const rows = {get_live_streams: [{stream_id: 1, name: 'Real channel'}],
      get_vod_streams: [{stream_id: 2, name: 'Completed film'}], get_series: [{series_id: 3, name: 'Real series'}],
      get_series_info: {episodes: {1: [{id: 4, title: 'Real episode', episode_num: 1, container_extension: 'mp4'}]}}};
    return route.fulfill({contentType: 'application/json', headers: {'Access-Control-Allow-Origin': '*'}, body: JSON.stringify(rows[action])});
  });
  await page.goto('http://fervo.test/index.html?mode=tv&host=android');
  await page.locator('.screen-home').waitFor();
  assert.equal(await page.locator('#setup, #startup-language').count(), 0);
  await page.locator('#nav-settings').click(); await page.locator('#settings-tab-sources').click();
  await page.locator('#source-add-xtream').click();
  await page.locator('#playlist-name').fill('Fixture');
  await page.locator('#playlist-draft-url').fill('http://provider.test');
  await page.locator('#source-username').fill('synthetic');
  await page.locator('#source-password').fill('synthetic');
  await page.locator('#playlist-save').click();
  await page.waitForFunction(() => !window.fervoSources.isBusy() && FervoData.catalogs.channels.length === 1);
  await page.locator('#nav-home').click();
  const result = await page.evaluate(async () => {
    const api = FervoData.api;
    const film = (await api.call('catalog.list', {kind: 'movie'})).items[0];
    const series = (await api.call('catalog.list', {kind: 'series'})).items[0];
    const episode = (await api.call('catalog.episodes', {ref: series.ref})).items[0];
    await api.call('position.set', {ref: film.ref, positionMs: 120000, durationMs: 120000});
    await api.call('position.set', {ref: episode.ref, positionMs: 15000, durationMs: 120000});
    const unfinished = await api.call('history.list', {unfinished: true});
    const history = await api.call('history.list');
    return {unfinished, history, episode};
  });
  assert.equal(result.unfinished.items.length, 1);
  const resumed = result.unfinished.items[0];
  assert.equal(resumed.kind, 'series');
  assert.equal(resumed.title, 'Real series');
  assert.equal(resumed.playback.kind, 'episode');
  assert.equal(resumed.playback.ref, result.episode.ref);
  assert.equal(resumed.playback.progress.positionMs, 15000);
  assert.equal(typeof resumed.watchedAt, 'number');
  assert.equal(result.history.items.length, 2);
  await page.locator('#home-refresh').click();
  const entry = page.locator('[id^="continue-series-"][data-action="episode"]');
  await entry.waitFor();
  assert.equal(await entry.count(), 1);
  assert.equal(await entry.getAttribute('data-action'), 'episode');
  assert.match(await entry.innerText(), /Real series/);
  assert.match(await entry.innerText(), /Real episode/);
  assert.equal(await page.locator('[id^="continue-movies-"]').count(), 0);
  await page.locator('#nav-channels').click();
  assert.match(await page.locator('.channel-name').innerText(), /Real channel/);
  assert.deepEqual(errors, []);
});
