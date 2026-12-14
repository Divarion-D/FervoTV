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
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  t.after(() => context.close());
  let values = options.webos ? {theme: 'graphite', shadows: true, cover: false, muted: false} : {...defaults, ...options.values};
  let fail = false, calls = [], release, memory = {...options.memory};
  const snapshot = () => options.webos ? {values: {...values}, writable: ['theme', 'shadows', 'cover', 'muted']} : {values: {...values}, about, ...(options.memory ? {playerMemory: {...memory}} : {})};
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
    if (op === 'source.state') return options.sourceState || {configured: true, cached: true, items: [], selected: null};
    if (op === 'source.update' && options.sourceUpdate) return options.sourceUpdate(args);
    if (op === 'catalog.list' || op === 'catalog.categories') return {items: op === 'catalog.list' ? options.channels || [] : [], nextOffset: null};
    if (op === 'epg.window') return options.epg ? options.epg(args) : [];
    if (op === 'player.open' || op === 'player.present' || op === 'player.state') return {ref: 'one', generation: 1, positionMs: 0, durationMs: 0};
    if (op === 'player.close') return {ref: null, generation: 1};
    if (op === 'settings.get') {
      if (options.failRead) throw new Error('UNAVAILABLE');
      return args.document ? {text: '<img src=x onerror=alert(1)>\n# Release 1.0.3'} : snapshot();
    }
    if (op === 'settings.set') {
      const finish = () => {
        if (fail) throw new Error('UNAVAILABLE');
        Object.assign(values, args.values);
        return snapshot();
      };
      return options.holdWrites ? new Promise((resolve, reject) => { release = () => {
        try { resolve(finish()); } catch (e) { reject(e); }
      }; }) : finish();
    }
    if (op === 'settings.action') {
      if (!options.memory || !Object.hasOwn(memory, args.action)) return true;
      assert.equal(args.confirmed, true);
      const finish = () => { if (fail) throw new Error('UNAVAILABLE'); memory[args.action] = 0; return snapshot(); };
      return options.holdWrites ? new Promise((resolve, reject) => { release = () => {
        try { resolve(finish()); } catch (e) { reject(e); }
      }; }) : finish();
    }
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
  if (options.clock) await page.clock.install({time: new Date('2026-12-13T12:00:00Z')});
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  t.after(() => assert.deepEqual(errors, []));
  await page.goto('http://fervo.test/index.html?mode=' + mode + (host ? '&host=android' : ''));
  if (!options.failRead) await page.locator('#nav-settings').waitFor();
  return {page, calls, state: () => values, fail: () => { fail = true; }, release: async () => {
    const deadline = Date.now() + 5000;
    while (!release && Date.now() < deadline) await new Promise(resolve => setTimeout(resolve, 10));
    assert.ok(release, 'Expected a pending host write');
    const finish = release; release = null; finish();
  }};
}

const channels = ['one', 'two'].map((ref, i) => ({ref, sourceId: 's', title: 'Channel ' + ref, number: i + 1}));

test('TV resize cannot start a disabled preview; full playback still opens', async t => {
  const {page, calls} = await site(t, 'tv', true, {channels, values: {preview: false}});
  await page.locator('#nav-channels').click();
  await page.locator('#ch-one').focus();
  await page.setViewportSize({width: 1440, height: 900});
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
  assert.equal(calls.filter(c => c.op === 'player.open').length, 0);
  await page.locator('#preview-play').click();
  await page.waitForFunction(() => document.documentElement.classList.contains('native-full'));
  await page.waitForTimeout(100);
  assert.equal(calls.filter(c => c.op === 'player.open').length, 1);
});

for (const failed of [false, true]) test(`pending write disables all setting inputs and restores them on ${failed ? 'failure' : 'success'}`, async t => {
  const f = await site(t, 'mobile', true, {holdWrites: true});
  await f.page.locator('#nav-settings').click();
  await f.page.locator('#settings-tab-playback').click();
  await f.page.locator('#setting-previewSound').click();
  await f.page.waitForFunction(() => document.querySelector('#setting-preview').disabled);
  for (const id of ['setting-preview', 'setting-cover', 'setting-previewSound', 'setting-playerVolume']) {
    assert.equal(await f.page.locator('#' + id).isDisabled(), true);
  }
  assert.equal(await f.page.locator('#main').getAttribute('aria-busy'), 'true');
  if (failed) f.fail();
  await f.release();
  await f.page.waitForFunction(() => !document.querySelector('#setting-previewSound').disabled);
  assert.equal(await f.page.locator('#setting-previewSound').getAttribute('aria-checked'), String(!failed));
  await f.page.waitForFunction(() => document.activeElement.id === 'setting-previewSound');
});

test('webOS writable subset without about renders safely and keeps unsupported actions absent', async t => {
  const {page, calls} = await site(t, 'tv', true, {webos: true});
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-playback').click();
  assert.equal(await page.locator('#setting-playerVolume, #setting-preview').count(), 0);
  await page.locator('#setting-cover').click();
  await page.waitForFunction(() => window.FervoData.settings.values.cover === true);
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-interface').click();
  await page.locator('#setting-theme').click();
  await page.locator('#theme-fjord').click();
  await page.waitForFunction(() => document.documentElement.dataset.theme === 'fjord');
  await page.reload();
  await page.locator('#setting-theme').waitFor();
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'fjord');
  await page.locator('#settings-home').click();
  await page.locator('#settings-tab-about').click();
  assert.match(await page.locator('#main').innerText(), /Fervo TV/);
  assert.equal(await page.locator('[data-action="settings-action"]').count(), 0);
  assert.equal(calls.filter(c => c.op === 'settings.action').length, 0);
});

test('mobile empty guide keeps polling source channels and displays newly available EPG', async t => {
  let available = false;
  const {page, calls} = await site(t, 'mobile', true, {clock: true, channels: [channels[0]], values: {guideEmpty: false},
    epg: args => available ? [{fromMs: args.fromMs, toMs: args.toMs, title: 'New schedule', description: ''}] : []});
  await page.locator('#nav-guide').click();
  await page.locator('#main').getByText('Нет каналов', {exact: true}).waitFor();
  const requests = calls.filter(c => c.op === 'epg.window').length;
  available = true;
  await page.clock.fastForward(61000);
  await page.locator('#agenda').getByText('New schedule', {exact: true}).waitFor();
  assert.ok(calls.filter(c => c.op === 'epg.window').length > requests);
  assert.match(await page.locator('#epg-channel').textContent(), /one/);
});

test('pending channel picker drops an empty channel immediately and never selects a replacement for a stale choice', {timeout: 30000}, async t => {
  const pending = new Map();
  let ready;
  const loaded = new Promise(resolve => { ready = resolve; });
  const {page} = await site(t, 'mobile', true, {channels, values: {guideEmpty: false}, epg: args => new Promise(resolve => {
    if (!pending.has(args.ref)) pending.set(args.ref, []);
    pending.get(args.ref).push({args, resolve});
    if (pending.size === 2) ready();
  })});
  await page.locator('#nav-guide').click();
  await page.locator('#epg-channel').click();
  await loaded;
  await page.locator('#guide-option-one').focus();
  await page.evaluate(() => { window.staleGuideOption = document.getElementById('guide-option-one'); });
  pending.get('one').forEach(reply => reply.resolve([]));
  await page.waitForFunction(() => !document.getElementById('guide-option-one'));
  await page.waitForFunction(() => document.activeElement.id === 'guide-option-two');
  await page.evaluate(() => window.staleGuideOption.click());
  assert.equal(await page.locator('#overlay').isVisible(), true);
  pending.get('two').forEach(reply => reply.resolve([{fromMs: reply.args.fromMs, toMs: reply.args.toMs, title: 'For two', description: ''}]));
  await page.locator('#guide-option-two').click();
  await page.locator('#agenda').getByText('For two', {exact: true}).waitFor();
  assert.match(await page.locator('#epg-channel').textContent(), /two/);
});

for (const mode of ['mobile', 'tv']) test(`${mode}: empty guide route survives opening the calendar and reloading`, async t => {
  const {page} = await site(t, mode, true, {channels: [channels[0]], values: {guideEmpty: false}});
  await page.locator('#nav-guide').click();
  await page.locator('#main').getByText('Нет каналов', {exact: true}).waitFor();
  await page.locator('#epg-date').click();
  await page.locator('#day-option-0').waitFor();
  await page.reload();
  await page.locator('.screen-guide #epg-date').waitFor();
  await page.locator('#main').getByText('Нет каналов', {exact: true}).waitFor();
});

test('100 sequential empty TV responses remove rows without recreating survivors and preserve cell navigation', {timeout: 30000}, async t => {
  const many = Array.from({length: 100}, (_, i) => ({ref: 'c' + i, sourceId: 's', title: 'Channel ' + i, number: i + 1}));
  const pending = new Map();
  let ready;
  const loaded = new Promise(resolve => { ready = resolve; });
  const {page} = await site(t, 'tv', true, {channels: many, values: {guideEmpty: false}, epg: args => new Promise(resolve => {
    if (!pending.has(args.ref)) pending.set(args.ref, []);
    pending.get(args.ref).push(resolve);
    if (pending.size === 100) ready();
  })});
  await page.locator('#nav-guide').click();
  await loaded;
  assert.equal(await page.locator('.guide-row').count(), 100);
  await page.evaluate(() => {
    window.lastGuideRow = document.getElementById('guide-row-c99');
    window.lastGuideCell = window.lastGuideRow.querySelector('.guide-cell');
    window.lastGuideCell.focus();
    window.addedGuideRows = 0;
    window.guideMutations = new MutationObserver(records => records.forEach(record => record.addedNodes.forEach(node => {
      if (node.nodeType !== 1) return;
      window.addedGuideRows += (node.matches('.guide-row') ? 1 : 0) + node.querySelectorAll('.guide-row').length;
    })));
    window.guideMutations.observe(document.getElementById('main'), {childList: true, subtree: true});
  });
  pending.get('c0').forEach(resolve => resolve([]));
  await page.waitForFunction(() => document.querySelectorAll('.guide-row').length === 99);
  assert.equal(await page.evaluate(() => window.lastGuideRow === document.getElementById('guide-row-c99') &&
    document.activeElement === window.lastGuideCell), true);
  await page.keyboard.press('ArrowUp');
  assert.equal(await page.evaluate(() => document.activeElement.closest('.guide-row').id), 'guide-row-c98');
  for (let i = 1; i < 100; i++) {
    pending.get('c' + i).forEach(resolve => resolve([]));
    await page.waitForFunction(count => document.querySelectorAll('.guide-row').length === count, 99 - i);
  }
  await page.locator('#main').getByText('Нет каналов', {exact: true}).waitFor();
  assert.equal(await page.evaluate(() => window.addedGuideRows), 0);
  assert.equal(await page.evaluate(() => document.activeElement.id), 'epg-now');
});

for (const mode of ['tv', 'mobile']) test(`${mode}: guide hides only confirmed empty channels and uses epgDays for arrows and calendar`, async t => {
  const replies = [];
  let delayed = true;
  const {page} = await site(t, mode, true, {channels, values: {guideEmpty: false, epgDays: 14}, epg: args => {
    const rows = args.ref === 'two' ? [{fromMs: args.fromMs, toMs: args.toMs, title: 'Programme', description: ''}] : [];
    return delayed ? new Promise(resolve => replies.push(() => resolve(rows))) : rows;
  }});
  await page.locator('#nav-guide').click();
  if (mode === 'tv') assert.equal(await page.locator('.guide-channel-label').count(), 2);
  delayed = false;
  replies.splice(0).forEach(finish => finish());
  if (mode === 'tv') {
    await page.waitForFunction(() => document.querySelectorAll('.guide-channel-label').length === 1);
    assert.equal(await page.locator('#guide-channel-one').count(), 0);
  } else {
    await page.waitForFunction(() => document.querySelector('#epg-channel').textContent.includes('two'));
    await page.locator('#epg-channel').click();
    assert.equal(await page.locator('#guide-option-one').count(), 0);
    await page.keyboard.press('Escape');
  }
  await page.locator('#epg-date').click();
  assert.equal(await page.locator('#day-option--1').count(), 1);
  assert.equal(await page.locator('#day-option-13').count(), 1);
  assert.equal(await page.locator('#day-option--2, #day-option-14').count(), 0);
  await page.locator('#day-option-13').click();
  await page.waitForFunction(() => document.querySelector('#epg-next').disabled);
  await page.locator('#epg-date').click();
  await page.locator('#day-option--1').click();
  await page.waitForFunction(() => document.querySelector('#epg-prev').disabled);
});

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
  await page.locator('#settings-save-file').click();
  await page.locator('#settings-load-file').click();
  await page.waitForTimeout(50);
  assert.deepEqual(calls.filter(c => c.op === 'settings.action').map(c => c.args.action), ['repository', 'save-file', 'load-file']);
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


for (const mode of ['mobile', 'tv']) test(`${mode}: F79 player memory reset confirms, blocks duplicates and preserves failed counts`, async t => {
  const f = await site(t, mode, true, {memory: {'reset-engine': 3, 'reset-live-format': 2}, holdWrites: true});
  const page = f.page;
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-playback').click();
  assert.notEqual(await page.locator('#settings-reset-live-format').getAttribute('aria-label'), await page.locator('#settings-reset-engine').getAttribute('aria-label'));
  await page.locator('#settings-reset-live-format').click();
  await page.locator('#settings-reset-cancel').click();
  assert.equal(f.calls.filter(c => c.op === 'settings.action').length, 0);
  await page.locator('#settings-reset-live-format').click();
  await page.locator('#settings-reset-confirm').click();
  await page.waitForFunction(() => document.getElementById('settings-reset-confirm').disabled);
  assert.deepEqual(f.calls.filter(c => c.op === 'settings.action').map(c => c.args), [{action: 'reset-live-format', confirmed: true}]);
  await f.release();
  await page.locator('#settings-reset-confirm').waitFor({state: 'detached'});
  assert.equal(await page.evaluate(() => document.activeElement.id), 'settings-reset-live-format');
  assert.match(await page.locator('#settings-reset-live-format').locator('..').textContent(), /0/);
  f.fail();
  await page.locator('#settings-reset-engine').click();
  await page.locator('#settings-reset-confirm').click();
  await page.waitForFunction(() => document.getElementById('settings-reset-confirm').disabled);
  await f.release();
  await page.waitForFunction(() => !document.getElementById('settings-reset-confirm').disabled);
  await page.locator('#settings-reset-cancel').click();
  assert.match(await page.locator('#settings-reset-engine').locator('..').textContent(), /3/);
  await page.reload();
  await page.locator('#settings-reset-engine').waitFor();
  assert.match(await page.locator('#settings-reset-engine').locator('..').textContent(), /3/);
});

for (const mode of ['mobile', 'tv']) test(`${mode}: F79 source HLS and header options edit without connection disclosure`, async t => {
  const entry = {sourceId: 's', title: 'Synthetic', label: 'S', type: 'XTREAM', hls: true};
  const f = await site(t, mode, true, {sourceState: {configured: true, cached: true, editableOptions: true, items: [entry], selected: 's'},
    sourceUpdate: args => { if (args.options) Object.assign(entry, {hls: args.options.hls}); return {sourceId: 's'}; }});
  const page = f.page;
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-sources').click();
  await page.locator('#source-edit-s').click();
  assert.equal(await page.locator('#playlist-url').inputValue(), '');
  assert.equal(await page.locator('#source-password').inputValue(), '');
  assert.equal(await page.locator('#source-hls').isChecked(), true);
  await page.locator('#source-hls').uncheck();
  await page.locator('#source-userAgent').fill('Synthetic-Agent');
  await page.locator('#source-clearReferer').check();
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-s').waitFor();
  assert.deepEqual(f.calls.filter(c => c.op === 'source.update').map(c => c.args), [{sourceId: 's', options: {userAgent: 'Synthetic-Agent', referer: '', hls: false}}]);
  await page.locator('#source-edit-s').click();
  assert.equal(await page.locator('#source-hls').isChecked(), false);
  await page.locator('#source-clearUserAgent').check();
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-s').waitFor();
  assert.deepEqual(f.calls.filter(c => c.op === 'source.update')[1].args, {sourceId: 's', options: {userAgent: '', hls: false}});
});
