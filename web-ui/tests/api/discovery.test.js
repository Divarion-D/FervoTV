'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {create} = require('../../api/discovery.js');
const {create: liveCreate} = require('../../api/live.js');
const {create: libraryCreate} = require('../../api/library.js');
const fs = require('node:fs/promises');
const path = require('node:path');
const {chromium} = require('playwright');
const page = (items, nextOffset = null) => ({items, nextOffset});
const progress = {positionMs: 20000, durationMs: 600000, watched: false};
const channel = {ref: 'c', sourceId: 'source', kind: 'live', title: 'Match channel', favorite: true, favoriteGroup: 'family'};
const movie = {ref: 'm', sourceId: 'source', kind: 'movie', title: 'Match film', favorite: true, progress};
const show = {ref: 's', sourceId: 'source', kind: 'series', title: 'Match series', favorite: true};
const programme = {kind: 'programme', title: 'Match programme', startMs: 1000, endMs: 2000, channel};
const episode = {ref: 'e', kind: 'episode', title: 'Saved episode', season: 2, episode: 3, progress};
function fixture(call) {
  const data = {catalogs: {channels: [], movies: [], series: []}, item() {}};
  const api = {call: async (op, args = {}) => call(op, args)};
  liveCreate(data, api); libraryCreate(data, api);
  return {data, discovery: create(data, api)};
}

test('all four search types come from API, with query and separate pagination', async () => {
  const calls = [];
  const f = fixture((op, args) => {
    calls.push({op, args});
    assert.equal(op, 'search.list'); assert.equal(args.query, 'Match');
    if (args.kind === 'movie') return args.offset ? page([{...movie, ref: 'm2'}]) : page([movie], 1);
    return page([{live: channel, series: show, programme}[args.kind]]);
  });
  await Promise.all([f.data.live.collect('search', ' Match '), f.discovery.ensure('search', ' Match ')]);
  assert.deepEqual(new Set(calls.map(c => c.args.kind)), new Set(['live', 'movie', 'series', 'programme']));
  await f.discovery.more('search', 'movies', true);
  assert.deepEqual(f.discovery.collection('search').groups.movies.items.map(r => r.ref), ['m', 'm2']);
  assert.equal(f.data.item('movies', 'm2').title, movie.title);
  assert.equal(f.discovery.collection('search').groups.programmes.items[0].channel.ref, 'c');
  assert.equal(f.data.library.positions['movies:m'].position, 20);
  assert.deepEqual(f.data.catalogs.movies, [], 'search must not replace the movie catalogue');
});

test('empty query clears results without requests; empty results and failures remain retryable', async () => {
  let failing = true, count = 0;
  const f = fixture(() => { ++count; if (failing) throw new Error('offline'); return page([]); });
  await f.discovery.ensure('search', 'Match');
  assert.ok(f.discovery.collection('search').groups.movies.error);
  const before = count; await f.discovery.ensure('search', 'Match'); assert.equal(count, before);
  failing = false; await f.discovery.more('search', 'movies', true);
  assert.equal(f.discovery.collection('search').groups.movies.error, false);
  assert.deepEqual(f.discovery.collection('search').groups.movies.items, []);
  await f.discovery.ensure('search', '');
  const after = count; await f.discovery.ensure('search', ' '); assert.equal(count, after);
  assert.deepEqual(f.discovery.collection('search').groups.series.items, []);
});

test('late queries and source invalidation cannot publish old data or progress', async () => {
  const pending = [];
  const f = fixture((op, args) => new Promise(resolve => pending.push({op, args, resolve})));
  const first = f.discovery.ensure('search', 'old');
  const next = f.discovery.ensure('search', 'new');
  pending.slice(3).forEach(p => p.resolve(page([]))); await next;
  pending.slice(0, 3).forEach(p => p.resolve(page(p.args.kind === 'movie' ? [movie] : []))); await first;
  assert.equal(f.data.item('movies', 'm'), undefined);
  const removed = f.discovery.ensureHome();
  f.data.live.invalidate();
  pending.slice(6).forEach(p => p.resolve(page(p.args.kind === 'movie' ? [movie] : [])));
  await removed;
  assert.equal(f.data.item('movies', 'm'), undefined);
  assert.deepEqual(f.data.home, {feature: null, picks: []});
});

test('malformed pages do not replace results and retry starts at zero', async () => {
  const offsets = []; let bad = false;
  const f = fixture((op, args) => {
    offsets.push(args.offset);
    return args.kind === 'movie' ? page([movie], bad ? 0 : 1) : page([]);
  });
  await f.discovery.ensure('search', 'Match'); bad = true;
  await f.discovery.more('search', 'movies', true);
  assert.ok(f.discovery.collection('search').groups.movies.error);
  assert.deepEqual(f.discovery.collection('search').groups.movies.items.map(r => r.ref), ['m']);
  bad = false; await f.discovery.more('search', 'movies', true); assert.equal(offsets.at(-1), 0);
});

test('favorites use the same three kinds and confirmed writes survive late search replies', async () => {
  let finishSearch, favorite = true, writes = 0;
  const f = fixture((op, args) => {
    if (op === 'favorite.set') { ++writes; favorite = args.enabled; return args.enabled; }
    if (op === 'search.list' && args.kind === 'movie') return new Promise(resolve => { finishSearch = resolve; });
    if (op === 'favorite.list') return page(args.kind === 'live' ? [channel] : args.kind === 'movie' ? [{...movie, favorite}] : [show]);
    return page([]);
  });
  await Promise.all([f.data.live.collect('favorites', ''), f.discovery.ensure('favorites', '')]);
  assert.equal(f.discovery.collection('favorites').groups.movies.items[0].favorite, true);
  const pending = f.discovery.ensure('search', 'Match');
  await f.data.setFavorite('m', false, 'favorites');
  finishSearch(page([{...movie, favorite: true}])); await pending;
  await f.discovery.ensure('favorites', '');
  assert.equal(f.data.item('movies', 'm').favorite, false);
  assert.equal(f.discovery.collection('search').groups.movies.items[0].favorite, false);
  assert.equal(writes, 1);
});

test('home continuation, episodes and history removal share Repository refs and positions', async () => {
  const calls = [], watches = [{...show, watchedAt: 3, playback: episode}, {...movie, watchedAt: 2, playback: {...movie}}, {...channel, watchedAt: 1}];
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'history.remove') { watches.splice(watches.findIndex(r => (r.playback || r).ref === args.ref), 1); return true; }
    if (op === 'history.list') return page(watches);
    return page(args.kind === 'movie' ? [movie] : args.kind === 'series' ? [show] : []);
  });
  await f.discovery.ensureHome();
  assert.equal(f.data.home.feature, 'm');
  assert.deepEqual(f.data.home.picks.map(p => p.id).sort(), ['m', 's']);
  assert.equal(f.discovery.home().continue[0].playback.ref, 'e');
  assert.deepEqual(f.data.item('series', 's').seasons, [], 'history must not become the episode catalogue');
  assert.equal(f.data.library.positions['episode:e'].position, 20);
  await f.discovery.remove(f.discovery.home().history[0]);
  assert.equal(calls.find(c => c.op === 'history.remove').args.ref, 'e');
  assert.equal(f.discovery.home().history.length, 2);
  assert.equal(f.data.library.positions['episode:e'], undefined);
});

test('history order cannot reverse next episode, including a catalogue page boundary', async () => {
  const ep = n => ({...episode, ref: 'e' + n, episode: n});
  const calls = [];
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'history.list') return page([3, 2].map(n => ({...show, watchedAt: n, playback: ep(n)})));
    if (op === 'catalog.episodes') return args.offset ? page([ep(4)]) : page([ep(1), ep(2), ep(3)], 3);
    return page(args.kind === 'series' ? [show] : []);
  });
  await f.discovery.ensureHome();
  const prepared = await f.data.library.prepareEpisode('s', 'e3');
  assert.deepEqual(prepared.seasons[0].episodes.map(e => e.ref), ['e1', 'e2', 'e3', 'e4']);
  assert.deepEqual(calls.filter(c => c.op === 'catalog.episodes').map(c => c.args.offset), [0, 3]);
});

test('a failed lookahead does not block a found episode but still rejects a missing one', async () => {
  let failure = 'UNAVAILABLE';
  const f = fixture((op, args) => {
    if (op === 'catalog.episodes') {
      if (args.offset) throw Object.assign(new Error('offline'), {code: failure});
      return page([episode], 1);
    }
    return page(args.kind === 'series' ? [show] : []);
  });
  await f.discovery.ensureHome();
  const item = await f.data.library.prepareEpisode('s', 'e');
  assert.equal(item.seasons[0].episodes[0].ref, 'e');
  assert.equal(item.episodeError, true);
  await assert.rejects(f.data.library.prepareEpisode('s', 'missing'), {code: 'UNAVAILABLE'});
  failure = 'UNKNOWN_REF';
  await assert.rejects(f.data.library.prepareEpisode('s', 'e'), {code: 'UNKNOWN_REF'});
});

test('selecting a cached episode survives failure of an already running More request', async () => {
  let rejectMore;
  const f = fixture((op, args) => {
    if (op === 'catalog.episodes') return args.offset ? new Promise((resolve, reject) => { rejectMore = reject; }) : page([episode], 1);
    return page(args.kind === 'series' ? [show] : []);
  });
  await f.discovery.ensureHome();
  await f.data.library.episodes('s');
  const loading = f.data.library.episodes('s', true);
  const preparing = f.data.library.prepareEpisode('s', 'e');
  rejectMore(Object.assign(new Error('offline'), {code: 'UNAVAILABLE'}));
  await assert.rejects(loading, {code: 'UNAVAILABLE'});
  assert.equal((await preparing).seasons[0].episodes[0].ref, 'e');
});

test('pending More cannot bypass cancellation, stale sources or a missing episode ref', async () => {
  for (const [code, stale, wanted] of [['CANCELLED', false, 'e'], ['UNKNOWN_REF', false, 'e'],
    ['UNAVAILABLE', true, 'e'], ['UNAVAILABLE', false, 'missing']]) {
    let rejectMore;
    const f = fixture((op, args) => {
      if (op === 'catalog.episodes') return args.offset ? new Promise((resolve, reject) => { rejectMore = reject; }) : page([episode], 1);
      return page(args.kind === 'series' ? [show] : []);
    });
    await f.discovery.ensureHome(); await f.data.library.episodes('s');
    const loading = f.data.library.episodes('s', true);
    const preparing = f.data.library.prepareEpisode('s', wanted);
    const rejected = Promise.all([assert.rejects(loading, {code}), assert.rejects(preparing, {code})]);
    if (stale) f.data.library.invalidate();
    rejectMore(Object.assign(new Error('failed'), {code}));
    await rejected;
  }
});

test('unavailable history keeps its title and progress outside playable catalogues', async () => {
  const offline = {...movie, ref: 'old', available: false, title: 'Saved offline film'};
  const calls = [];
  const f = fixture((op, args) => {
    calls.push({op, args});
    if (op === 'history.list') return page([offline]);
    if (op === 'history.remove') return true;
    return page([]);
  });
  await f.discovery.ensureHome();
  const entry = f.discovery.home().history[0];
  assert.equal(entry.available, false);
  assert.equal(entry.item.title, offline.title);
  assert.deepEqual(entry.item.progress, progress);
  assert.equal(f.data.item('movies', 'old'), undefined);
  await f.discovery.remove(entry);
  assert.deepEqual(calls.find(c => c.op === 'history.remove').args, {ref: 'old'});
});

for (const mode of ['mobile', 'tv']) test('search → card → Back, reentry, favorites and home (' + mode + ')', async t => {
  const browser = await chromium.launch({headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(() => browser.close());
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  const root = path.resolve(__dirname, '../..');
  const hostFile = await fs.readFile(path.join(root, '../platforms/android/src/main/java/app/iptvplayer/web/DesignActivity.kt'), 'utf8');
  const allowed = new Set([.../private val files by lazy\s*\{\s*setOf\(([\s\S]*?)\)\s*\+/.exec(hostFile)[1].matchAll(/"([^"\n]+)"/g)].map(m => m[1]));
  await context.route('http://fervo.test/**', async route => {
    const asset = decodeURIComponent(new URL(route.request().url()).pathname).slice(1);
    if (!allowed.has(asset) && !asset.startsWith('assets/')) return route.fulfill({status: 403, body: ''});
    const file = path.resolve(root, asset); assert.ok(file.startsWith(root + path.sep));
    const mime = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.jpg': 'image/jpeg'};
    await route.fulfill({body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream'});
  });
  const tab = await context.newPage(); tab.setDefaultTimeout(7000);
  const errors = []; tab.on('pageerror', e => errors.push(e.message));
  await tab.addInitScript(() => {
    localStorage.setItem('fervo-tv.favorites', '{"movies:demo":true}');
    localStorage.setItem('fervo-tv.positions', '{"movies:demo":{"position":123}}');
  });
  await tab.goto('http://fervo.test/index.html?host=android&mode=' + mode);
  await tab.evaluate(({channel, movie, show, programme, episode}) => {
    const port = new MessageChannel();
    const previous = {...episode, ref: 'e2', episode: 2};
    const next = {...episode, ref: 'e4', episode: 4};
    const host = window.testHost = {calls: [], rows: {live: [channel], movie: [movie], series: [show], programme: [programme]},
      watches: [{...show, watchedAt: 3, playback: episode}, {...show, watchedAt: 2.5, playback: previous},
        {...movie, watchedAt: 2, playback: {...movie}}, {...movie, ref: 'old', available: false, title: 'Saved offline film', watchedAt: 0}],
      episodes: [previous, episode, next],
      state: {ref: null, generation: 0}, fail: false};
    port.port1.onmessage = event => {
      if (event.data === 'fervo-design-ready-v1') return;
      const request = JSON.parse(event.data), {op, args} = request; host.calls.push(request);
      let value, error;
      const page = (items, nextOffset = null) => ({items, nextOffset});
      if (op === 'source.state') value = {configured: true, cached: true};
      else if (op === 'source.list') value = {items: [], selected: null};
      else if (op === 'settings.get') value = {values: {}, writable: []};
      else if (op === 'catalog.categories') value = page([]);
      else if (op === 'catalog.list') value = page(host.rows[args.kind] || []);
      else if (op === 'search.list') {
        if (host.fail) error = 'UNAVAILABLE';
        else value = page(args.query === 'Match' ? host.rows[args.kind] : []);
      } else if (op === 'favorite.list') value = page(host.rows[args.kind].filter(r => r.favorite));
      else if (op === 'favorite.set') {
        Object.values(host.rows).flat().forEach(r => { if (r.ref === args.ref) r.favorite = args.enabled; }); value = args.enabled;
      } else if (op === 'history.list') value = page(host.watches);
      else if (op === 'history.remove') { host.watches = host.watches.filter(r => (r.playback || r).ref !== args.ref); value = true; }
      else if (op === 'catalog.episodes') {
        if (args.offset && host.blockMore) {
          host.rejectMore = () => port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: 'UNAVAILABLE'}));
          return;
        }
        if (host.blockEpisodes) {
          host.rejectEpisodes = () => port.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: 'UNAVAILABLE'}));
          return;
        }
        if (args.offset && host.failLookahead) error = 'UNAVAILABLE';
        else value = args.offset ? page(host.episodes.slice(2)) : page(host.episodes.slice(0, 2), 2);
      }
      else if (op === 'position.get') value = movie.progress;
      else if (op === 'player.open') value = host.state = {ref: args.ref, generation: host.state.generation + 1, positionMs: 20000, durationMs: 600000, paused: false, seekable: true};
      else if (op === 'player.close') value = host.state = {...host.state, ref: null};
      else if (op === 'player.present' || op === 'player.state') value = host.state;
      else error = 'UNSUPPORTED';
      port.port1.postMessage(JSON.stringify({v: 1, id: request.id, ...(error ? {error} : {value})}));
    };
    window.postMessage('fervo-design-v1', '*', [port.port2]);
  }, {channel, movie, show, programme, episode});
  await tab.locator('#history-series-e').waitFor();
  assert.equal(await tab.locator('#history-movies-old').isDisabled(), true);
  assert.equal(await tab.locator('#history-movies-old .meter').getAttribute('aria-valuenow'), '3');
  await tab.locator('#continue-series-e').click();
  await tab.waitForFunction(() => window.testHost.state.ref === 'e');
  await tab.locator('#player-next-episode').click();
  await tab.waitForFunction(() => window.testHost.state.ref === 'e4');
  assert.equal(await tab.evaluate(() => window.testHost.calls.filter(c => c.op === 'player.open' && c.args.ref === 'e2').length), 0);
  await tab.locator('#player-back').click();
  await tab.locator('#nav-search').click();
  await tab.locator('#search-input').fill('Match');
  await tab.locator('#result-movies-m').waitFor();
  await tab.locator('#result-series-s').waitFor();
  await tab.locator('#result-channels-c').waitFor();
  await tab.getByText('Match programme', {exact: true}).waitFor();
  await tab.locator('#result-movies-m').click();
  await tab.locator('#detail-play').waitFor();
  await tab.locator('#detail-back').click();
  assert.equal(await tab.locator('#search-input').inputValue(), 'Match');
  await tab.locator('#result-series-s').click();
  await tab.locator('#episode-e').waitFor();
  await tab.locator('#detail-back').click();
  assert.equal(await tab.locator('#search-input').inputValue(), 'Match');
  await tab.getByText('Match programme', {exact: true}).click();
  await tab.waitForFunction(() => window.testHost.state.ref === 'c');
  await tab.locator('#player-back').click();
  await tab.locator('#nav-favorites').click();
  await tab.locator('#result-movies-m').waitFor();
  await tab.locator('#result-series-s').waitFor();
  await tab.locator('#result-favorite-movies-m').click();
  await tab.waitForFunction(() => !document.getElementById('result-movies-m'));
  await tab.locator('#nav-search').click();
  await tab.locator('#search-input').fill('Match');
  await tab.locator('#result-movies-m').waitFor();
  assert.equal(await tab.locator('#result-favorite-movies-m').getAttribute('aria-pressed'), 'false');
  await tab.evaluate(() => { window.testHost.fail = true; });
  await tab.locator('#search-input').fill('offline');
  await tab.locator('#discovery-more-movies').waitFor();
  await tab.evaluate(() => { window.testHost.fail = false; });
  await tab.locator('#discovery-more-movies').click();
  await tab.waitForFunction(() => !document.getElementById('discovery-more-movies'));
  await tab.locator('#search-input').fill('empty');
  await tab.getByText('Ничего не найдено', {exact: true}).waitFor();
  await tab.locator('#nav-home').click();
  const noticeBefore = await tab.locator('#notice').textContent();
  await tab.evaluate(() => {
    const show = window.FervoData.item('series', 's'); show.episodesLoaded = false; show.seasons = [];
    window.testHost.blockEpisodes = true;
  });
  await tab.locator('#continue-series-e').click();
  await tab.waitForFunction(() => !!window.testHost.rejectEpisodes);
  await tab.locator('#nav-search').click();
  await tab.evaluate(() => { window.testHost.rejectEpisodes(); });
  await tab.waitForFunction(() => !window.FervoData.item('series', 's').pending);
  assert.equal(await tab.locator('#notice').textContent(), noticeBefore, 'late episode errors must not notify a different screen');
  await tab.evaluate(() => { window.testHost.blockEpisodes = false; window.testHost.failLookahead = true; });
  await tab.locator('#nav-home').click();
  await tab.locator('#continue-series-e').click();
  await tab.waitForFunction(() => window.testHost.state.ref === 'e');
  assert.equal(await tab.locator('#player-next-episode').count(), 0, 'unavailable lookahead must not invent a next episode');
  await tab.locator('#player-back').click();
  await tab.evaluate(() => {
    const show = window.FervoData.item('series', 's'); show.episodesLoaded = false; show.seasons = [];
    window.testHost.failLookahead = false; window.testHost.blockMore = true;
  });
  await tab.locator('#nav-series').click();
  await tab.locator('#card-series-s').click();
  await tab.locator('#episodes-more').click();
  await tab.waitForFunction(() => !!window.testHost.rejectMore);
  await tab.locator('#episode-e').click();
  await tab.evaluate(() => { window.testHost.rejectMore(); });
  await tab.waitForFunction(() => window.testHost.state.ref === 'e');
  assert.equal(await tab.locator('#player-next-episode').count(), 0);
  await tab.locator('#player-back').click();
  await tab.locator('#nav-home').click();
  await tab.locator('#history-movies-old-remove').click();
  await tab.waitForFunction(() => !document.getElementById('history-movies-old'));
  await tab.locator('#history-series-e-remove').click();
  await tab.waitForFunction(() => !document.getElementById('history-series-e'));
  assert.equal(await tab.evaluate(() => localStorage.getItem('fervo-tv.positions')), '{"movies:demo":{"position":123}}');
  assert.deepEqual(errors, []);
});
