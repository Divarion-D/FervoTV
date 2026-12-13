'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {create, day} = require('../../api/guide.js');
const minute = 60000;
const channel = (id = 'one', sourceId = 'source-a') => ({id, ref: id, sourceId, title: 'Same channel'});
const programme = (fromMs, toMs, title = 'Programme') => ({fromMs, toMs, title, description: 'Description'});
function fixture(reply = () => []) {
  const calls = [];
  const data = {};
  const guide = create(data, {call(op, args) { calls.push({op, args}); return Promise.resolve().then(() => reply(args)); }});
  return {data, guide, calls};
}

for (const [date, hours] of [['2026-03-29T12:00:00+02:00', 23], ['2026-10-25T12:00:00+01:00', 25]]) {
  test(`calendar day covers DST ${hours}h, splits API windows and deduplicates crossing programmes`, async () => {
    const previous = process.env.TZ;
    process.env.TZ = 'Europe/Berlin';
    try {
      const dateWindow = day(0, +new Date(date));
      assert.equal(dateWindow.end - dateWindow.start, hours * 60 * minute);
      assert.equal(day(1, +new Date(date)).start, dateWindow.end);
      const p = programme(dateWindow.start + 23 * 60 * minute, dateWindow.end + 30 * minute);
      const f = fixture(() => [p]);
      await f.guide.load([channel()], dateWindow.start, dateWindow.end);
      assert.equal(f.calls.length, Math.ceil(hours / 24));
      for (const {op, args} of f.calls) {
        assert.equal(op, 'epg.window'); assert.equal(args.ref, 'one');
        assert.ok(args.toMs - args.fromMs <= 24 * 60 * minute);
      }
      assert.equal(f.calls[0].args.fromMs, dateWindow.start);
      assert.equal(f.calls.at(-1).args.toMs, dateWindow.end);
      const rows = f.data.schedule(channel(), dateWindow.start, dateWindow.end);
      assert.equal(rows[0].start, dateWindow.start);
      assert.equal(Math.min(rows.at(-1).end, dateWindow.end), dateWindow.end);
      assert.equal(rows.filter(row => !row.gap).length, hours === 25 ? 1 : 0);
      assert.equal(new Set(rows.map(row => row.id)).size, rows.length);
    } finally { if (previous === undefined) delete process.env.TZ; else process.env.TZ = previous; }
  });
}

test('gaps cover the day in local half-hour cells; programme keeps absolute bounds at midnight', async () => {
  const date = day(0, Date.now()), start = date.start;
  const f = fixture(() => [programme(start - minute, start + 10 * minute, 'Across midnight'),
    programme(start + 70 * minute, start + 85 * minute, 'Later')]);
  await f.guide.load([channel()], start, date.end);
  const rows = f.data.schedule(channel(), start, date.end);
  assert.equal(rows[0].start, start - minute);
  assert.equal(rows[0].end, start + 10 * minute);
  assert.deepEqual(rows.slice(1, 4).map(row => [row.start - start, row.end - start, row.gap]),
    [[10 * minute, 30 * minute, true], [30 * minute, 60 * minute, true], [60 * minute, 70 * minute, true]]);
  assert.equal(rows.at(-1).end, date.end);
  for (let i = 1; i < rows.length; i++) assert.equal(rows[i - 1].end, rows[i].start);
  assert.equal(f.data.onAir(channel(), start + 40 * minute).current, null);
  assert.equal(f.data.onAir(channel(), start + 40 * minute).next.title, 'Later');
  assert.equal(f.data.onAir(channel(), start + 10 * minute).current, null);
});

test('same name and channel ID in different sources stay isolated; empty day keeps identity', async () => {
  const date = day(0, Date.now());
  const a = channel('a', 'one'), b = channel('b', 'two');
  const f = fixture(args => args.ref === 'a' ? [programme(date.start, date.end, 'Only A')] : []);
  await f.guide.load([a, b], date.start, date.end);
  assert.equal(f.data.schedule(a, date.start, date.end)[0].title, 'Only A');
  const empty = f.data.schedule(b, date.start, date.end);
  assert.ok(empty.every(row => row.gap && row.channelId === 'b' && row.sourceId === 'two'));
  await f.guide.load([b], day(1, Date.now()).start, day(1, Date.now()).end);
  assert.equal(b.id, 'b');
});

test('current and next use absolute time across midnight, without a false current in a gap', async () => {
  const date = day(0, Date.now()), midnight = date.end;
  const f = fixture(() => [programme(midnight - 10 * minute, midnight + 10 * minute, 'Crossing'),
    programme(midnight + 20 * minute, midnight + 40 * minute, 'Tomorrow')]);
  const tomorrow = day(1, Date.now());
  await f.guide.load([channel()], date.start, date.end);
  await f.guide.load([channel()], tomorrow.start, tomorrow.end);
  assert.equal(f.data.onAir(channel(), midnight - 1).current.title, 'Crossing');
  assert.equal(f.data.onAir(channel(), midnight - 1).next.title, 'Tomorrow');
  assert.equal(f.data.onAir(channel(), midnight).current.title, 'Crossing');
  assert.equal(f.data.onAir(channel(), midnight + 10 * minute).current, null);
  assert.equal(f.data.onAir(channel(), midnight + 10 * minute).next.title, 'Tomorrow');
});

test('refresh updates programme in place by stable ID; failure preserves cache and can retry', async () => {
  const date = day(0, Date.now());
  let title = 'Before', fail = false;
  const f = fixture(() => { if (fail) throw new Error('offline'); return [programme(date.start, date.end, title)]; });
  await f.guide.load([channel()], date.start, date.end);
  const original = f.data.schedule(channel(), date.start, date.end)[0];
  title = 'After';
  await f.guide.load([channel()], date.start, date.end, true);
  const refreshed = f.data.programme(original.id);
  assert.equal(refreshed.title, 'After'); assert.equal(refreshed.start, original.start);
  fail = true;
  await assert.rejects(f.guide.load([channel()], date.start, date.end, true), /offline/);
  assert.equal(f.data.programme(original.id).title, 'After');
  assert.equal(f.guide.error(channel(), date.start, date.end), true);
  fail = false;
  await f.guide.load([channel()], date.start, date.end, true);
  assert.equal(f.guide.error(channel(), date.start, date.end), false);
});

test('invalidation discards an old response even for the same channel and window', async () => {
  const pending = [], date = day(0, Date.now()), data = {};
  const guide = create(data, {call() { return new Promise(resolve => pending.push(resolve)); }});
  const old = guide.load([channel()], date.start, date.end);
  guide.invalidate();
  const fresh = guide.load([channel()], date.start, date.end);
  pending[1]([programme(date.start, date.end, 'Fresh')]); await fresh;
  pending[0]([programme(date.start, date.end, 'Old')]); await old;
  assert.equal(data.schedule(channel(), date.start, date.end)[0].title, 'Fresh');
});

test('late day response does not replace another date; concurrent reads share a request', async () => {
  const pending = [], data = {}, date = day(0, Date.now()), tomorrow = day(1, Date.now());
  const guide = create(data, {call(op, args) { return new Promise(resolve => pending.push({args, resolve})); }});
  const first = guide.load([channel()], date.start, date.end);
  const again = guide.load([channel()], date.start, date.end);
  assert.equal(pending.length, 1);
  const second = guide.load([channel()], tomorrow.start, tomorrow.end);
  pending[1].resolve([]); await second;
  pending[0].resolve([programme(date.start, date.end, 'Today')]); await first; await again;
  assert.ok(data.schedule(channel(), tomorrow.start, tomorrow.end).every(row => row.gap));
  assert.equal(data.schedule(channel(), date.start, date.end)[0].title, 'Today');
});

test('malformed transport dates are rejected before publishing the response', async () => {
  const date = day(0, Date.now()), f = fixture(() => [programme('bad', date.end)]);
  await assert.rejects(f.guide.load([channel()], date.start, date.end), /INVALID_EPG/);
  assert.ok(f.data.schedule(channel(), date.start, date.end).every(row => row.gap));
});

async function site(t, mode) {
  const fs = require('node:fs/promises'), path = require('node:path');
  const {chromium} = require('playwright');
  const browser = await chromium.launch({headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(() => browser.close());
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 360, height: 800},
    timezoneId: 'Europe/Berlin', locale: 'ru-RU', reducedMotion: 'reduce'});
  const root = path.resolve(__dirname, '../..');
  await context.route('http://fervo.test/**', async route => {
    const file = path.join(root, new URL(route.request().url()).pathname);
    const mime = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.woff': 'font/woff'};
    await route.fulfill({body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream'});
  });
  const page = await context.newPage();
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  t.after(() => assert.deepEqual(errors, [], 'no page errors'));
  await page.clock.setFixedTime(new Date('2026-10-25T11:00:00Z'));
  await page.goto('http://fervo.test/index.html?host=android&mode=' + mode);
  await page.evaluate(() => {
    window.requests = []; window.epgReplies = []; window.catalogReplies = []; window.playerReplies = []; window.favoriteReplies = [];
    let state = {ref: null, generation: 0, positionMs: 0, durationMs: 0, paused: false, buffering: false, error: null};
    const ports = new MessageChannel();
    ports.port1.onmessage = event => {
      if (event.data === 'fervo-design-ready-v1') return;
      const request = JSON.parse(event.data), {op, args} = request;
      window.requests.push({op, args});
      let value;
      if (op === 'source.state') value = {configured: true, cached: true, items: [], selected: null};
      else if (op === 'history.list') value = {items: [], nextOffset: null};
      else if (op === 'settings.get') value = {values: {theme: 'graphite', shadows: true, muted: false, cover: false},
        about: {version: 'test', build: 1, debug: true, author: 'test', repository: 'https://github.com/Divarion-D/FervoTV'}};
      else if (['catalog.list', 'favorite.list', 'search.list'].includes(op)) value = {items: (window.catalogRefs || ['one', 'two'])
        .map((ref, i) => ({ref, sourceId: window.catalogSource || 's' + i, title: 'Same channel', number: i + 1,
          favoriteGroup: ref, favorite: (window.favoriteRefs || ['one']).includes(ref)}))
        .filter(row => (op !== 'favorite.list' || row.favorite) &&
          (!args.kind || args.kind === 'live') &&
          (!args.categoryRef || (window.categoryRefs[args.categoryRef] || []).includes(row.ref))), nextOffset: null};
      else if (op === 'favorite.set') value = args.enabled;
      else if (op === 'catalog.categories') {
        const items = window.categoryRows || [], offset = args.offset || 0, end = offset + (args.limit || 100);
        value = window.pagedCategories ? {items: items.slice(offset, end), nextOffset: end < items.length ? end : null} : {items, nextOffset: null};
      }
      else if (op === 'epg.window') {
        const now = Date.now(), m = 60000;
        value = (window.epgRows && window.epgRows[args.ref]) || (args.ref === 'one' ? [] : [
          {fromMs: now - 60 * m, toMs: now + 30 * m, title: 'Real programme', description: 'Real description'},
          {fromMs: now + 60 * m, toMs: now + 90 * m, title: 'Following', description: ''}
        ]).filter(row => row.toMs > args.fromMs && row.fromMs < args.toMs);
      } else if (op === 'player.open') {
        state = {...state, ref: args.ref, generation: state.generation + (state.ref === args.ref ? 0 : 1)}; value = state;
      } else if (op === 'player.close') { state = {...state, ref: null}; value = state; }
      else if (op === 'player.present' || op === 'player.state') value = state;
      else if (op === 'player.subscribe') value = {subscription: 'guide-test', state};
      else if (op === 'player.unsubscribe') value = {unsubscribed: true};
      else throw new Error('Unexpected API ' + op);
      if (window.pagedCatalog && ['catalog.list', 'favorite.list', 'search.list'].includes(op)) {
        const offset = args.offset || 0, end = offset + (args.limit || 100), items = value.items;
        value = {items: items.slice(offset, end), nextOffset: end < items.length ? end : null};
      }
      const reply = () => {
        const error = (window.unknownRefs && window.unknownRefs.includes(args.ref) && op === 'epg.window') ||
          (window.expiredCategories && window.expiredCategories.includes(args.categoryRef)) ? 'UNKNOWN_REF' :
          window.catalogErrors && window.catalogErrors[op];
        ports.port1.postMessage(JSON.stringify(error ? {v: 1, id: request.id, error} : {v: 1, id: request.id, value}));
      };
      if (op === 'epg.window' && window.holdEpg) window.epgReplies.push({ref: args.ref, reply});
      else if (['catalog.list', 'favorite.list'].includes(op) && window.holdCatalog) window.catalogReplies.push({op, args, reply});
      else if (op === 'player.open' && window.holdPlayerOpen) window.playerReplies.push(reply);
      else if (op === 'favorite.set' && window.holdFavorite) window.favoriteReplies.push(reply);
      else reply();
    };
    window.postMessage('fervo-design-v1', '*', [ports.port2]);
  });
  await page.locator('#nav-guide').waitFor();
  await page.evaluate(() => {
    const open = window.FervoData.live.open;
    window.playbackOpens = [];
    window.FervoData.live.open = function () {
      const pending = open.apply(this, arguments);
      window.playbackOpens.push(pending);
      return pending;
    };
  });
  return page;
}

async function settlePlayback(page) {
  await page.evaluate(async () => {
    await new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
    await Promise.all(window.playbackOpens);
  });
}

for (const mode of ['mobile', 'tv']) {
  test(`${mode}: date → Now → live → Back retains channel, cell and scroll`, {timeout: 30000}, async t => {
    const page = await site(t, mode);
    await page.locator('#nav-guide').click();
    if (mode === 'mobile') {
      await page.locator('#epg-channel').click();
      await page.locator('#guide-option-two').click();
    } else {
      await page.locator('#guide-channel-two').focus();
      await page.keyboard.press('ArrowRight');
    }
    await page.locator('#epg-two_' + (Date.parse('2026-10-25T11:00:00Z') - 60 * minute)).waitFor();
    await page.locator('#epg-next').click();
    await page.waitForFunction(() => document.getElementById('epg-date').textContent.includes('Завтра'));
    if (mode === 'mobile') assert.equal(await page.locator('#epg-channel > span').last().textContent(), 'Same channel');
    await page.locator('#epg-now').click();
    const cell = 'epg-two_' + (Date.parse('2026-10-25T11:00:00Z') - 60 * minute);
    await page.waitForFunction(id => document.activeElement.id === id, cell);
    const snapshot = await page.evaluate(() => Object.fromEntries([...document.querySelectorAll('[data-scroll]')]
      .map(node => [node.id, {x: node.scrollLeft, y: node.scrollTop}])));
    await page.keyboard.press('Enter');
    await page.locator('#programme-watch').click();
    await page.waitForFunction(() => window.requests.some(r => r.op === 'player.present' && r.args.mode === 'full'));
    assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').at(-1).args.ref), 'two');
    await page.locator('#player-back').click();
    await page.keyboard.press('Escape');
    await page.waitForFunction(id => document.activeElement.id === id, cell);
    assert.deepEqual(await page.evaluate(() => Object.fromEntries([...document.querySelectorAll('[data-scroll]')]
      .map(node => [node.id, {x: node.scrollLeft, y: node.scrollTop}]))), snapshot);
    if (mode === 'tv') {
      await page.keyboard.press('Escape');
      await page.waitForFunction(() => document.activeElement.id === 'guide-channel-two');
      const opens = await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length);
      await page.keyboard.press('ArrowUp');
      await page.waitForFunction(() => document.activeElement.id === 'guide-channel-one');
      assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length), opens);
      await page.keyboard.press('ArrowRight');
      await page.waitForFunction(() => document.activeElement.getAttribute('data-programme').includes('_gap_'));
      const start = await page.locator(':focus').getAttribute('data-programme');
      await page.keyboard.press('ArrowRight');
      assert.notEqual(await page.locator(':focus').getAttribute('data-programme'), start);
      await page.keyboard.press('Escape');
      await page.keyboard.press('Enter');
      await page.waitForFunction(() => window.requests.filter(r => r.op === 'player.open').at(-1).args.ref === 'one');
      await page.locator('#player-back').click();
      await page.waitForFunction(() => document.activeElement.id === 'guide-channel-one');
    }
  });
}

test('night programme lookup uses the selected day after refresh, and unscoped lookup uses the newest response', async () => {
  const date = day(0, Date.now()), tomorrow = day(1, Date.now());
  let title = 'Old';
  const f = fixture(() => [programme(date.end - 30 * minute, date.end + 30 * minute, title)]);
  await f.guide.load([channel()], date.start, date.end);
  await f.guide.load([channel()], tomorrow.start, tomorrow.end);
  const id = f.data.schedule(channel(), date.start, date.end).find(row => !row.gap).id;
  title = 'Refreshed';
  await f.guide.load([channel()], date.start, date.end, true);
  assert.equal(f.data.programme(id, channel(), date.start, date.end).title, 'Refreshed');
  assert.equal(f.data.programme(id, channel(), tomorrow.start, tomorrow.end).title, 'Old');
  assert.equal(f.data.programme(id).title, 'Refreshed');
  assert.equal(f.data.programme(id, null, date.start, date.end), null);
});

test('UNKNOWN_REF cannot retry an expired reference; invalidation allows a newly selected channel', async () => {
  const date = day(0, Date.now()), unknown = Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'});
  const f = fixture(args => { if (args.ref === 'one') throw unknown; return []; });
  const changes = [];
  f.guide.onChange(change => changes.push(change));
  await assert.rejects(f.guide.load([channel()], date.start, date.end), {code: 'UNKNOWN_REF'});
  await assert.rejects(f.guide.load([channel()], date.start, date.end, true), {code: 'UNKNOWN_REF'});
  assert.equal(f.calls.length, 1);
  assert.equal(changes.length, 2, 'explicit retry asks to refresh references without repeating epg.window');
  assert.deepEqual(changes[0], {channelId: 'one', sourceId: 'source-a', from: date.start, to: date.end, unknown: true});
  f.guide.invalidate();
  await f.guide.load([channel('fresh')], date.start, date.end);
  assert.equal(f.calls[1].args.ref, 'fresh');
});

const fixedNow = Date.parse('2026-10-25T11:00:00Z');
async function selectTwo(page) {
  await page.locator('#nav-guide').click();
  await page.locator('#epg-channel').click();
  await page.locator('#guide-option-two').click();
  await page.locator('#epg-two_' + (fixedNow - 60 * minute)).waitFor();
}
async function refresh(page, ref = 'two', offset = 0) {
  return page.evaluate(async ({ref, offset}) => {
    const data = window.FervoData, date = data.day(offset, Date.now());
    await data.guide.load([data.item('channels', ref)], date.start, date.end, true);
  }, {ref, offset});
}

test('mobile refresh during date dialog removes disappeared row; stale click never opens a null programme', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await selectTwo(page);
  await page.evaluate(() => { window.staleRow = document.querySelector('.agenda-row').cloneNode(true); window.epgRows = {two: []}; });
  await page.locator('#epg-date').click();
  await refresh(page);
  await page.keyboard.press('Escape');
  await page.locator('#agenda-watch').waitFor();
  assert.equal(await page.locator('.agenda-row').count(), 0);
  // Exercise the guard too: a row already rendered by an older snapshot must be harmless.
  await page.evaluate(() => { document.getElementById('agenda').appendChild(window.staleRow); window.staleRow.click(); });
  assert.equal(await page.locator('#programme-watch').count(), 0);
  assert.equal(await page.locator('.agenda-row').count(), 0);
  assert.match(await page.locator('#notice').textContent(), /Расписание изменилось/);
});

test('mobile night card opens the refreshed record of the visible day, while its neighbour is still cached', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await selectTwo(page);
  const id = await page.evaluate(async () => {
    const data = window.FervoData, date = data.day(0, Date.now()), tomorrow = data.day(1, Date.now());
    const row = {fromMs: date.start - 30 * 60000, toMs: date.end + 30 * 60000, title: 'Old night', description: 'Old details'};
    window.epgRows = {two: [row]};
    await data.guide.load([data.item('channels', 'two')], date.start, date.end, true);
    await data.guide.load([data.item('channels', 'two')], tomorrow.start, tomorrow.end, true);
    window.epgRows.two = [{...row, title: 'Fresh night', description: 'Fresh details'}];
    return 'epg-two_' + row.fromMs;
  });
  await refresh(page);
  assert.match(await page.locator('#' + id).textContent(), /Fresh night/);
  await page.locator('#' + id).click();
  assert.match(await page.locator('#overlay').textContent(), /Fresh night/);
  assert.match(await page.locator('#overlay').textContent(), /Fresh details/);
  assert.doesNotMatch(await page.locator('#overlay').textContent(), /Old night|Old details/);
});

test('settings now-on-air updates after the first delayed EPG response without rebuilding the form', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.evaluate(() => {
    window.FervoData.guide.invalidate();
    window.holdEpg = true;
    window.epgRows = {one: [{fromMs: Date.now() - 60000, toMs: Date.now() + 60000, title: 'Settings programme', description: ''}]};
  });
  await page.locator('#nav-settings').click();
  await page.locator('#settings-tab-guide').click();
  await page.waitForFunction(() => window.epgReplies.some(reply => reply.ref === 'one'));
  assert.match(await page.locator('.settings-explainer').textContent(), /Нет программы/);
  await page.evaluate(() => {
    window.settingsForm = document.querySelector('#main .settings-sheet');
    window.holdEpg = false;
    window.epgReplies.splice(0).forEach(reply => reply.reply());
  });
  await page.waitForFunction(() => document.querySelector('.settings-explainer').textContent.includes('Settings programme'));
  assert.equal(await page.evaluate(() => window.settingsForm === document.querySelector('#main .settings-sheet')), true);
  assert.doesNotMatch(await page.locator('#main .settings-sheet').textContent(), /Демо/);
});

test('100 TV channel replies update only their rows, keeping the grid and other rows intact', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  await page.evaluate(async () => {
    window.catalogRefs = Array.from({length: 100}, (_, i) => 'channel-' + i);
    window.holdEpg = true;
    window.epgRows = Object.fromEntries(window.catalogRefs.map(ref => [ref,
      [{fromMs: Date.now() - 60000, toMs: Date.now() + 60000, title: ref + ' loaded', description: ''}]]));
    await window.FervoData.live.load('all');
    window.FervoData.guide.invalidate();
  });
  await page.locator('#nav-guide').click();
  await page.waitForFunction(() => window.epgReplies.length === 200); // The DST day has two transport windows per channel.
  await page.evaluate(() => {
    window.grid = document.querySelector('.guide-grid');
    window.otherRow = document.getElementById('guide-row-channel-1');
    const replies = window.epgReplies.filter(reply => reply.ref === 'channel-0');
    window.epgReplies = window.epgReplies.filter(reply => reply.ref !== 'channel-0');
    replies.forEach(reply => reply.reply());
  });
  await page.waitForFunction(() => document.getElementById('guide-row-channel-0').textContent.includes('channel-0 loaded'));
  assert.equal(await page.evaluate(() => window.otherRow === document.getElementById('guide-row-channel-1')), true);
  await page.evaluate(() => { window.holdEpg = false; window.epgReplies.splice(0).forEach(reply => reply.reply()); });
  await page.waitForFunction(() => [...document.querySelectorAll('.guide-row')].every(row => row.textContent.includes('loaded')));
  assert.equal(await page.evaluate(() => window.grid === document.querySelector('.guide-grid')), true);
});

test('expired EPG ref reloads catalog and asks for a fresh channel selection instead of retrying the old ref', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await selectTwo(page);
  const opens = await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length);
  await page.evaluate(async () => {
    window.unknownRefs = ['two'];
    window.catalogRefs = ['new-one', 'new-two'];
    const data = window.FervoData, date = data.day(0, Date.now());
    await data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => {
      if (error.code !== 'UNKNOWN_REF') throw error;
    });
  });
  await page.waitForFunction(() => window.FervoData.catalogs.channels.some(row => row.id === 'new-two'));
  const expiredCalls = await page.evaluate(() => window.requests.filter(r => r.op === 'epg.window' && r.args.ref === 'two').length);
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length), opens);
  assert.match(await page.locator('#notice').textContent(), /Выберите канал ещё раз/);
  await page.locator('#epg-channel').click();
  assert.equal(await page.locator('#guide-option-two').count(), 0);
  await page.locator('#guide-option-new-two').click();
  await page.waitForFunction(() => window.requests.some(r => r.op === 'epg.window' && r.args.ref === 'new-two'));
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'epg.window' && r.args.ref === 'two').length), expiredCalls);
});

for (const [mode, full] of [['mobile', true], ['tv', true], ['tv', false]]) {
  test(`${mode} ${full ? 'full' : 'preview'}: delayed UNKNOWN_REF of B preserves playing A and Favorites`, {timeout: 30000}, async t => {
    const page = await site(t, mode);
    await page.locator('#nav-channels').click();
    await page.locator('#channel-filter-1').click();
    await page.waitForFunction(() => window.FervoData.live.currentFilter === 'favorites');
    if (full) await page.locator('#ch-one').click();
    await page.waitForFunction(full => window.requests.some(r => r.op === 'player.present' &&
      r.args.mode === (full ? 'full' : 'preview')) && window.FervoData.live.state().ref === 'one', full);
    await settlePlayback(page);
    const before = await page.evaluate(() => {
      window.playingSurface = document.getElementById('preview');
      window.playerSurface = document.getElementById('media');
      window.holdEpg = true;
      window.unknownRefs = ['two'];
      window.catalogRefs = ['one', 'fresh-two'];
      const data = window.FervoData, date = data.day(0, Date.now());
      data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => {
        if (error.code !== 'UNKNOWN_REF') throw error;
      });
      return {state: data.live.state(), commands: window.requests.filter(r => ['player.close', 'player.open', 'player.present'].includes(r.op))};
    });
    await page.waitForFunction(() => window.epgReplies.some(reply => reply.ref === 'two'));
    await page.evaluate(() => { window.holdEpg = false; window.epgReplies.splice(0).forEach(reply => reply.reply()); });
    await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Список каналов обновлён'));
    assert.deepEqual(await page.evaluate(() => window.FervoData.live.state()), before.state);
    assert.deepEqual(await page.evaluate(() => window.requests.filter(r => ['player.close', 'player.open', 'player.present'].includes(r.op))), before.commands);
    assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'favorites');
    assert.equal(await page.locator('#channel-filter-1').getAttribute('aria-pressed'), 'true');
    assert.equal(await page.locator('#ch-fresh-two').count(), 0);
    if (full) {
      assert.equal(await page.locator('#player').isVisible(), true);
      assert.equal(await page.evaluate(() => window.playerSurface === document.getElementById('media')), true);
    } else {
      assert.equal(await page.evaluate(() => window.playingSurface === document.getElementById('preview')), true);
    }
  });
}

test('mobile Now marker reads the selected day after yesterday returns an earlier end for the same night programme', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await selectTwo(page);
  const id = await page.evaluate(async () => {
    const data = window.FervoData, today = data.day(0, Date.now()), yesterday = data.day(-1, Date.now());
    const row = {fromMs: today.start - 30 * 60000, toMs: Date.now() + 60000, title: 'Night programme', description: ''};
    window.epgRows = {two: [row]};
    await data.guide.load([data.item('channels', 'two')], today.start, today.end, true);
    window.epgRows.two = [{...row, toMs: Date.now() - 60000}];
    await data.guide.load([data.item('channels', 'two')], yesterday.start, yesterday.end, true);
    document.dispatchEvent(new Event('visibilitychange'));
    return 'epg-two_' + row.fromMs;
  });
  assert.match(await page.locator('#' + id).getAttribute('class'), /is-now/);
});

test('live EPG replies update only the responding channel timing and its preview, preserving other rows', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  await page.evaluate(async () => {
    window.catalogRefs = Array.from({length: 100}, (_, i) => 'channel-' + i);
    window.holdEpg = true;
    window.epgRows = Object.fromEntries(window.catalogRefs.map(ref => [ref,
      [{fromMs: Date.now() - 60000, toMs: Date.now() + 60000, title: ref + ' loaded', description: ''}]]));
    await window.FervoData.live.load('all');
    window.FervoData.guide.invalidate();
  });
  await page.locator('#nav-channels').click();
  await page.waitForFunction(() => window.epgReplies.filter(reply => reply.ref.startsWith('channel-')).length >= 300);
  await page.evaluate(() => {
    window.otherTiming = document.querySelector('[data-timing="channel-1"]').firstChild;
    const replies = window.epgReplies.filter(reply => reply.ref === 'channel-0');
    window.epgReplies = window.epgReplies.filter(reply => reply.ref !== 'channel-0');
    replies.forEach(reply => reply.reply());
  });
  await page.waitForFunction(() => document.getElementById('preview-title').textContent === 'channel-0 loaded');
  assert.equal(await page.evaluate(() => window.otherTiming === document.querySelector('[data-timing="channel-1"]').firstChild), true);
  await page.locator('#ch-channel-0').focus();
  await page.evaluate(() => { window.holdEpg = false; window.epgReplies.splice(0).forEach(reply => reply.reply()); });
  await page.keyboard.press('ArrowDown');
  await page.waitForFunction(() => document.activeElement.id === 'ch-channel-1');
});

async function favoritePreview(t) {
  const page = await site(t, 'tv');
  await page.evaluate(async () => {
    window.categoryRows = [{ref: 'other', sourceId: 's1', title: 'Other source'}];
    window.categoryRefs = {other: ['fresh-two']};
    await window.FervoData.live.load('all');
  });
  await page.locator('#nav-channels').click();
  const presentations = await page.evaluate(() => window.requests.filter(r => r.op === 'player.present').length);
  await page.locator('#channel-filter-1').click();
  await page.waitForFunction(count => window.FervoData.live.currentFilter === 'favorites' && window.FervoData.live.state().ref === 'one' &&
    window.requests.filter(r => r.op === 'player.present').length > count, presentations);
  await settlePlayback(page);
  return page;
}
async function pendingRecovery(page, refs = ['one', 'fresh-two']) {
  await page.evaluate(refs => {
    window.holdCatalog = true;
    window.unknownRefs = ['two'];
    window.catalogRefs = refs;
    const data = window.FervoData, date = data.day(0, Date.now());
    const refresh = data.live.refreshReferences;
    data.live.refreshReferences = function () { window.referenceRecovery = refresh.apply(this, arguments); return window.referenceRecovery; };
    data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => {
      if (error.code !== 'UNKNOWN_REF') throw error;
    });
  }, refs);
  await page.waitForFunction(() => window.catalogReplies.length === 2);
}
const playbackSnapshot = page => page.evaluate(() => ({state: window.FervoData.live.state(),
  commands: window.requests.filter(r => ['player.close', 'player.open', 'player.present'].includes(r.op)),
  items: window.FervoData.live.items.map(row => [row.ref, row.sourceId]),
  catalog: window.FervoData.catalogs.channels.map(row => [row.ref, row.sourceId]),
  filter: window.FervoData.live.currentFilter}));

for (const failed of ['catalog.list', 'favorite.list']) {
  test(`recovery failure in ${failed} keeps Favorites, catalog and playback unchanged`, {timeout: 30000}, async t => {
    const page = await favoritePreview(t);
    const before = await playbackSnapshot(page);
    await pendingRecovery(page);
    assert.deepEqual(await playbackSnapshot(page), before, 'reads do not publish partial All/filter data');
    await page.evaluate(failed => {
      window.catalogErrors = {[failed]: 'UNAVAILABLE'};
      window.holdCatalog = false;
      window.catalogReplies.splice(0).forEach(reply => reply.reply());
    }, failed);
    await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Не удалось выполнить действие'));
    assert.deepEqual(await playbackSnapshot(page), before);
    assert.equal(await page.locator('#channel-filter-1').getAttribute('aria-pressed'), 'true');
  });
}

for (const fail of [false, true]) {
  test(`new category wins over an older ${fail ? 'failed' : 'successful'} recovery response`, {timeout: 30000}, async t => {
    const page = await favoritePreview(t);
    await pendingRecovery(page);
    await page.locator('#channel-filter-2').click();
    await page.waitForFunction(() => window.catalogReplies.some(reply => reply.args.categoryRef === 'other'));
    await page.evaluate(() => {
      const newer = window.catalogReplies.find(reply => reply.args.categoryRef === 'other');
      window.catalogReplies = window.catalogReplies.filter(reply => reply !== newer);
      newer.reply();
    });
    await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:other' && window.FervoData.live.state().ref === 'fresh-two');
    await settlePlayback(page);
    const before = await playbackSnapshot(page);
    await page.evaluate(async fail => {
      window.catalogErrors = fail ? {'favorite.list': 'UNAVAILABLE'} : {};
      window.holdCatalog = false;
      window.catalogReplies.splice(0).forEach(reply => reply.reply());
      await window.referenceRecovery;
    }, fail);
    assert.deepEqual(await playbackSnapshot(page), before);
    assert.deepEqual(before.items, [['fresh-two', 's1']]);
    assert.equal(await page.locator('#channel-filter-2').getAttribute('aria-pressed'), 'true');
    assert.doesNotMatch(await page.locator('#notice').textContent(), /Список каналов обновлён|Не удалось выполнить действие/);
  });
}

test('changing filter before the delayed EPG error prevents recovery of the previous selection', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-channels').click();
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'one');
  await page.evaluate(() => {
    window.holdEpg = true;
    window.unknownRefs = ['two'];
    const data = window.FervoData, date = data.day(0, Date.now());
    window.oldGuideRequest = data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => error.code);
  });
  await page.waitForFunction(() => window.epgReplies.some(reply => reply.ref === 'two'));
  const presentations = await page.evaluate(() => window.requests.filter(r => r.op === 'player.present').length);
  await page.locator('#channel-filter-1').click();
  await page.waitForFunction(count => window.FervoData.live.currentFilter === 'favorites' &&
    window.requests.filter(r => r.op === 'player.present').length > count, presentations);
  await settlePlayback(page);
  const before = await playbackSnapshot(page);
  const reads = await page.evaluate(() => window.requests.filter(r => ['catalog.list', 'favorite.list'].includes(r.op)).length);
  await page.evaluate(async () => {
    window.holdEpg = false;
    window.epgReplies.splice(0).forEach(reply => reply.reply());
    await window.oldGuideRequest;
  });
  assert.deepEqual(await playbackSnapshot(page), before);
  assert.equal(await page.evaluate(() => window.requests.filter(r => ['catalog.list', 'favorite.list'].includes(r.op)).length), reads);
});

test('source replacement cancels an older reference recovery without publishing old-source rows', {timeout: 30000}, async t => {
  const page = await favoritePreview(t);
  await pendingRecovery(page);
  await page.evaluate(() => {
    const data = window.FervoData;
    data.live.invalidate();
    window.catalogRefs = ['new-source-channel'];
    window.catalogSource = 'new-source';
    window.categoryRows = [];
    window.newSourceRead = data.live.load('all');
  });
  await page.waitForFunction(() => window.catalogReplies.length === 3);
  await page.evaluate(async () => {
    window.catalogReplies.pop().reply();
    await window.newSourceRead;
  });
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'new-source-channel');
  await settlePlayback(page);
  const before = await playbackSnapshot(page);
  await page.evaluate(async () => {
    window.holdCatalog = false;
    window.catalogReplies.splice(0).forEach(reply => reply.reply());
    await window.referenceRecovery;
  });
  assert.deepEqual(await playbackSnapshot(page), before);
  assert.deepEqual(before.catalog, [['new-source-channel', 'new-source']]);
});

async function liveFixture() {
  const pending = [], changes = [], data = {catalogs: {channels: []}, item(kind, id) { return this.catalogs[kind].find(row => row.id === id); }};
  const api = {call(op, args) { return new Promise((resolve, reject) => pending.push({op, args, resolve, reject})); }};
  const live = require('../../api/live.js').create(data, api);
  create(data, api);
  const items = ['one', 'two'].map((ref, i) => ({ref, sourceId: 's' + i, title: ref, favorite: !i, favoriteGroup: ref}));
  const initial = live.load('all');
  pending[0].resolve({items, nextOffset: null}); pending[1].resolve({items: [], nextOffset: null}); await initial;
  const favorites = live.load('favorites');
  pending.at(-1).resolve({items: [items[0]], nextOffset: null}); await favorites;
  live.onChange(change => changes.push(change));
  return {pending, changes, data, live};
}

for (const fail of [false, true]) {
  test(`new search query discards ${fail ? 'failed' : 'successful'} older reference refresh`, async () => {
    const f = await liveFixture(), oldItems = f.live.items, oldCatalog = f.data.catalogs.channels;
    const refresh = f.live.refreshReferences(), reads = f.pending.slice(-2);
    const search = f.live.collect('search', 'new query');
    f.pending.at(-1).resolve({items: [{ref: 'search-new', sourceId: 'new-scope', title: 'Result'}], nextOffset: null});
    await search;
    if (fail) reads[0].reject(new Error('offline'));
    else reads[0].resolve({items: [{ref: 'old-ref', sourceId: 'old-scope', title: 'Old'}], nextOffset: null});
    reads[1].resolve({items: [], nextOffset: null});
    assert.equal(await refresh, undefined);
    assert.equal(f.live.items, oldItems); assert.equal(f.data.catalogs.channels, oldCatalog);
    assert.equal(f.live.currentFilter, 'favorites');
    assert.equal(f.live.collections.search.query, 'new query');
    assert.equal(f.live.collections.search.items[0].ref, 'search-new');
    assert.ok(f.changes.every(change => !change.references));
  });
}

test('new search request makes an older EPG UNKNOWN_REF irrelevant before the search response arrives', async () => {
  const f = await liveFixture(), notifications = [];
  f.data.guide.onChange(change => notifications.push(change));
  const epg = f.data.guide.load([f.data.item('channels', 'two')], 1000, 2000);
  const epgRequest = f.pending.at(-1);
  const search = f.live.collect('search', 'new query');
  const rejection = assert.rejects(epg, {code: 'UNKNOWN_REF'});
  epgRequest.reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await rejection;
  assert.deepEqual(notifications, []);
  f.pending.at(-1).resolve({items: [], nextOffset: null}); await search;
});

test('failed guide reference recovery can retry from the same guide without resending the expired ref', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await selectTwo(page);
  await page.evaluate(async () => {
    window.catalogRefs = ['new-one', 'new-two']; window.unknownRefs = ['two'];
    window.catalogErrors = {'catalog.list': 'UNAVAILABLE'};
    const data = window.FervoData, date = data.day(0, Date.now());
    await data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => error.code);
  });
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Не удалось выполнить действие'));
  const expiredReads = await page.evaluate(() => window.requests.filter(r => r.op === 'epg.window' && r.args.ref === 'two').length);
  await page.evaluate(() => { window.catalogErrors = {}; });
  await page.locator('#epg-retry').click();
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Список каналов обновлён'));
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'epg.window' && r.args.ref === 'two').length), expiredReads);
  await page.locator('#epg-channel').click();
  await page.locator('#guide-option-new-two').waitFor();
  assert.equal(await page.locator('#guide-option-two').count(), 0);
});

async function finishRecovery(page) {
  await page.evaluate(async () => {
    window.holdCatalog = false;
    window.catalogReplies.splice(0).forEach(reply => reply.reply());
    await window.referenceRecovery;
  });
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Список каналов обновлён'));
}

for (const empty of [false, true]) {
  test(`removed preview channel ${empty ? 'with empty selection closes the invisible session' : 'leaves only fresh watch controls'}`, {timeout: 30000}, async t => {
    const page = await favoritePreview(t);
    await page.evaluate(empty => {
      window.favoriteRefs = empty ? [] : ['fresh-one'];
      window.oldPreview = document.getElementById('preview');
    }, empty);
    const closes = await page.evaluate(() => window.requests.filter(r => r.op === 'player.close').length);
    await pendingRecovery(page, ['fresh-one', 'fresh-two']);
    await finishRecovery(page);
    await page.waitForFunction(() => window.FervoData.live.state().ref === null);
    assert.equal(await page.evaluate(() => window.oldPreview.isConnected), false);
    assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.close').length), closes + 1);
    if (empty) assert.equal(await page.locator('#preview').count(), 0);
    else {
      assert.equal(await page.locator('#preview-play').getAttribute('data-id'), 'fresh-one');
      await page.locator('#preview-play').click();
      await page.waitForFunction(() => window.FervoData.live.state().ref === 'fresh-one');
    }
  });
}

test('deleted full-screen channel lives only until Back; browser Forward cannot reopen its saved player', {timeout: 30000}, async t => {
  const page = await favoritePreview(t);
  await page.locator('#preview-guide').click();
  await page.locator('#guide-channel-one').focus();
  await page.keyboard.press('Enter');
  await page.waitForFunction(() => !document.getElementById('player').hidden && window.FervoData.live.state().ref === 'one');
  const state = await page.evaluate(() => window.FervoData.live.state());
  await page.evaluate(() => { window.favoriteRefs = ['fresh-one']; });
  await pendingRecovery(page, ['fresh-one', 'fresh-two']);
  await finishRecovery(page);
  assert.deepEqual(await page.evaluate(() => window.FervoData.live.state()), state, 'already open full player continues');
  assert.equal(await page.locator('#player').isVisible(), true);
  await page.locator('#player-back').click();
  await page.waitForFunction(() => document.getElementById('player').hidden && window.FervoData.live.state().ref === null);
  const opens = await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length);
  await page.goForward();
  assert.equal(await page.locator('#player').isVisible(), false);
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.open').length), opens);
});

test('guide opened from Favorites keeps the refreshed Favorites rows instead of the All catalog', {timeout: 30000}, async t => {
  const page = await favoritePreview(t);
  await page.locator('#preview-guide').click();
  assert.equal(await page.locator('.guide-channel-label').count(), 1);
  await pendingRecovery(page);
  await finishRecovery(page);
  assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'favorites');
  assert.equal(await page.locator('.guide-channel-label').count(), 1);
  await page.locator('#guide-channel-one').waitFor();
  assert.equal(await page.locator('#guide-channel-fresh-two').count(), 0);
});

test('reference refresh invalidates loaded Favorites and Search while retaining the search query', {timeout: 30000}, async t => {
  const page = await favoritePreview(t);
  await page.evaluate(async () => {
    window.favoriteRefs = ['one', 'two'];
    await window.FervoData.live.collect('favorites', '');
    await window.FervoData.live.collect('search', 'news');
    window.favoriteRefs = ['one'];
  });
  await pendingRecovery(page);
  await finishRecovery(page);
  assert.deepEqual(await page.evaluate(() => Object.values(window.FervoData.live.collections).map(cache => cache.items)), [[], []]);
  assert.equal(await page.evaluate(() => window.FervoData.live.collections.search.query), 'news');
  assert.equal(await page.evaluate(() => !!window.FervoData.item('channels', 'two')), false);
  await page.locator('#nav-favorites').click();
  await page.locator('#result-channels-one').waitFor();
  assert.equal(await page.locator('#result-channels-two').count(), 0);
  await page.locator('#nav-search').click();
  await page.locator('#search-input').fill('news');
  await page.locator('#result-channels-fresh-two').waitFor();
  assert.equal(await page.locator('#result-channels-two').count(), 0);
});

test('expired category is reissued for its source before refreshing guide rows', {timeout: 30000}, async t => {
  const page = await favoritePreview(t);
  await page.evaluate(() => { window.categoryRefs.other = ['two']; });
  await page.locator('#channel-filter-2').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:other' && window.FervoData.live.state().ref === 'two');
  await page.locator('#preview-guide').click();
  const oldRequests = await page.evaluate(() => window.requests.filter(r => r.args.categoryRef === 'other').length);
  await page.evaluate(() => {
    window.expiredCategories = ['other'];
    window.categoryRows = [
      {ref: 'wrong-source', sourceId: 's0', title: 'Other source'},
      {ref: 'renewed', sourceId: 's1', title: 'Other source'}
    ];
    window.categoryRefs = {'wrong-source': ['one'], renewed: ['fresh-two']};
  });
  await pendingRecovery(page);
  await finishRecovery(page);
  assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'category:renewed');
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.args.categoryRef === 'other').length), oldRequests);
  assert.equal(await page.locator('.guide-channel-label').count(), 1);
  await page.locator('#guide-channel-fresh-two').waitFor();
  assert.equal(await page.locator('#guide-channel-one').count(), 0);
});

for (const ambiguous of [false, true]) {
  test(`category reference recovery ${ambiguous ? 'rejects ambiguous identities instead of guessing' : 'reissues its selected page after a paged listing'}`, async () => {
    const f = await liveFixture();
    const old = {ref: 'expired', sourceId: 's0', title: 'Same title'};
    f.data.liveCategories = [old];
    const chosen = f.live.load('category:expired');
    await new Promise(setImmediate);
    assert.equal(f.pending.at(-1).op, 'catalog.categories');
    f.pending.at(-1).resolve({items: [old], nextOffset: null});
    await new Promise(setImmediate);
    f.pending.at(-1).resolve({items: [{ref: 'one', sourceId: 's0', title: 'Channel'}], nextOffset: null});
    await chosen;
    const start = f.pending.length, refresh = f.live.refreshReferences();
    const all = f.pending.slice(start).find(request => request.op === 'catalog.list');
    const categories = f.pending.slice(start).find(request => request.op === 'catalog.categories');
    const row = {ref: 'fresh-channel', sourceId: 's0', title: 'Channel'};
    all.resolve({items: [row], nextOffset: null});
    if (ambiguous) {
      categories.resolve({items: [{...old, ref: 'a'}, {...old, ref: 'b'}], nextOffset: null});
      const page = await refresh;
      assert.equal(page.categoryMissing, true);
      assert.deepEqual(f.live.items, []);
      assert.equal(f.pending.slice(start).filter(request => request.args.categoryRef).length, 0);
    } else {
      categories.resolve({items: [{...old, ref: 'wrong-source', sourceId: 's1'}], nextOffset: 100});
      await new Promise(setImmediate);
      assert.equal(f.pending.at(-1).args.offset, 100);
      f.pending.at(-1).resolve({items: [{...old, ref: 'listing-ref'}], nextOffset: null});
      await new Promise(setImmediate);
      assert.equal(f.pending.at(-1).op, 'catalog.categories');
      assert.equal(f.pending.at(-1).args.offset, 100);
      f.pending.at(-1).resolve({items: [{...old, ref: 'current-ref'}], nextOffset: null});
      await new Promise(setImmediate);
      assert.equal(f.pending.at(-1).args.categoryRef, 'current-ref');
      f.pending.at(-1).resolve({items: [row], nextOffset: null});
      await refresh;
      assert.equal(f.live.currentFilter, 'category:current-ref');
      assert.deepEqual(f.live.items.map(item => [item.ref, item.sourceId]), [['fresh-channel', 's0']]);
    }
  });
}

for (const name of ['favorites', 'search']) {
  test(`${name} read failure waits for explicit Retry rather than re-reading on render`, async () => {
    const f = await liveFixture(), query = name === 'search' ? 'news' : '';
    f.live.onChange(change => {
      if (change.collection === name) f.live.collect(name, query).catch(() => {});
    });
    const read = f.live.collect(name, query), requestCount = f.pending.length;
    f.pending.at(-1).reject(new Error('offline'));
    await assert.rejects(read, /offline/);
    assert.equal(f.pending.length, requestCount);
    const retry = f.live.collect(name, query, true);
    assert.equal(f.pending.length, requestCount + 1);
    f.pending.at(-1).resolve({items: [], nextOffset: null}); await retry;
  });
}

test('Favorites screen retries a refused read only after the user presses Retry', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  const before = await page.evaluate(() => window.requests.filter(r => r.op === 'favorite.list' && r.args.kind === 'live').length);
  await page.evaluate(() => { window.catalogErrors = {'favorite.list': 'UNAVAILABLE'}; });
  await page.locator('#nav-favorites').click();
  await page.locator('#collection-more').waitFor();
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'favorite.list' && r.args.kind === 'live').length), before + 1);
  await page.evaluate(() => { window.catalogErrors = {}; });
  await page.locator('#collection-more').click();
  await page.locator('#result-channels-one').waitFor();
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'favorite.list' && r.args.kind === 'live').length), before + 2);
});

test('late favorite confirmation survives reference cache replacement in the same source', async () => {
  const f = await liveFixture();
  const write = f.data.setFavorite('one', false), ack = f.pending.at(-1);
  const refresh = f.live.refreshReferences(), reads = f.pending.slice(-2);
  const row = {ref: 'one', sourceId: 's0', title: 'One', favorite: true, favoriteGroup: 'one'};
  reads[0].resolve({items: [row], nextOffset: null}); reads[1].resolve({items: [row], nextOffset: null});
  await refresh;
  ack.resolve(false); await write;
  assert.equal(f.data.item('channels', 'one').favorite, false);
  assert.equal(f.data.catalogs.channels[0].favorite, false);
});

test('favorite confirmation from a replaced source does not change the new source', async () => {
  const f = await liveFixture();
  const write = f.data.setFavorite('one', true), ack = f.pending.at(-1);
  f.live.invalidate();
  await new Promise(setImmediate);
  f.pending.find(request => request.op === 'player.close').resolve({ref: null, generation: 0});
  const start = f.pending.length, load = f.live.load('all');
  f.pending.slice(start).find(request => request.op === 'catalog.list').resolve({items: [
    {ref: 'one', sourceId: 'new-source', title: 'New', favorite: false, favoriteGroup: 'one'}], nextOffset: null});
  f.pending.slice(start).find(request => request.op === 'catalog.categories').resolve({items: [], nextOffset: null});
  await load;
  ack.resolve(true); await write;
  assert.equal(f.data.item('channels', 'one').favorite, false);
  assert.equal(f.data.item('channels', 'one').sourceId, 'new-source');
});

test('removing the pending preview also cancels its delayed open before it can present on an empty page', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.evaluate(() => { window.holdPlayerOpen = true; });
  await page.locator('#nav-channels').click();
  await page.waitForFunction(() => window.playerReplies.length > 0);
  assert.equal(await page.evaluate(() => window.FervoData.live.state().ref), null);
  await page.evaluate(() => {
    window.catalogRefs = []; window.unknownRefs = ['two'];
    const data = window.FervoData, date = data.day(0, Date.now()), refresh = data.live.refreshReferences;
    data.live.refreshReferences = function () { window.referenceRecovery = refresh.apply(this, arguments); return window.referenceRecovery; };
    data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => error.code);
  });
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Список каналов обновлён'));
  assert.equal(await page.locator('#preview').count(), 0);
  await page.evaluate(() => { window.holdPlayerOpen = false; window.playerReplies.splice(0).forEach(reply => reply()); });
  await page.waitForFunction(() => window.requests.some(r => r.op === 'player.close') && window.FervoData.live.state().ref === null);
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.op === 'player.present').length), 0);
});

function categoryFixture(channelCount = 1, categoryCount = 2100) {
  const registry = new Map(), identities = new Map(), removed = new Set(), calls = [], titles = new Map(), pending = [];
  const hold = {offset: null}, size = {value: categoryCount};
  let serial = 0;
  const fail = {category: false};
  const data = {catalogs: {channels: []}, item(kind, id) { return this.catalogs[kind].find(row => row.id === id); }};
  const live = require('../../api/live.js').create(data, {async call(op, args) {
    calls.push({op, args});
    if (op === 'catalog.categories') {
      const available = Array.from({length: size.value}, (_, i) => i).filter(i => !removed.has(i));
      const offset = args.offset || 0, end = offset + (args.limit || 100);
      const page = {items: available.slice(offset, end).map(i => {
        let ref = identities.get(i);
        if (!registry.has(ref)) {
          ref = 'category-' + (++serial); identities.set(i, ref); registry.set(ref, i);
          if (registry.size > 2048) registry.delete(registry.keys().next().value);
        }
        return {ref, sourceId: 'source', title: titles.get(i) || 'Category ' + i};
      }), nextOffset: end < available.length ? end : null};
      if (offset === hold.offset) { hold.offset = null; return new Promise(resolve => pending.push(() => resolve(page))); }
      return page;
    }
    let index = 0;
    if (args.categoryRef && fail.category) throw new Error('offline');
    if (args.categoryRef) {
      if (!registry.has(args.categoryRef)) throw Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'});
      index = registry.get(args.categoryRef);
    }
    const offset = args.offset || 0, end = offset + (args.limit || 100);
    return {items: Array.from({length: channelCount}, (_, i) => ({
      ref: 'channel-' + index + (channelCount > 1 ? '-' + i : ''), sourceId: 'source', title: 'Channel'
    })).slice(offset, end), nextOffset: end < channelCount ? end : null};
  }});
  return {data, live, registry, removed, calls, fail, titles, hold, pending, size};
}

test('2100 visible categories renew an evicted reference from its page before opening', async () => {
  const f = categoryFixture(); await f.live.load('all');
  while (f.live.nextCategory !== null) await f.live.moreCategories();
  assert.equal(f.data.liveCategories.length, 2100);
  const expired = f.data.liveCategories[0].ref;
  assert.equal(f.registry.has(expired), false);
  await f.live.load('category:' + expired);
  assert.equal(f.live.items[0].ref, 'channel-0');
  assert.notEqual(f.live.currentFilter, 'category:' + expired);
  assert.equal(f.calls.filter(call => call.op === 'catalog.list' && call.args.categoryRef === expired).length, 0);
  await f.live.load(f.live.currentFilter);
  assert.ok(f.data.liveCategories.some(row => 'category:' + row.ref === f.live.currentFilter), 'renewed selection matches its displayed category');
});

test('a removed category becomes a reference-free missing selection and refresh cannot send the old ref', async () => {
  const f = categoryFixture(); await f.live.load('all');
  const ref = f.data.liveCategories[0].ref;
  await f.live.load('category:' + ref);
  const chosen = f.live.currentFilter.slice(9);
  f.removed.add(0);
  const start = f.calls.length;
  await f.live.load(f.live.currentFilter);
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.deepEqual(f.live.items, []);
  await f.live.load(f.live.currentFilter);
  assert.equal(f.calls.slice(start).filter(call => call.args.categoryRef === chosen).length, 0);
});

test('historical Favorites guide is re-read to its old depth outside the loaded All pages', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  const refs = await page.evaluate(async () => {
    const favorites = Array.from({length: 120}, (_, i) => 'favorite-' + i);
    window.pagedCatalog = true;
    window.catalogRefs = ['one', 'two', ...Array.from({length: 148}, (_, i) => 'ordinary-' + i), ...favorites];
    window.favoriteRefs = favorites;
    await window.FervoData.live.load('all');
    return window.catalogRefs.map(ref => ref === 'two' ? 'fresh-two' : ref);
  });
  await page.locator('#nav-channels').click();
  await page.locator('#channel-filter-1').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'favorites');
  await page.locator('#live-more').click();
  await page.waitForFunction(() => window.FervoData.live.items.length === 120);
  await page.locator('#preview-guide').click();
  await page.locator('#guide-channel-favorite-119').focus();
  await page.keyboard.press('ArrowRight');
  await page.locator('#nav-channels').click();
  await page.locator('#channel-filter-0').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'all');
  await settlePlayback(page);
  await pendingRecovery(page, refs);
  await finishRecovery(page);
  assert.equal(await page.evaluate(() => window.FervoData.catalogs.channels.length), 100);
  await page.goBack();
  assert.equal(await page.locator('.guide-channel-label').count(), 120);
  await page.locator('#guide-channel-favorite-119').focus();
  await page.keyboard.press('Enter');
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'favorite-119');
});

test('late successful Favorite shows both the notice and selected heart after reference refresh', {timeout: 30000}, async t => {
  const page = await site(t, 'mobile');
  await page.evaluate(async () => { window.favoriteRefs = []; await window.FervoData.live.load('all'); });
  await page.locator('#nav-channels').click();
  assert.equal(await page.locator('#ch-favorite-one').getAttribute('aria-pressed'), 'false');
  await page.evaluate(() => { window.holdFavorite = true; });
  await page.locator('#ch-favorite-one').click();
  await page.waitForFunction(() => window.favoriteReplies.length === 1);
  await page.evaluate(() => {
    window.catalogRefs = ['one', 'fresh-two']; window.unknownRefs = ['two'];
    const data = window.FervoData, date = data.day(0, Date.now());
    data.guide.load([data.item('channels', 'two')], date.start, date.end, true).catch(error => error.code);
  });
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Список каналов обновлён'));
  await page.evaluate(() => {
    window.favoriteRefs = ['one']; window.holdFavorite = false;
    window.favoriteReplies.splice(0).forEach(reply => reply());
  });
  await page.waitForFunction(() => document.getElementById('notice').textContent.includes('Добавлено в избранное'));
  assert.equal(await page.locator('#ch-favorite-one').getAttribute('aria-pressed'), 'true');
  assert.equal(await page.evaluate(() => window.FervoData.item('channels', 'one').favorite), true);
});

test('removing a category during More clears its old 100 rows and finishes pagination', async () => {
  const f = categoryFixture(150); await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  assert.equal(f.live.items.length, 100); assert.equal(f.live.hasMore(), true);
  f.removed.add(0);
  await f.live.more();
  assert.deepEqual(f.live.items, []);
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.equal(f.live.hasMore(), false);
});

test('category identity survives a renewed ref followed by a failed channel read and retry', async () => {
  const f = categoryFixture(1, 2); await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  const old = f.live.currentFilter;
  f.registry.clear(); f.fail.category = true;
  await assert.rejects(f.live.load(f.live.currentFilter), /offline/);
  assert.equal(f.live.currentFilter, old);
  f.fail.category = false;
  await f.live.load(f.live.currentFilter);
  assert.notEqual(f.live.currentFilter, 'category:missing');
  assert.equal(f.live.items[0].ref, 'channel-0');
  assert.ok(f.data.liveCategories.some(row => 'category:' + row.ref === f.live.currentFilter));
});

test('101-category UI keeps the last category when removing its neighbour moves it to the previous page', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  await page.evaluate(async () => {
    window.pagedCategories = true;
    window.categoryRows = Array.from({length: 101}, (_, i) => ({ref: 'cat-' + i, sourceId: 's1', title: 'Category ' + i}));
    window.categoryRefs = {'cat-100': ['two']};
    await window.FervoData.live.load('all');
  });
  await page.locator('#nav-channels').click();
  await page.locator('#live-categories-more').click();
  await page.locator('[data-action="filter"][data-value="category:cat-100"]').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:cat-100' && window.FervoData.live.state().ref === 'two');
  await settlePlayback(page);
  await page.evaluate(() => {
    window.categoryRows.shift();
    const load = window.FervoData.live.load;
    window.FervoData.live.load = function () { window.lastListRead = load.apply(this, arguments); return window.lastListRead; };
  });
  await page.locator('#live-refresh').click();
  await page.evaluate(() => window.lastListRead);
  await settlePlayback(page);
  assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'category:cat-100');
  await page.locator('#ch-two').waitFor();
  assert.equal(await page.locator('[data-action="filter"][data-value="category:cat-100"]').getAttribute('aria-pressed'), 'true');
});

test('historical category guide reloads its own rows outside All after the category ref changes', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  const refs = await page.evaluate(async () => {
    const target = Array.from({length: 20}, (_, i) => 'target-' + i);
    window.pagedCatalog = true; window.catalogSource = 'operator';
    window.catalogRefs = ['one', 'two', ...Array.from({length: 148}, (_, i) => 'ordinary-' + i), ...target];
    window.categoryRows = [{ref: 'target-category', sourceId: 'operator', title: 'Target'}];
    window.categoryRefs = {'target-category': target};
    await window.FervoData.live.load('all');
    return window.catalogRefs.map(ref => ref === 'two' ? 'fresh-two' : ref);
  });
  await page.locator('#nav-channels').click();
  await page.locator('[data-action="filter"][data-value="category:target-category"]').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:target-category' && window.FervoData.live.state().ref === 'target-0');
  await settlePlayback(page);
  await page.locator('#preview-guide').click();
  assert.equal(await page.locator('.guide-channel-label').count(), 20);
  await page.locator('#nav-channels').click();
  await page.locator('#channel-filter-0').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'all');
  await settlePlayback(page);
  const oldReads = await page.evaluate(() => window.requests.filter(r => r.args.categoryRef === 'target-category').length);
  await page.evaluate(() => {
    window.expiredCategories = ['target-category'];
    window.categoryRows = [{ref: 'renewed-target', sourceId: 'operator', title: 'Target'}];
    window.categoryRefs = {'renewed-target': Array.from({length: 20}, (_, i) => 'target-' + i)};
  });
  await pendingRecovery(page, refs);
  await finishRecovery(page);
  assert.equal(await page.evaluate(() => window.FervoData.catalogs.channels.length), 100);
  assert.equal(await page.evaluate(() => window.FervoData.live.currentFilter), 'all');
  assert.equal(await page.evaluate(() => window.requests.filter(r => r.args.categoryRef === 'target-category').length), oldReads);
  await page.goBack();
  assert.equal(await page.locator('.guide-channel-label').count(), 20);
  await page.locator('#guide-channel-target-19').focus();
  await page.keyboard.press('Enter');
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'target-19');
});

test('removing one of two same-title categories cannot append the surviving category channels', async () => {
  const f = categoryFixture(150, 2);
  f.titles.set(0, 'Sport'); f.titles.set(1, 'Sport');
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  assert.equal(f.live.items.length, 100);
  f.removed.add(0);
  await f.live.more();
  assert.deepEqual(f.live.items, []);
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.equal(f.live.hasMore(), false);
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  assert.ok(f.live.items.every(row => row.ref.startsWith('channel-1-')));
});

test('successful category renewal keeps its confirmed ref when a same-title category appears', async () => {
  const f = categoryFixture(1, 2); f.titles.set(0, 'Sport');
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  const old = f.live.currentFilter;
  f.registry.clear();
  await f.live.load(f.live.currentFilter);
  assert.notEqual(f.live.currentFilter, old);
  assert.equal(f.live.guideSelection().category.ref, f.live.currentFilter.slice(9));
  f.titles.set(1, 'Sport');
  await f.live.load(f.live.currentFilter);
  assert.equal(f.live.items[0].ref, 'channel-0');
  assert.equal(f.live.guideSelection().category.unique, false);
});

test('full category publication discards a late More categories page', async () => {
  const f = categoryFixture(150, 202); await f.live.load('all');
  const removed = f.data.liveCategories[0].ref;
  f.removed.add(0);
  const reading = f.live.load('category:' + removed);
  f.hold.offset = 100;
  const categories = f.live.moreCategories();
  assert.equal(f.pending.length, 1);
  await reading;
  assert.equal(f.data.liveCategories.length, 201);
  f.pending.shift()(); await categories;
  assert.equal(f.data.liveCategories.length, 201);
  assert.equal(new Set(f.data.liveCategories.map(row => row.ref)).size, 201);
  assert.equal(f.live.nextCategory, null);
});

test('historical All guide retains its 150th channel after a first-page reload and reference recovery', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  const refs = await page.evaluate(async () => {
    window.pagedCatalog = true;
    window.catalogRefs = ['one', 'two', ...Array.from({length: 148}, (_, i) => 'channel-' + i)];
    await window.FervoData.live.load('all'); await window.FervoData.live.more();
    return window.catalogRefs.map(ref => ref === 'two' ? 'fresh-two' : ref);
  });
  await page.locator('#nav-channels').click();
  await page.locator('#ch-channel-147').focus();
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'channel-147');
  await settlePlayback(page);
  await page.locator('#preview-guide').click();
  assert.equal(await page.locator('.guide-channel-label').count(), 150);
  await page.locator('#nav-channels').click();
  await page.evaluate(() => window.FervoData.live.load('all'));
  assert.equal(await page.evaluate(() => window.FervoData.catalogs.channels.length), 100);
  await page.locator('#channel-filter-1').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'favorites');
  await settlePlayback(page);
  await pendingRecovery(page, refs); await finishRecovery(page);
  await page.goBack();
  assert.equal(await page.locator('.guide-channel-label').count(), 150);
  await page.locator('#guide-channel-channel-147').focus();
  await page.keyboard.press('Enter');
  await page.waitForFunction(() => window.FervoData.live.state().ref === 'channel-147');
});

test('same-title category on an unseen page cannot replace the deleted selection during More', async () => {
  const f = categoryFixture(150, 101);
  f.titles.set(99, 'Sport'); f.titles.set(100, 'Sport');
  await f.live.load('all');
  assert.equal(f.data.liveCategories.length, 100);
  await f.live.load('category:' + f.data.liveCategories[99].ref);
  assert.notEqual(f.live.guideSelection().category.unique, true);
  f.removed.add(99);
  await f.live.more();
  assert.deepEqual(f.live.items, []);
  assert.equal(f.live.hasMore(), false);
  assert.equal(f.live.currentFilter, 'category:missing');
});

test('complete catalog with the same surviving ref clears ambiguity before later renewal and More', async () => {
  const f = categoryFixture(150, 2);
  f.titles.set(0, 'Sport'); f.titles.set(1, 'Sport');
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  const selected = f.live.currentFilter;
  assert.equal(f.live.guideSelection().category.unique, false);
  f.removed.add(1);
  await f.live.load(selected);
  assert.equal(f.live.currentFilter, selected);
  assert.equal(f.live.guideSelection().category.unique, true);
  f.registry.clear();
  await f.live.more();
  assert.notEqual(f.live.currentFilter, selected);
  assert.equal(f.live.items.length, 150);
  assert.ok(f.live.items.every(row => row.ref.startsWith('channel-0-')));
});

test('a newly paged catalog clears the old uniqueness proof after confirming the current ref', async () => {
  const f = categoryFixture(150, 2); f.titles.set(0, 'Sport');
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  assert.equal(f.live.guideSelection().category.unique, true);
  f.size.value = 101; f.titles.set(100, 'Sport');
  await f.live.load(f.live.currentFilter);
  assert.equal(f.live.guideSelection().category.unique, null);
  f.removed.add(0);
  await f.live.more();
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.deepEqual(f.live.items, []);
});

test('UI More does not mix Sport categories across the first page boundary', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  await page.evaluate(async () => {
    window.pagedCategories = true; window.pagedCatalog = true;
    window.categoryRows = Array.from({length: 101}, (_, i) => ({ref: 'cat-' + i, sourceId: 'operator', title: i >= 99 ? 'Sport' : 'Category ' + i}));
    const first = Array.from({length: 150}, (_, i) => 'first-' + i);
    const second = Array.from({length: 150}, (_, i) => 'second-' + i);
    window.catalogRefs = [...first, ...second]; window.catalogSource = 'operator';
    window.categoryRefs = {'cat-99': first, 'cat-100': second};
    await window.FervoData.live.load('all');
  });
  await page.locator('#nav-channels').click();
  assert.equal(await page.locator('[data-action="filter"][data-value="category:cat-100"]').count(), 0);
  await page.locator('[data-action="filter"][data-value="category:cat-99"]').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:cat-99' && window.FervoData.live.items.length === 100);
  await page.evaluate(() => { window.categoryRows = window.categoryRows.filter(row => row.ref !== 'cat-99'); });
  await page.locator('#live-more').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:missing');
  assert.equal(await page.evaluate(() => window.FervoData.live.items.length), 0);
  assert.equal(await page.locator('#live-more').count(), 0);
  assert.equal(await page.locator('#ch-first-0').count(), 0);
  await page.locator('[data-action="filter"][data-value="category:cat-100"]').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:cat-100');
  assert.equal(await page.evaluate(() => window.FervoData.live.items.every(row => row.ref.startsWith('second-'))), true);
});

for (const duplicate of [100, 2099]) {
  test(`2100 categories with duplicate Sport at ${duplicate + 1} read the confirmed category before any full scan`, async () => {
    const f = categoryFixture(150, 2100);
    f.titles.set(0, 'Sport'); f.titles.set(duplicate, 'Sport');
    await f.live.load('all');
    assert.equal(f.data.liveCategories.length, 100);
    const ref = f.data.liveCategories[0].ref, start = f.calls.length;
    await f.live.load('category:' + ref);
    assert.equal(f.live.items.length, 100);
    assert.equal(f.live.currentFilter, 'category:' + ref);
    assert.equal(f.live.guideSelection().category.unique, null);
    assert.equal(f.registry.has(ref), true);
    await f.live.more();
    assert.equal(f.live.items.length, 150);
    assert.ok(f.live.items.every(row => row.ref.startsWith('channel-0-')));
    assert.equal(f.calls.slice(start).some(call => call.op === 'catalog.categories' && call.args.offset > 0), false);
    assert.deepEqual(f.calls.slice(start).filter(call => call.op === 'catalog.list').map(call =>
      [call.args.categoryRef, call.args.offset]), [[ref, 0], [ref, 100]]);
  });
}

test('an expired ref with unknown original uniqueness cannot be replaced by title', async () => {
  const f = categoryFixture(150, 2100);
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  assert.equal(f.live.guideSelection().category.unique, null);
  f.registry.clear();
  const start = f.calls.length;
  await f.live.load(f.live.currentFilter);
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.deepEqual(f.live.items, []);
  assert.equal(f.calls.slice(start).some(call => call.op === 'catalog.list' && call.args.categoryRef), false);
});

test('a failed category read clears the current uniqueness proof before retry after deletion', async () => {
  const f = categoryFixture(150, 2); f.titles.set(0, 'Sport');
  await f.live.load('all');
  await f.live.load('category:' + f.data.liveCategories[0].ref);
  const selected = f.live.guideSelection().category, chosen = f.live.currentFilter;
  assert.equal(selected.unique, true);
  f.size.value = 2100; f.titles.set(100, 'Sport'); f.fail.category = true;
  await assert.rejects(f.live.load(chosen), /offline/);
  assert.equal(f.live.currentFilter, chosen);
  assert.equal(f.live.items.length, 100);
  assert.equal(f.live.guideSelection().category, selected);
  assert.equal(selected.unique, null);
  f.removed.add(0); f.fail.category = false;
  const start = f.calls.length;
  await f.live.load(chosen);
  assert.equal(f.live.currentFilter, 'category:missing');
  assert.deepEqual(f.live.items, []);
  assert.equal(f.live.hasMore(), false);
  assert.equal(f.calls.slice(start).some(call => call.op === 'catalog.list' && call.args.categoryRef), false);
});

test('UI failed Refresh followed by deletion cannot select the Sport on the next page', {timeout: 30000}, async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').click();
  await page.evaluate(async () => {
    window.pagedCategories = true; window.pagedCatalog = true; window.catalogSource = 'operator';
    window.categoryRows = [{ref: 'cat-0', sourceId: 'operator', title: 'Sport'}, {ref: 'cat-1', sourceId: 'operator', title: 'Other'}];
    const first = Array.from({length: 150}, (_, i) => 'first-' + i);
    const second = Array.from({length: 150}, (_, i) => 'second-' + i);
    window.catalogRefs = [...first, ...second]; window.categoryRefs = {'cat-0': first, 'cat-100': second};
    await window.FervoData.live.load('all');
  });
  await page.locator('#nav-channels').click();
  await page.locator('[data-action="filter"][data-value="category:cat-0"]').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:cat-0' && window.FervoData.live.items.length === 100);
  await settlePlayback(page);
  assert.equal(await page.evaluate(() => window.FervoData.live.guideSelection().category.unique), true);
  await page.evaluate(() => {
    window.categoryRows = Array.from({length: 2100}, (_, i) => ({ref: 'cat-' + i, sourceId: 'operator', title: i === 0 || i === 100 ? 'Sport' : 'Category ' + i}));
    window.catalogErrors = {'catalog.list': 'UNAVAILABLE'};
  });
  await page.locator('#live-refresh').click();
  await page.waitForFunction(() => window.FervoData.live.readError);
  assert.equal(await page.evaluate(() => window.FervoData.live.guideSelection().category.unique), null);
  await page.evaluate(() => { window.categoryRows.shift(); window.catalogErrors = {}; });
  await page.locator('#live-refresh').click();
  await page.waitForFunction(() => window.FervoData.live.currentFilter === 'category:missing');
  assert.equal(await page.evaluate(() => window.FervoData.live.items.length), 0);
  assert.equal(await page.locator('#ch-second-0').count(), 0);
  assert.equal(await page.locator('#live-more').count(), 0);
});
