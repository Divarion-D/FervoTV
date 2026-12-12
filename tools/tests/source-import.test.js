'use strict';
const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const {chromium} = require('playwright');
const root = path.resolve(__dirname, '../../web-ui');
let browser;
before(async () => { browser = await chromium.launch({headless: true,
  ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})}); });
after(async () => { if (browser) await browser.close(); });

// Native persistence is represented by the same fixture across document restarts.
function registry() {
  const entries = [], requests = [];
  let selected = null, primaryId = null, failed = false;
  return {entries, requests, loading: false, dropAddReply: false, failNext() { failed = true; },
    reply({op, args}) {
      requests.push({op, args});
      const entry = entries.find(e => e.sourceId === args.sourceId);
      if (op === 'source.state') return {configured: !!entries.length, cached: entries.some(e => e.savedAt),
        pending: entries.some(e => e.pending), pendingSourceId: entries.find(e => e.pending)?.sourceId || null,
        loading: this.loading, items: entries, selected, primaryId};
      if (op === 'catalog.channels') return entries.filter(e => !selected || e.sourceId === selected).filter(e => e.savedAt)
        .map(e => ({id: 'channel-' + e.sourceId, title: e.title, number: 1, category: 'News', favorite: false}));
      if (op === 'source.add') {
        const e = {sourceId: 'source-' + entries.length, title: args.title || 'M3U', label: args.label || 'TV',
          type: args.connection?.type || args.type, channels: 1, movies: null, series: null, savedAt: null, pending: true};
        entries.push(e); primaryId ||= e.sourceId;
        if (failed) { failed = false; throw Error('UNAVAILABLE'); }
        e.pending = false; e.savedAt = 123456789;
      } else if (op === 'source.retry' || op === 'source.refresh') {
        for (const e of entry ? [entry] : entries) { e.pending = false; e.savedAt = 123456790; }
      } else if (op === 'source.update') { entry.title = args.title; entry.label = args.label; }
      else if (op === 'source.select') selected = args.sourceId;
      else if (op === 'source.primary') primaryId = args.sourceId;
      else if (op === 'source.remove') { assert.equal(args.confirmed, true); entries.splice(entries.indexOf(entry), 1); }
      else if (op === 'source.check') return {active: true, trial: null, expiresAtEpochSeconds: null, activeConnections: 1, maxConnections: 2};
      else assert.fail('Unexpected operation: ' + op);
      return true;
    }};
}
async function site(t, fixture = registry()) {
  const context = await browser.newContext({viewport: {width: 1280, height: 900}});
  t.after(() => context.close());
  await context.route('http://fervo.test/**', async route => {
    const filename = path.resolve(root, '.' + new URL(route.request().url()).pathname);
    assert.ok(filename.startsWith(root + path.sep));
    await route.fulfill({body: await fs.readFile(filename), contentType:
      ({'.html': 'text/html', '.css': 'text/css', '.js': 'application/javascript', '.svg': 'image/svg+xml'})[path.extname(filename)] || 'application/octet-stream'});
  });
  await context.exposeBinding('nativeRequest', async (_, request) => {
    try {
      const value = fixture.reply(request);
      if (request.op === 'source.add' && fixture.dropAddReply) return new Promise(() => {});
      return {value};
    } catch (_) { return {error: 'UNAVAILABLE'}; }
  });
  await context.addInitScript(() => {
    addEventListener('DOMContentLoaded', () => {
      const ports = new MessageChannel();
      ports.port1.onmessage = async event => {
        if (event.data === 'fervo-design-ready-v1') return;
        const request = JSON.parse(event.data), reply = await window.nativeRequest(request);
        ports.port1.postMessage(JSON.stringify({v: 1, id: request.id, ...reply}));
      };
      window.postMessage('fervo-design-v1', '*', [ports.port2]);
    });
  });
  const page = await context.newPage();
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  t.after(() => assert.deepEqual(errors, []));
  await page.goto('http://fervo.test/index.html?host=android&mode=mobile');
  return {page, fixture};
}
async function settings(page) {
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-sources').click();
}
async function startup(page) {
  await page.locator('#playlist-url').fill('https://fixture.invalid/SENTINEL.m3u');
  await page.locator('#import-playlist').click();
}

test('empty profile: failed import retries without another address and restores cached start', async t => {
  const {page, fixture} = await site(t);
  await page.locator('#import-playlist:not([disabled])').waitFor();
  fixture.failNext();
  await startup(page);
  await page.getByRole('button', {name: 'Повторить загрузку', exact: true}).waitFor();
  await page.locator('#playlist-url').fill('');
  await page.locator('#import-playlist').click();
  await page.locator('#nav-settings').waitFor();
  assert.equal(fixture.requests.filter(r => r.op === 'source.add').length, 1);
  assert.equal(fixture.requests.filter(r => r.op === 'source.retry').length, 1);
  await page.reload();
  await page.locator('#nav-settings').waitFor();
  assert.equal(await page.locator('#setup').isVisible(), false);
  assert.equal(fixture.requests.filter(r => r.op === 'source.add').length, 1);
});

test('existing source rows: add Xtream, check account, edit one and restart without losing the other', async t => {
  const {page, fixture} = await site(t);
  await startup(page);
  await settings(page);
  await page.locator('#source-add-xtream').click();
  await page.locator('#playlist-name').fill('Second provider');
  await page.locator('#playlist-draft-url').fill('https://fixture.invalid');
  await page.locator('#source-username').fill('SENTINEL-user');
  await page.locator('#source-password').fill('SENTINEL-password');
  await page.locator('#playlist-save').click();
  await page.locator('#source-check-source-1').click();
  await page.getByText(/Подключения: 1\/2/).waitFor();
  await page.locator('#source-select-source-1').click();
  await page.getByRole('button', {name: 'Выбран', exact: true}).waitFor();
  await page.locator('#source-primary-source-1').click();
  await page.locator('#source-primary-source-1').waitFor({state: 'detached'});
  await page.locator('#source-edit-source-0').click();
  await page.locator('#playlist-name').fill('Renamed first');
  await page.locator('#playlist-draft-url').fill('https://fixture.invalid/updated.m3u');
  await page.locator('#playlist-save').click();
  await page.getByText('Renamed first · TV', {exact: true}).waitFor();
  await page.reload();
  await page.locator('#source-edit-source-0').waitFor();
  assert.equal(fixture.entries.length, 2);
  assert.equal(fixture.entries[1].title, 'Second provider');
  assert.equal(await page.getByRole('button', {name: 'Выбран', exact: true}).count(), 1);
  const storage = await page.evaluate(() => JSON.stringify(localStorage) + JSON.stringify(sessionStorage) + JSON.stringify(history.state));
  assert.doesNotMatch(storage, /SENTINEL|updated\.m3u/);
  await page.locator('#source-remove-source-0').click();
  await page.locator('#source-cancel-remove').click();
  assert.equal(fixture.entries.length, 2);
  await page.locator('#source-remove-source-0').click();
  await page.locator('#source-confirm-remove').click();
  await page.locator('#source-edit-source-0').waitFor({state: 'detached'});
  assert.equal(fixture.entries.length, 1);
  assert.equal(fixture.entries[0].title, 'Second provider');
});

test('cache opens when another source needs retry; demo never invokes source mutations', async t => {
  const fixture = registry();
  fixture.reply({op: 'source.add', args: {type: 'M3U', name: 'Cached'}});
  fixture.failNext();
  assert.throws(() => fixture.reply({op: 'source.add', args: {type: 'M3U', name: 'Pending'}}));
  const {page} = await site(t, fixture);
  await settings(page);
  await page.getByRole('button', {name: 'Повторить импорт', exact: true}).waitFor();
  assert.equal(await page.locator('#setup').isVisible(), false);
  const other = await site(t);
  await other.page.locator('#demo-mode').click();
  await settings(other.page);
  await other.page.locator('#setting-source-m3u').click();
  await other.page.locator('#playlist-name').fill('Demo only');
  await other.page.locator('#playlist-draft-url').fill('https://fixture.invalid/demo.m3u');
  await other.page.locator('#playlist-save').click();
  assert.equal(other.fixture.requests.filter(r => r.op !== 'source.state').length, 0);
});


test('lost import response polls loading and cannot queue a duplicate import', async t => {
  const {page, fixture} = await site(t);
  await page.locator('#import-playlist:not([disabled])').waitFor();
  await page.clock.install();
  fixture.dropAddReply = fixture.loading = true;
  await startup(page);
  await page.waitForFunction(() => document.getElementById('import-playlist').disabled);
  await page.clock.fastForward(120001);
  await page.getByText('Загрузка плейлиста продолжается…', {exact: true}).waitFor();
  assert.equal(await page.locator('#import-playlist').isDisabled(), true);
  await page.locator('#playlist-form').evaluate(form => form.requestSubmit());
  assert.equal(fixture.requests.filter(r => r.op === 'source.add').length, 1);
  fixture.loading = false;
  await page.clock.fastForward(1001);
  await page.locator('#nav-settings').waitFor();
  assert.equal(fixture.requests.filter(r => r.op === 'source.add').length, 1);
});
