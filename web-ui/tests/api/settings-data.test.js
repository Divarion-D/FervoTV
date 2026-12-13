'use strict';
const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const {create} = require('../../api/settings.js');
const {chromium} = require('playwright');

const defaults = {theme: 'graphite', shadows: true, cover: false, muted: false, preview: true,
  previewSound: false, rememberLive: true, autoNext: true, guideEmpty: true, autoLogos: true,
  epgDays: 7, epgShift: 0, playlistRefresh: 'ON_START', refreshDays: 3, playerVolume: 100};
const about = {version: '1.0.3', build: 6, debug: true, author: 'Divarion-D', repository: 'https://github.com/Divarion-D/FervoTV'};

test('settings use host state, preserve object identity and only accept confirmed writes', async () => {
  let state = {...defaults}, reject = false, finish;
  const calls = [];
  const settings = create({call(op, args) {
    calls.push({op, args});
    if (op === 'settings.get') return Promise.resolve({values: {...state}, about});
    return new Promise((resolve, fail) => { finish = () => {
      if (reject) fail(new Error('UNAVAILABLE'));
      else { Object.assign(state, args.values); resolve({values: {...state}, about}); }
    }; });
  }});
  const values = settings.values;
  await settings.read();
  assert.equal(values, settings.values);
  const write = settings.write({previewSound: true});
  assert.equal(values.previewSound, false);
  await assert.rejects(settings.write({cover: true}), /BUSY/);
  finish(); await write;
  assert.equal(values.previewSound, true);
  reject = true;
  const failed = settings.write({theme: 'pine'}); finish();
  await assert.rejects(failed);
  assert.equal(values.theme, 'graphite');
  const restarted = create({call: () => Promise.resolve({values: state, about})});
  await restarted.read();
  assert.equal(restarted.values.previewSound, true);
  assert.deepEqual(calls.map(c => c.op), ['settings.get', 'settings.set', 'settings.set']);
});

const root = path.resolve(__dirname, '../..');
let browser;
before(async () => { browser = await chromium.launch({headless: true,
  ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})}); });
after(async () => { if (browser) await browser.close(); });

async function site(t, mode, host = true, options = {}) {
  const context = await browser.newContext({viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  t.after(() => context.close());
  let values = {...defaults}, fail = false, calls = [];
  await context.route('**/*', async route => {
    const url = new URL(route.request().url());
    assert.equal(url.origin, 'http://fervo.test');
    const file = path.resolve(root, '.' + url.pathname);
    assert.ok(file.startsWith(root + path.sep));
    const mime = {'.html': 'text/html', '.js': 'application/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff'};
    await route.fulfill({body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream'});
  });
  await context.exposeBinding('hostCall', (_, op, args) => {
    calls.push({op, args});
    if (op === 'source.state') return {configured: true, cached: true, items: [], selected: null};
    if (op === 'catalog.list' || op === 'catalog.categories') return {items: [], nextOffset: null};
    if (op === 'settings.get') {
      if (options.failRead) throw new Error('UNAVAILABLE');
      return args.document ? {text: '<img src=x onerror=alert(1)>\n# Release 1.0.3'} : {values: {...values}, about};
    }
    if (op === 'settings.set') {
      if (fail) throw new Error('UNAVAILABLE');
      Object.assign(values, args.values);
      return {values: {...values}, about};
    }
    if (op === 'settings.action') return true;
    throw new Error('UNSUPPORTED');
  });
  await context.addInitScript(({host}) => {
    localStorage.setItem('fervo-tv.settings', JSON.stringify({theme: 'plum', shadows: false}));
    localStorage.setItem('fervo-tv.playlist.settings', JSON.stringify({theme: 'pine', muted: true}));
    if (!host) return;
    document.addEventListener('DOMContentLoaded', () => {
      const channel = new MessageChannel();
      channel.port1.onmessage = async event => {
        if (event.data === 'fervo-design-ready-v1') return;
        const request = JSON.parse(event.data), reply = {v: 1, id: request.id};
        try { reply.value = await window.hostCall(request.op, request.args); }
        catch (error) { reply.error = 'UNAVAILABLE'; }
        channel.port1.postMessage(JSON.stringify(reply));
      };
      window.postMessage('fervo-design-v1', '*', [channel.port2]);
    });
  }, {host});
  const page = await context.newPage();
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  t.after(() => assert.deepEqual(errors, []));
  await page.goto('http://fervo.test/index.html?mode=' + mode + (host ? '&host=android' : ''));
  if (!options.failRead) await page.locator('#nav-settings').waitFor();
  return {page, calls, state: () => values, fail: () => { fail = true; }};
}

for (const mode of ['mobile', 'tv']) test(`${mode}: packaged settings persist through reload, dialogs restore focus and source operations stay owned`, async t => {
  const f = await site(t, mode), page = f.page;
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'graphite');
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-playback').click();
  await page.locator('#setting-previewSound').click();
  await page.waitForFunction(() => window.FervoData.settings.values.previewSound === true);
  assert.equal(f.state().previewSound, true);
  assert.equal(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.playlist.settings')).muted), true);
  await page.reload();
  await page.locator('#setting-previewSound').waitFor();
  assert.equal(await page.locator('#setting-previewSound').getAttribute('aria-checked'), 'true');
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-interface').click();
  await page.locator('#setting-theme').click();
  await page.locator('#theme-fjord').click();
  await page.waitForFunction(() => document.documentElement.dataset.theme === 'fjord');
  await page.waitForFunction(() => document.activeElement.id === 'setting-theme');
  f.fail();
  await page.locator('#setting-shadows').click();
  await page.locator('#notice').filter({hasText: 'Не удалось сохранить'}).waitFor();
  assert.equal(await page.locator('#setting-shadows').getAttribute('aria-checked'), 'true');
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-guide').click();
  await page.locator('#setting-epgDays').click();
  await page.keyboard.press('Escape');
  await page.waitForFunction(() => document.activeElement.id === 'setting-epgDays');
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-sources').click();
  await page.locator('#source-add-m3u').waitFor();
  await page.locator('#setting-playlistRefresh').waitFor();
  assert.ok(f.calls.some(c => c.op === 'settings.set' && c.args.values.theme === 'fjord'));
});

test('about uses installed metadata, safely displays packaged documents and routes system actions', async t => {
  const {page, calls} = await site(t, 'mobile');
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-about').click();
  assert.match(await page.locator('#main').innerText(), /1.0.3 \(6\) debug/);
  assert.match(await page.locator('#main').innerText(), /https:\/\/github.com\/Divarion-D\/FervoTV/);
  await page.locator('#settings-changelog').click();
  await page.locator('#overlay pre').waitFor();
  assert.equal(await page.locator('#overlay img').count(), 0);
  await page.keyboard.press('Escape');
  await page.waitForFunction(() => document.activeElement.id === 'settings-changelog');
  await page.locator('#settings-repository').click();
  await page.locator('#settings-classic').click();
  await page.waitForTimeout(50);
  assert.deepEqual(calls.filter(c => c.op === 'settings.action').map(c => c.args.action), ['repository', 'classic']);
});

test('read failure stays on retry form; it never falls back to demo settings', async t => {
  const {page} = await site(t, 'mobile', true, {failRead: true});
  await page.locator('#setup-status').filter({hasText: 'Не удалось прочитать'}).waitFor();
  assert.equal(await page.locator('#nav-settings').count(), 0);
});

test('demo stays local and cancelling native file choice returns to the initiating button', async t => {
  const {page, calls} = await site(t, 'tv', false);
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'plum');
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-sources').click();
  await page.locator('#setting-source-m3u').click();
  await page.locator('#playlist-file').click();
  const picker = page.waitForEvent('filechooser');
  await page.locator('#playlist-browse').click(); await picker;
  await page.evaluate(() => { document.activeElement.blur(); window.fervoFileChoiceDone(); });
  await page.waitForFunction(() => document.activeElement.id === 'playlist-browse');
  assert.deepEqual(calls, []);
});
