'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {create} = require('../../api/library.js');
const {create: liveCreate} = require('../../api/live.js');
const fs = require('node:fs/promises');
const path = require('node:path');
const {chromium} = require('playwright');
const page = (items, nextOffset = null) => ({items, nextOffset});
const movie = ref => ({ref, kind: 'movie', sourceId: 'source', title: 'Same title', category: 'Drama', favorite: false,
  progress: {positionMs: 20000, durationMs: 600000, watched: false}});
const show = {ref: 'show-ref', kind: 'series', sourceId: 'source', title: 'Series', favorite: false};
const episode = (ref, season, number, positionMs) => ({ref, kind: 'episode', sourceId: 'source', title: 'Episode ' + number,
  season, episode: number, durationMs: 600000, progress: {positionMs, durationMs: 600000, watched: false}});
function fixture(call) {
  const data = {catalogs: {movies: [], series: [], channels: []}, item() {}, setFavorite() { throw new Error('live only'); }};
  const library = create(data, {call: async (op, args) => call(op, args)});
  return {data, library};
}

test('filter and paging preserve exact refs and empty results', async () => {
  const calls = [];
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'catalog.categories') return page([{ref: 'category-ref', title: 'Drama'}]);
    if (args.categoryRef) return page([]);
    return args.offset ? page([movie('second')]) : page([movie('first')], 1);
  });
  await f.library.ensure('movies');
  await f.library.more('movies');
  assert.deepEqual(f.data.catalogs.movies.map(r => r.ref), ['first', 'second']);
  assert.equal(f.library.positions['movies:first'].position, 20);
  await f.library.load('movies', 'category:category-ref');
  assert.deepEqual(calls.at(-1), {op: 'catalog.list', args: {kind: 'movie', offset: 0, limit: 100, categoryRef: 'category-ref'}});
  assert.deepEqual(f.data.catalogs.movies, []);
  assert.equal(f.library.sections.movies.next, null);
});

test('equal movie titles keep separate categories by ref through category filters', async () => {
  const first = {...movie('same-a'), category: 'Shelf A'};
  const second = {...movie('same-b'), category: 'Shelf B'};
  const f = fixture((op, args) => {
    assert.equal(op, 'catalog.list');
    return page(args.categoryRef === 'shelf-a' ? [first] : args.categoryRef === 'shelf-b' ? [second] : [first, second]);
  });
  await f.library.load('movies');
  const [a, b] = f.data.catalogs.movies;
  assert.notStrictEqual(a, b);
  assert.equal(a.title, b.title);
  assert.equal(a.genre, 'Shelf A');
  assert.equal(b.genre, 'Shelf B');
  await f.library.load('movies', 'category:shelf-b');
  assert.deepEqual(f.data.catalogs.movies.map(row => row.ref), ['same-b']);
  assert.strictEqual(f.data.item('movies', 'same-b'), b);
  assert.equal(f.data.item('movies', 'same-a').category, 'Shelf A');
  await f.library.load('movies', 'category:shelf-a');
  assert.deepEqual(f.data.catalogs.movies.map(row => row.ref), ['same-a']);
  assert.strictEqual(f.data.item('movies', 'same-a'), a);
  assert.equal(f.data.item('movies', 'same-b').category, 'Shelf B');
  await f.library.load('movies');
  assert.deepEqual(f.data.catalogs.movies.map(row => [row.ref, row.genre]), [['same-a', 'Shelf A'], ['same-b', 'Shelf B']]);
});

test('two episodes have independent refs and progress; completion uses the core response', async () => {
  const calls = [], progress = {};
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'catalog.list') return page([show]);
    if (op === 'catalog.episodes') return args.offset ? page([episode('ep-2', 2, 1, 60000)]) : page([episode('ep-1', 2, 1, 20000)], 1);
    if (op === 'position.get') { progress[args.ref] = args; return {positionMs: 0, durationMs: 600000, watched: true}; }
    if (op === 'favorite.set') return true;
  });
  await f.library.load('series');
  await f.library.episodes(show.ref);
  await f.library.episodes(show.ref, true);
  const series = f.data.item('series', show.ref);
  assert.deepEqual(series.seasons[0].episodes.map(r => r.ref), ['ep-1', 'ep-2']);
  await f.library.readPosition('ep-2');
  assert.equal(f.library.positions['episode:ep-1'].position, 20);
  assert.deepEqual(f.library.positions['episode:ep-2'], {position: 0, duration: 600, complete: true});
  assert.equal(progress['ep-1'], undefined);
  assert.deepEqual(progress['ep-2'], {ref: 'ep-2'});
  await f.data.setFavorite(show.ref, true);
  assert.equal(series.favorite, true);
});

test('late pages cannot replace a new filter or reintroduce a removed source', async () => {
  const pending = [];
  const f = fixture((op, args) => new Promise((resolve, reject) => pending.push({op, args, resolve, reject})));
  const first = f.library.load('movies'); pending[0].resolve(page([movie('old')], 1)); await first;
  const late = f.library.more('movies');
  const filtered = f.library.load('movies', 'category:new');
  pending[2].resolve(page([movie('filtered')])); await filtered;
  pending[1].resolve(page([movie('late')])); await late;
  assert.deepEqual(f.data.catalogs.movies.map(r => r.ref), ['filtered']);
  const failed = f.library.load('movies', 'category:offline');
  pending[3].reject(new Error('offline')); await assert.rejects(failed, /offline/);
  assert.deepEqual(f.data.catalogs.movies.map(r => r.ref), ['filtered']);
  assert.equal(f.library.sections.movies.filter, 'category:new');
  const removed = f.library.load('movies'); f.library.invalidate();
  pending[4].resolve(page([movie('removed')])); await removed;
  assert.deepEqual(f.data.catalogs.movies, []);
  assert.equal(f.data.item('movies', 'removed'), undefined);
});

test('malformed pagination is retryable without losing cached rows', async () => {
  let bad = false;
  const f = fixture(() => bad ? page([movie('bad')], 0) : page([movie('good')]));
  await f.library.load('movies'); bad = true;
  await assert.rejects(f.library.load('movies'), /INVALID_PAGE/);
  assert.equal(f.library.sections.movies.pending, null);
  assert.equal(f.data.catalogs.movies[0].ref, 'good');
});

test('player receives the episode ref and UNKNOWN_REF never starts a replacement or loads live data', async () => {
  const calls = [];
  const data = {catalogs: {channels: []}, item() {}};
  const api = {call: async (op, args) => {
    calls.push({op, args});
    throw Object.assign(new Error('gone'), {code: 'UNKNOWN_REF'});
  }};
  liveCreate(data, api);
  const library = create(data, api);
  await assert.rejects(library.open('ep-2', {x: 0, y: 0, width: 1, height: 1}, false), {code: 'UNKNOWN_REF'});
  assert.deepEqual(calls, [{op: 'player.open', args: {ref: 'ep-2', muted: false}}, {op: 'player.close', args: undefined}]);
});

test('a late UNKNOWN_REF cannot reload a filter selected after playback began', async () => {
  const calls = [];
  const f = fixture((op, args) => {
    calls.push({op, args});
    return page([movie(args.categoryRef ? 'new' : 'old')]);
  });
  await f.library.load('movies');
  let reject;
  f.data.live = {open() { return new Promise((resolve, fail) => { reject = fail; }); }};
  const opening = f.library.open('old', {}, false);
  const failure = assert.rejects(opening, {code: 'UNKNOWN_REF'});
  await f.library.load('movies', 'category:changed');
  reject(Object.assign(new Error('gone'), {code: 'UNKNOWN_REF'}));
  await failure;
  assert.deepEqual(f.data.catalogs.movies.map(row => row.ref), ['new']);
  assert.equal(calls.length, 2);
});

async function androidFiles() {
  const host = await fs.readFile(path.resolve(__dirname, '../../../platforms/android/src/main/java/app/iptvplayer/web/DesignActivity.kt'), 'utf8');
  const list = /private val files by lazy\s*\{\s*setOf\(([\s\S]*?)\)\s*\+/.exec(host);
  assert.ok(list, 'read the Android document allowlist');
  return new Set([...list[1].matchAll(/"([^"\n]+)"/g)].map(match => match[1]));
}

test('Android WebView allows every local script referenced by index.html', async () => {
  const allowed = await androidFiles();
  const index = await fs.readFile(path.resolve(__dirname, '../../index.html'), 'utf8');
  for (const match of index.matchAll(/<script src="([^"?]+)[^"]*"/g)) assert.ok(allowed.has(match[1]), 'WebView must serve ' + match[1]);
});

test('UNKNOWN_REF refreshes its catalogue and keeps playback closed until a new action', async () => {
  const calls = [];
  const data = {catalogs: {channels: [], movies: [], series: []}, item() {}};
  let stale = false;
  const api = {call: async (op, args) => {
    calls.push({op, args});
    if (op === 'catalog.list') return args.offset ? page([movie(stale ? 'replacement' : 'old')]) : page(Array.from({length: 100}, (_, i) => movie((stale ? 'new-' : 'prefix-') + i)), 100);
    if (op === 'player.open') { stale = true; throw Object.assign(new Error('gone'), {code: 'UNKNOWN_REF'}); }
    if (op === 'player.close') return {ref: null, generation: 0};
    assert.fail(op);
  }};
  liveCreate(data, api); const library = create(data, api);
  await library.load('movies'); await library.more('movies');
  await assert.rejects(library.open('old', {}, false), {code: 'UNKNOWN_REF'});
  assert.equal(data.catalogs.movies.length, 101);
  assert.equal(data.catalogs.movies[0].ref, 'new-0');
  assert.equal(data.catalogs.movies[100].ref, 'replacement');
  assert.equal(data.item('movies', 'old'), undefined);
  assert.equal(calls.filter(call => call.op === 'player.open').length, 1);
  assert.deepEqual(calls.filter(call => call.op === 'catalog.list').map(call => call.args.offset), [0, 100, 0, 100]);
});

test('a removed series refreshes its original catalogue instead of retrying the same parent ref', async () => {
  const calls = [];
  let removed = false;
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'catalog.list') return page(removed ? [] : [show]);
    if (op === 'catalog.episodes') { removed = true; throw Object.assign(new Error('gone'), {code: 'UNKNOWN_REF'}); }
    assert.fail(op);
  });
  await f.library.load('series');
  await assert.rejects(f.library.episodes(show.ref), {code: 'UNKNOWN_REF'});
  assert.deepEqual(f.data.catalogs.series, []);
  assert.equal(f.data.item('series', show.ref), undefined);
  assert.deepEqual(calls.map(call => call.op), ['catalog.list', 'catalog.episodes', 'catalog.list']);
});

for (const mode of ['mobile', 'tv']) test('season → episode → Back restores season and row (' + mode + ')', async t => {
  const browser = await chromium.launch({headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(() => browser.close());
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  const root = path.resolve(__dirname, '../..');
  const allowed = await androidFiles();
  const mime = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff'};
  await context.route('http://fervo.test/**', async route => {
    const url = new URL(route.request().url());
    const asset = decodeURIComponent(url.pathname).slice(1);
    if (!allowed.has(asset) && !asset.startsWith('assets/')) { await route.fulfill({status: 403, body: ''}); return; }
    const file = path.join(root, asset);
    assert.ok(file.startsWith(root + path.sep));
    await route.fulfill({body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream'});
  });
  const browserPage = await context.newPage();
  browserPage.setDefaultTimeout(5000);
  const errors = []; browserPage.on('pageerror', error => errors.push(error.message));
  await browserPage.goto('http://fervo.test/index.html?host=android&mode=' + mode);
  await browserPage.evaluate(({movie, show, episodes}) => {
    const port = new MessageChannel();
    const host = window.testHost = {calls: [], removed: [], movies: [movie], shows: [show], episodes: episodes,
      positions: Object.fromEntries([[movie.ref, movie.progress], ...episodes.map(e => [e.ref, e.progress])]), state: {ref: null, generation: 0}};
    function save() {
      if (host.state.ref && !host.removed.includes(host.state.ref) && host.positions[host.state.ref]) host.positions[host.state.ref] = {
        positionMs: host.state.positionMs, durationMs: host.state.durationMs, watched: false};
    }
    port.port1.onmessage = event => {
      if (event.data === 'fervo-design-ready-v1') return;
      const request = JSON.parse(event.data), {op, args} = request;
      host.calls.push(request);
      if (host.removed.includes(args.ref)) {
        port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: 'UNKNOWN_REF'})); return;
      }
      let value;
      const page = items => ({items, nextOffset: null});
      if (op === 'source.state') value = {configured: true, cached: true, pending: false, items: [], selected: null};
      else if (op === 'settings.get') value = {values: {theme: 'graphite', shadows: true, muted: false, cover: false},
        about: {version: 'test', build: 1, debug: true, author: 'test', repository: 'https://github.com/Divarion-D/FervoTV'}};
      else if (op === 'catalog.categories') value = page(args.kind === 'movie' ? [{ref: 'cat', title: 'Drama'}] : []);
      else if (op === 'catalog.list') value = page(args.kind === 'movie' ? (args.categoryRef ? [] : host.movies) : args.kind === 'series' ? host.shows : []);
      else if (op === 'catalog.episodes') value = page(host.episodes);
      else if (op === 'player.open') {
        save();
        const saved = host.positions[args.ref] || {};
        value = host.state = {ref: args.ref, generation: host.state.generation + 1, positionMs: saved.positionMs || 0, durationMs: 600000, paused: false, seekable: true};
      } else if (op === 'position.set') value = host.positions[args.ref] = {positionMs: args.positionMs, durationMs: args.durationMs, watched: false};
      else if (op === 'position.get') value = host.positions[args.ref] || {positionMs: 0, durationMs: 0, watched: false};
      else if (op === 'player.close') { save(); value = host.state = {...host.state, ref: null}; }
      else if (op === 'player.state') { save(); value = host.state; }
      else if (op === 'player.present') value = host.state;
      else if (op === 'player.setPaused') value = host.state = {...host.state, paused: args.paused};
      else if (op === 'player.seek') {
        if (!Number.isSafeInteger(args.positionMs) || args.positionMs < 0) {
          port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: 'INVALID'})); return;
        }
        if (!host.state.ref || !host.state.seekable) {
          port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: host.state.ref ? 'UNSUPPORTED' : 'UNAVAILABLE'})); return;
        }
        value = host.state = {...host.state, positionMs: Math.min(args.positionMs, host.state.durationMs)};
      }
      else if (op === 'favorite.set') value = args.enabled;
      else { port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: 'UNSUPPORTED'})); return; }
      port.port1.postMessage(JSON.stringify({v: 1, id: request.id, value}));
    };
    window.postMessage('fervo-design-v1', '*', [port.port2]);
  }, {movie: movie('film-ref'), show, episodes: [episode('ep-0', 1, 1, 0), episode('ep-1', 2, 1, 20000), episode('ep-2', 2, 1, 60000)]});
  await browserPage.locator('#nav-movies').click();
  await browserPage.locator('#card-movies-film-ref').waitFor();
  assert.equal(await browserPage.locator('.poster-card .meter').getAttribute('aria-valuenow'), '3');
  await browserPage.locator('#genre-filter-1').click();
  await browserPage.getByText('Каталог пуст', {exact: true}).waitFor();
  assert.equal(await browserPage.locator('.poster-card').count(), 0);
  await browserPage.locator('#nav-series').click();
  await browserPage.locator('#card-series-show-ref').click();
  await browserPage.locator('#season-2').click();
  await browserPage.locator('#episode-ep-2').focus();
  const scroll = await browserPage.locator('#main').evaluate(el => el.scrollTop);
  assert.equal(await browserPage.locator('#episode-ep-1 .meter').getAttribute('aria-valuenow'), '3');
  assert.equal(await browserPage.locator('#episode-ep-2 .meter').getAttribute('aria-valuenow'), '10');
  await browserPage.locator('#episode-ep-2').click();
  await browserPage.waitForFunction(() => window.testHost.state.ref === 'ep-2');
  assert.equal(await browserPage.evaluate(() => window.testHost.calls.find(c => c.op === 'player.open').args.ref), 'ep-2');
  await browserPage.locator('#player-forward').click();
  await browserPage.waitForFunction(() => window.testHost.state.positionMs === 70000);
  await browserPage.locator('#player-forward').click();
  await browserPage.waitForFunction(() => window.testHost.state.positionMs === 80000);
  await browserPage.evaluate(() => { window.testHost.state.seekable = false; });
  await browserPage.waitForFunction(() => document.getElementById('player-forward').disabled && document.getElementById('player-seek').disabled);
  await browserPage.evaluate(() => { window.testHost.state.seekable = true; });
  await browserPage.waitForFunction(() => !document.getElementById('player-forward').disabled);
  assert.equal(await browserPage.evaluate(() => window.FervoData.api.call('player.tracks').then(() => 'accepted', error => error.code)), 'UNSUPPORTED');
  await browserPage.evaluate(() => { window.testHost.state.positionMs = 180000; });
  await browserPage.waitForFunction(() => window.testHost.positions['ep-2'].positionMs === 180000);
  await browserPage.locator('#player-back').click();
  await browserPage.waitForFunction(() => document.getElementById('player').hidden && document.activeElement.id === 'episode-ep-2');
  assert.ok((await browserPage.locator('#season-2').getAttribute('class')).includes('is-selected'));
  assert.equal(await browserPage.locator('#main').evaluate(el => el.scrollTop), scroll);
  assert.equal(await browserPage.locator('#episode-ep-1 .meter').getAttribute('aria-valuenow'), '3');
  assert.equal(await browserPage.locator('#episode-ep-2 .meter').getAttribute('aria-valuenow'), '30');
  await browserPage.locator('#episode-ep-2').click();
  await browserPage.waitForFunction(() => window.testHost.calls.filter(c => c.op === 'player.open').length === 2);
  assert.equal(await browserPage.evaluate(() => window.testHost.state.positionMs), 180000);
  await browserPage.locator('#player-back').click();
  await browserPage.locator('#episode-ep-1').click();
  await browserPage.waitForFunction(() => window.testHost.state.ref === 'ep-1');
  await browserPage.locator('#player-next-episode').click();
  await browserPage.waitForFunction(() => window.testHost.state.ref === 'ep-2');
  // Delete this exact episode version, then restore its old player history entry.
  await browserPage.evaluate(() => {
    window.testHost.removed.push('ep-2');
    window.testHost.episodes = window.testHost.episodes.filter(e => e.ref !== 'ep-2');
    window.testHost.state.error = 'SYNTHETIC_GONE';
  });
  await browserPage.locator('#player-retry').click();
  await browserPage.waitForFunction(() => window.FervoData.item('series', 'show-ref').seasons.every(s => s.episodes.every(e => e.ref !== 'ep-2')));
  await browserPage.goBack(); await browserPage.goForward();
  assert.equal(await browserPage.locator('#player').isHidden(), true);
  assert.equal(await browserPage.locator('#episode-ep-2').count(), 0);
  // Its parent disappears next: UNKNOWN_REF must refresh the series catalogue.
  await browserPage.evaluate(() => { window.testHost.shows = []; window.testHost.removed.push('show-ref', 'ep-1'); });
  await browserPage.locator('#episode-ep-1').click();
  await browserPage.waitForFunction(() => window.FervoData.catalogs.series.length === 0 && !window.FervoData.item('series', 'show-ref'));
  await browserPage.goBack(); await browserPage.goForward();
  assert.equal(await browserPage.locator('#player').isHidden(), true);
  await browserPage.locator('#nav-series').click();
  assert.equal(await browserPage.locator('#card-series-show-ref').count(), 0);
  // Repeat with a movie: Forward must not read title from its removed card.
  await browserPage.locator('#nav-movies').click();
  await browserPage.locator('#genre-filter-0').click();
  await browserPage.locator('#card-movies-film-ref').click();
  await browserPage.locator('#detail-play').click();
  await browserPage.waitForFunction(() => window.testHost.state.ref === 'film-ref');
  await browserPage.evaluate(() => { window.testHost.movies = []; window.testHost.removed.push('film-ref'); window.testHost.state.error = 'SYNTHETIC_GONE'; });
  await browserPage.locator('#player-retry').click();
  await browserPage.waitForFunction(() => !window.FervoData.item('movies', 'film-ref'));
  await browserPage.goBack(); await browserPage.goForward();
  assert.equal(await browserPage.locator('#player').isHidden(), true);
  await browserPage.evaluate(() => window.FervoData.live.invalidate());
  await browserPage.waitForFunction(() => document.getElementById('player').hidden);
  await browserPage.keyboard.press('Escape');
  assert.deepEqual(errors, []);
});
