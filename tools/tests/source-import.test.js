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
  return {entries, requests, loading: false, dropAddReply: false, redact: null, catalogFailures: 0, stateFailures: 0, failNext() { failed = true; },
    reply({op, args}) {
      requests.push({op, args});
      const entry = entries.find(e => e.sourceId === args.sourceId);
      if (op === 'source.state' && this.stateFailures > 0) { this.stateFailures--; throw Error('UNAVAILABLE'); }
      if (op === 'source.state') return {configured: !!entries.length, cached: entries.some(e => e.savedAt),
        pending: entries.some(e => e.pending), pendingSourceId: entries.find(e => e.pending)?.sourceId || null,
        loading: this.loading, items: entries.map(e => ({...e,
          title: this.redact ? e.title.replaceAll(this.redact, '[private]') : e.title,
          label: this.redact ? e.label.replaceAll(this.redact, '[private]') : e.label})), selected, primaryId};
      if (op === 'settings.get') return {values: {}, writable: []};
      if (op === 'history.list') return {items: [], nextOffset: null};
      if (op === 'player.close') return {ref: null, generation: 0};
      if (op === 'catalog.categories') return {items: args.kind === 'live' ? [{ref: 'category-' + selected, title: 'News'}] : [], nextOffset: null};
      if (op === this.failLive) { this.failLive = null; throw Error('UNAVAILABLE'); }
      if (op === 'catalog.list' || op === 'favorite.list') {
        if (args.kind && args.kind !== 'live') return {items: [], nextOffset: null};
        if (this.catalogFailures > 0) { this.catalogFailures--; throw Error('UNAVAILABLE'); }
        assert.ok(!args.categoryRef || args.categoryRef === 'category-' + selected, 'category must belong to selected source');
        return {items: entries.filter(e => !selected || e.sourceId === selected).filter(e => e.savedAt && (op !== 'favorite.list' || e.favorite))
          .map(e => ({ref: 'channel-' + e.sourceId, sourceId: e.sourceId, title: e.title, number: 1, category: 'News', favorite: !!e.favorite})), nextOffset: null};
      }
      if (op === 'catalog.channels') {
        if (this.catalogFailures > 0) { this.catalogFailures--; throw Error('UNAVAILABLE'); }
        return entries.filter(e => !selected || e.sourceId === selected).filter(e => e.savedAt)
        .map(e => ({id: 'channel-' + e.sourceId, title: e.title, number: 1, category: 'News', favorite: !!e.favorite}));
      }
      if (op === 'source.add') {
        const e = {sourceId: 'source-' + entries.length, title: args.title || 'M3U', label: args.label || 'TV',
          type: args.connection?.type || args.type, channels: 1, movies: null, series: null, savedAt: null, pending: true};
        entries.push(e); primaryId ||= e.sourceId;
        if (failed) { failed = false; throw Error('UNAVAILABLE'); }
        e.pending = false; e.savedAt = 123456789;
      } else if (op === 'source.retry' || op === 'source.refresh') {
        for (const e of entry ? [entry] : entries) { e.pending = false; e.savedAt = 123456790; }
      } else if (op === 'source.update') {
        if ('title' in args) entry.title = args.title;
        if ('label' in args) entry.label = args.label;
      }
      else if (op === 'source.select') selected = args.sourceId;
      else if (op === 'source.primary') primaryId = args.sourceId;
      else if (op === 'source.remove') { assert.equal(args.confirmed, true); entries.splice(entries.indexOf(entry), 1); }
      else if (op === 'source.check') return {active: true, trial: null, expiresAtEpochSeconds: null, activeConnections: 1, maxConnections: 2};
      else assert.fail('Unexpected operation: ' + op);
      return true;
    }};
}
async function site(t, fixture = registry(), mode = 'mobile') {
  const context = await browser.newContext({viewport: {width: 1280, height: 900}, locale: 'ru-RU'});
  t.after(() => context.close());
  await context.route('http://fervo.test/**', async route => {
    const filename = path.resolve(root, '.' + new URL(route.request().url()).pathname);
    assert.ok(filename.startsWith(root + path.sep));
    const body = await fs.readFile(filename);
    await route.fulfill({body, contentType:
      ({'.html': 'text/html', '.css': 'text/css', '.js': 'application/javascript', '.svg': 'image/svg+xml'})[path.extname(filename)] || 'application/octet-stream'});
  });
  await context.exposeBinding('nativeRequest', async (_, request) => {
    try {
      const value = fixture.reply(request);
      if (request.op === fixture.holdOp) { fixture.onHold(); await fixture.gate; }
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
  await page.goto('http://fervo.test/index.html?host=android&mode=' + mode);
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
  await page.locator('#source-check-source-1').waitFor();
  const added = fixture.requests.find(r => r.op === 'source.add' && r.args.connection.type === 'XTREAM');
  assert.deepEqual({server: added.args.connection.server, user: added.args.connection.user, pass: added.args.connection.pass},
    {server: 'https://fixture.invalid', user: 'SENTINEL-user', pass: 'SENTINEL-password'});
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

test('source action layout: long RU/EN rows stay spaced inside cards at mobile and TV sizes', async t => {
  for (const language of ['ru', 'en']) {
    for (const [width, height, mode] of [[360, 800, 'mobile'], [844, 390, 'mobile'], [1280, 720, 'tv']]) {
      await t.test(`${language} ${width}x${height} ${mode}`, async t => {
        const fixture = registry();
        for (const type of ['M3U', 'XTREAM']) fixture.reply({op: 'source.add', args: {type,
          title: 'Длинное название провайдера Long provider name ' + 'Provider'.repeat(30), label: 'Длинная метка Long label'}});
        fixture.entries[1].pending = true;
        const {page} = await site(t, fixture, mode);
        await page.setViewportSize({width, height});
        await page.evaluate(language => window.FervoI18n.use(language), language);
        await settings(page);
        await page.locator('#source-check-source-1').click();
        await page.waitForFunction(() => !document.getElementById('source-check-source-1').disabled);
        await page.evaluate(() => document.fonts.ready);
        const layout = await page.evaluate(() => {
          const rect = node => { const r = node.getBoundingClientRect();
            return {left: r.left, right: r.right, top: r.top, bottom: r.bottom, width: r.width, height: r.height}; };
          return {width: document.documentElement.clientWidth, scrollWidth: document.documentElement.scrollWidth,
            groups: Array.from(document.querySelectorAll('.source-actions'), group => ({
              card: rect(group.parentElement), text: group.parentElement.querySelector('.setting-text')?.textContent,
              textBottom: group.parentElement.querySelector('.setting-text')?.getBoundingClientRect().bottom,
              overflow: Array.from(group.parentElement.querySelectorAll('strong, .setting-text > span, button'))
                .some(node => node.scrollWidth > node.clientWidth + 1),
              buttons: Array.from(group.children, button => ({id: button.id, ...rect(button)}))}))};
        });
        assert.ok(layout.scrollWidth <= layout.width, 'no horizontal page overflow');
        assert.equal(layout.groups.length, 5, 'general, two sources, add, service groups');
        assert.deepEqual(layout.groups[0].buttons.map(b => b.id), ['source-all', 'source-read', 'source-refresh-all']);
        assert.equal(layout.groups[2].buttons.length, 6, 'all Xtream actions present');
        assert.match(layout.groups[2].text, /XTREAM/);
        assert.match(layout.groups[2].text, /1\/2/);
        assert.match(layout.groups[2].text, language === 'ru' ? /Требуется импорт/ : /Import required/);
        let minGap = Infinity;
        for (const group of layout.groups) {
          assert.equal(group.overflow, false, 'titles, details and button text fit');
          for (const [i, button] of group.buttons.entries()) {
            const target = mode === 'tv' ? 48 : 44;
            assert.ok(button.width >= target && button.height >= target, button.id + ' minimum target');
            assert.ok(button.left >= group.card.left && button.right <= group.card.right + 1 &&
              button.top >= group.card.top && button.bottom <= group.card.bottom + 1, button.id + ' inside card');
            if (group.textBottom) assert.ok(button.top - group.textBottom >= 17.9, 'details separated from actions');
            for (const other of group.buttons.slice(i + 1)) {
              const gap = Math.max(other.left - button.right, button.left - other.right,
                other.top - button.bottom, button.top - other.bottom);
              minGap = Math.min(minGap, gap);
              assert.ok(gap >= 11.9, `${button.id}/${other.id}: gap ${gap}`);
            }
          }
        }
        t.diagnostic(`no overflow or overlap; minimum button gap ${minGap}px`);
      });
    }
  }
});

test('source TV focus: arrows and OK select Xtream, edit, Back and cancel restore the action', async t => {
  const fixture = registry();
  for (const type of ['M3U', 'XTREAM']) fixture.reply({op: 'source.add', args: {type, title: type}});
  const {page} = await site(t, fixture, 'tv');
  await page.setViewportSize({width: 1280, height: 720});
  await settings(page);
  await page.waitForFunction(() => document.activeElement.id === 'source-all');
  await page.keyboard.press('ArrowDown');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'source-edit-source-0');
  await page.keyboard.press('ArrowLeft');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'source-select-source-0');
  await page.keyboard.press('ArrowDown');
  await page.waitForFunction(() => document.activeElement.id === 'source-select-source-1');
  await page.keyboard.press('Enter');
  await page.getByRole('button', {name: 'Выбран', exact: true}).waitFor();
  assert.equal(fixture.requests.filter(r => r.op === 'source.select').at(-1).args.sourceId, 'source-1');
  await page.waitForFunction(() => document.activeElement.id === 'source-all');
  await page.keyboard.press('ArrowDown');
  await page.keyboard.press('ArrowDown');
  await page.waitForFunction(() => document.activeElement.id === 'source-select-source-1');
  await page.keyboard.press('ArrowRight');
  await page.waitForFunction(() => document.activeElement.id === 'source-edit-source-1');
  assert.equal(await page.locator('#source-edit-source-1').evaluate(node => getComputedStyle(node).outlineStyle), 'solid');
  await page.keyboard.press('Enter');
  await page.locator('#playlist-name').waitFor();
  await page.keyboard.press('Escape');
  await page.waitForFunction(() => document.activeElement.id === 'source-edit-source-1');
  await page.locator('#source-remove-source-1').focus();
  await page.keyboard.press('Enter');
  await page.locator('#source-cancel-remove').click();
  await page.waitForFunction(() => document.activeElement.id === 'source-remove-source-1');
  assert.equal(fixture.entries.length, 2);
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


test('editing a connection preserves redacted metadata unless the user changes it', async t => {
  const fixture = registry();
  fixture.reply({op: 'source.add', args: {type: 'XTREAM', title: 'iptv', label: 'tv'}});
  fixture.redact = 'tv';
  const {page} = await site(t, fixture);
  await settings(page);
  await page.locator('#source-edit-source-0').click();
  assert.equal(await page.locator('#playlist-name').inputValue(), 'ip[private]');
  await page.locator('#playlist-draft-url').fill('https://fixture.invalid/panel');
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-source-0').waitFor();
  const update = fixture.requests.find(r => r.op === 'source.update');
  assert.equal('title' in update.args, false);
  assert.equal('label' in update.args, false);
  assert.equal('pass' in update.args.connection, false);
  await page.reload();
  await page.locator('#source-edit-source-0').waitFor();
  assert.equal(fixture.entries[0].title, 'iptv');
  assert.equal(fixture.entries[0].label, 'tv');
  await page.locator('#source-edit-source-0').click();
  await page.locator('#playlist-name').fill('New name');
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-source-0').waitFor();
  const renamed = fixture.requests.filter(r => r.op === 'source.update').at(-1);
  assert.equal(renamed.args.title, 'New name');
  assert.equal('label' in renamed.args, false);
  assert.equal(fixture.entries[0].label, 'tv');
  await page.locator('#source-edit-source-0').click();
  fixture.entries[0].title = 'Changed elsewhere';
  await page.evaluate(() => window.fervoSources.read());
  await page.locator('#playlist-draft-url').fill('https://fixture.invalid/another-path');
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-source-0').waitFor();
  const refreshed = fixture.requests.filter(r => r.op === 'source.update').at(-1);
  assert.equal('title' in refreshed.args, false);
  assert.equal('label' in refreshed.args, false);
  assert.equal(fixture.entries[0].title, 'Changed elsewhere');
});

test('switching scope refreshes favorites and hides stale channels after a failed catalog read', async t => {
  const fixture = registry();
  for (const title of ['First provider', 'Second provider']) {
    fixture.reply({op: 'source.add', args: {type: 'M3U', title}});
    fixture.entries.at(-1).favorite = true;
  }
  fixture.reply({op: 'source.select', args: {sourceId: 'source-0'}});
  const {page} = await site(t, fixture);
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-0').waitFor();
  await settings(page);
  await page.locator('#source-select-source-1').click();
  await page.getByRole('button', {name: 'Выбран', exact: true}).waitFor();
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-1').waitFor();
  assert.equal(await page.locator('#result-channels-channel-source-0').count(), 0);
  await settings(page);
  fixture.catalogFailures = 1;
  await page.locator('#source-select-source-0').click();
  await page.getByText('Не удалось прочитать состояние. Нажмите «Обновить состояние».', {exact: true}).waitFor();
  assert.equal(await page.evaluate(() => window.FervoData.catalogAvailable), false);
  assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels), []);
  await page.locator('#nav-favorites').click();
  await page.getByText('Каталог недоступен', {exact: true}).waitFor();
  assert.equal(await page.locator('#result-channels-channel-source-1').count(), 0);
  await page.locator('#catalog-sources').click();
  await page.locator('#source-read').click();
  await page.getByText('Готово', {exact: true}).waitFor();
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-0').waitFor();
  await settings(page);
  fixture.stateFailures = 1;
  await page.locator('#source-select-source-1').click();
  await page.getByText('Не удалось прочитать состояние. Нажмите «Обновить состояние».', {exact: true}).waitFor();
  assert.equal(await page.evaluate(() => window.FervoData.catalogAvailable), false);
  assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels), []);
  await page.locator('#nav-channels').click();
  await page.getByText('Каталог недоступен', {exact: true}).waitFor();
  await page.locator('#catalog-sources').click();
  await page.locator('#source-read').click();
  await page.getByText('Готово', {exact: true}).waitFor();
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-1').waitFor();
  await settings(page);
  await page.locator('#source-all').click();
  await page.getByRole('button', {name: 'Все источники (выбраны)', exact: true}).waitFor();
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-0').waitFor();
  await page.locator('#result-channels-channel-source-1').waitFor();
});


test('editing Xtream can explicitly choose an empty password for a new server', async t => {
  const fixture = registry();
  fixture.reply({op: 'source.add', args: {type: 'XTREAM', title: 'Provider'}});
  const {page} = await site(t, fixture);
  await settings(page);
  await page.locator('#source-edit-source-0').click();
  await page.locator('#playlist-draft-url').fill('https://new.fixture.invalid');
  await page.locator('#source-username').fill('empty-password-user');
  await page.locator('#source-empty-password').check();
  assert.equal(await page.locator('#source-password').isDisabled(), true);
  await page.locator('#playlist-save').click();
  await page.locator('#source-edit-source-0').waitFor();
  const update = fixture.requests.find(r => r.op === 'source.update');
  assert.deepEqual(update.args.connection, {type: 'XTREAM', server: 'https://new.fixture.invalid',
    user: 'empty-password-user', pass: ''});
});

test('opening channels during a pending source change shows progress until the reply', {timeout: 15000}, async t => {
  const fixture = registry();
  for (const title of ['First', 'Second']) fixture.reply({op: 'source.add', args: {type: 'M3U', title}});
  let finish, entered;
  fixture.holdOp = 'source.select';
  fixture.gate = new Promise(resolve => { finish = resolve; });
  const waiting = new Promise(resolve => { entered = resolve; });
  fixture.onHold = entered;
  const {page} = await site(t, fixture);
  await settings(page);
  await page.locator('#source-select-source-1').click();
  await waiting;
  await page.locator('#nav-channels').click();
  await page.getByText('Обновляем каталог…', {exact: true}).waitFor();
  assert.equal(await page.getByText('Каталог недоступен', {exact: true}).count(), 0);
  finish();
  await page.waitForFunction(() => window.FervoData.catalogAvailable === true);
  assert.equal(await page.getByText('Обновляем каталог…', {exact: true}).count(), 0);
});

test('a connected live adapter reloads with its active filter instead of the legacy channel operation', async t => {
  const fixture = registry();
  for (const title of ['First', 'Second']) fixture.reply({op: 'source.add', args: {type: 'M3U', title}});
  fixture.entries[1].favorite = true;
  const {page} = await site(t, fixture);
  await page.waitForFunction(() => window.FervoData.live);
  await page.evaluate(() => window.FervoData.live.load('favorites'));
  await settings(page);
  const legacyReads = fixture.requests.filter(r => r.op === 'catalog.channels').length;
  await page.evaluate(() => {
    window.liveLoads = [];
    const live = window.FervoData.live, load = live.load;
    live.load = function (filter) {
      window.liveLoads.push(filter);
      return load(filter);
    };
  });
  await page.locator('#source-select-source-1').click();
  await page.getByText('Готово', {exact: true}).waitFor();
  assert.deepEqual(await page.evaluate(() => window.liveLoads), ['all', 'favorites']);
  assert.equal(fixture.requests.filter(r => r.op === 'catalog.channels').length, legacyReads);
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-channel-source-1').waitFor();
});


test('W3 source actions preserve filters and rebuild all live caches for the new scope',
  {timeout: 20000}, async t => {
    const fixture = registry();
    for (const [type, title, favorite] of [['XTREAM', 'First', true], ['M3U', 'Second', false]]) {
      fixture.reply({op: 'source.add', args: {type, title}});
      fixture.entries.at(-1).favorite = favorite;
    }
    fixture.reply({op: 'source.select', args: {sourceId: 'source-0'}});
    const {page} = await site(t, fixture);
    await settings(page);
    await page.evaluate(() => window.FervoData.live.load('category:category-source-0'));
    const reads = () => fixture.requests.filter(r => /^(catalog|favorite)\./.test(r.op)).length;
    const before = reads();
    await page.locator('#source-check-source-0').click();
    await page.getByText(/Подключения: 1\/2/).waitFor();
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'category:category-source-0');
    assert.equal(reads(), before);
    await page.locator('#source-primary-source-1').click();
    await page.locator('#source-primary-source-1').waitFor({state: 'detached'});
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'category:category-source-0');
    assert.equal(reads(), before);
    await page.evaluate(() => window.FervoData.live.collect('favorites', ''));
    const legacy = fixture.requests.filter(r => r.op === 'catalog.channels').length;
    await page.locator('#source-select-source-1').click();
    await page.getByText('Готово', {exact: true}).waitFor();
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'all');
    assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels.map(row => row.sourceId)), ['source-1']);
    assert.deepEqual(await page.evaluate(() => window.FervoData.liveCategories.map(row => row.ref)), ['category-source-1']);
    assert.deepEqual(await page.evaluate(() => window.FervoData.live.collections.favorites.items), []);
    const list = fixture.requests.filter(r => r.op === 'catalog.list').at(-1);
    assert.equal('categoryRef' in list.args, false);
    await page.locator('#nav-favorites').click();
    await page.getByText('В избранном пока пусто', {exact: true}).waitFor();
    assert.equal(await page.locator('#result-channels-channel-source-0').count(), 0);
    await settings(page);
    await page.locator('#source-select-source-0').click();
    await page.getByText('Готово', {exact: true}).waitFor();
    await page.evaluate(() => window.FervoData.live.load('favorites'));
    await page.evaluate(() => window.FervoData.live.collect('favorites', ''));
    let release, enter;
    fixture.holdOp = 'favorite.list';
    fixture.gate = new Promise(resolve => { release = resolve; });
    const waiting = new Promise(resolve => { enter = resolve; });
    fixture.onHold = enter;
    const start = fixture.requests.length;
    await page.locator('#source-select-source-1').click();
    await waiting;
    const steps = fixture.requests.slice(start).filter(r => /^(catalog|favorite)\./.test(r.op));
    assert.equal(steps[0].op, 'catalog.list');
    assert.equal(steps.at(-1).op, 'favorite.list');
    await page.locator('#nav-channels').click();
    await page.getByText('Обновляем каталог…', {exact: true}).waitFor();
    release();
    fixture.holdOp = null;
    await page.getByText('Обновляем каталог…', {exact: true}).waitFor({state: 'detached'});
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'favorites');
    assert.deepEqual(await page.evaluate(() => window.FervoData.live.items), []);
    assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels.map(row => row.sourceId)), ['source-1']);
    assert.deepEqual(await page.evaluate(() => window.FervoData.liveCategories.map(row => row.ref)), ['category-source-1']);
    assert.equal(fixture.requests.filter(r => r.op === 'catalog.channels').length, legacy);
    await page.locator('#nav-guide').click();
    assert.equal(await page.getByText('Нет каналов', {exact: true}).count(), 0);
    await page.locator('#nav-favorites').click();
    await page.getByText('В избранном пока пусто', {exact: true}).waitFor();
    assert.equal(await page.locator('#result-channels-channel-source-0').count(), 0);
    await settings(page);
    fixture.failLive = 'favorite.list';
    await page.locator('#source-select-source-0').click();
    await page.getByText('Не удалось прочитать состояние. Нажмите «Обновить состояние».', {exact: true}).waitFor();
    assert.equal(await page.evaluate(() => window.FervoData.catalogAvailable), false);
    await page.locator('#nav-channels').click();
    await page.getByText('Каталог недоступен', {exact: true}).waitFor();
    await page.locator('#catalog-sources').click();
    await page.locator('#source-read').click();
    await page.getByText('Готово', {exact: true}).waitFor();
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'favorites');
    assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels.map(row => row.sourceId)), ['source-0']);
    assert.deepEqual(await page.evaluate(() => window.FervoData.live.items.map(row => row.sourceId)), ['source-0']);
  });


test('W3 a failed source-state read cannot revive an earlier live response',
  {timeout: 20000}, async t => {
    const fixture = registry();
    for (const title of ['First', 'Second']) fixture.reply({op: 'source.add', args: {type: 'M3U', title}});
    fixture.entries[0].favorite = true;
    fixture.reply({op: 'source.select', args: {sourceId: 'source-0'}});
    const {page} = await site(t, fixture);
    await settings(page);
    await page.evaluate(() => window.FervoData.live.collect('favorites', ''));
    let release, enter;
    fixture.holdOp = 'catalog.list';
    fixture.gate = new Promise(resolve => { release = resolve; });
    const waiting = new Promise(resolve => { enter = resolve; });
    fixture.onHold = enter;
    await page.evaluate(() => { window.oldLiveRead = window.FervoData.live.load('all'); });
    await waiting;
    fixture.stateFailures = 1;
    await page.locator('#source-select-source-1').click();
    await page.getByText('Не удалось прочитать состояние. Нажмите «Обновить состояние».', {exact: true}).waitFor();
    fixture.holdOp = null;
    release();
    await page.evaluate(() => window.oldLiveRead);
    const state = await page.evaluate(() => ({available: window.FervoData.catalogAvailable,
      channels: window.FervoData.catalogs.channels, items: window.FervoData.live.items,
      categories: window.FervoData.liveCategories, favorites: window.FervoData.live.collections.favorites.items}));
    assert.deepEqual(state, {available: false, channels: [], items: [], categories: [], favorites: []});
    await page.locator('#nav-channels').click();
    await page.getByText('Каталог недоступен', {exact: true}).waitFor();
    assert.equal(await page.getByText('First', {exact: true}).count(), 0);
    await page.locator('#catalog-sources').click();
    await page.locator('#source-read').click();
    await page.getByText('Готово', {exact: true}).waitFor();
    assert.deepEqual(await page.evaluate(() => window.FervoData.catalogs.channels.map(row => row.sourceId)), ['source-1']);
  });
