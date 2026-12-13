'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {create} = require('../../api/live.js');

function fixture() {
  const pending = [];
  const api = {call(op, args) {
    return new Promise((resolve, reject) => pending.push({op, args, resolve, reject}));
  }};
  const data = {catalogs: {channels: []}, item(kind, id) { return this.catalogs[kind].find(r => r.id === id); }};
  const live = create(data, api);
  return {data, live, pending};
}
const row = (ref, sourceId = 'a') => ({ref, sourceId, title: 'Same', favorite: false, favoriteGroup: 'family-' + sourceId});
const page = (items, nextOffset = null) => ({items, nextOffset});
const tick = () => new Promise(setImmediate);
async function confirmCategory(f) {
  await tick();
  const request = f.pending.at(-1);
  assert.equal(request.op, 'catalog.categories');
  const end = request.args.offset + request.args.limit;
  request.resolve(page(f.data.liveCategories.slice(request.args.offset, end), end < f.data.liveCategories.length ? end : null));
  await tick();
  assert.equal(f.pending.at(-1).op, 'catalog.list');
  return f.pending.at(-1);
}

test('pages keep duplicate names and occurrences; categories and favorites use opaque refs', async () => {
  const f = fixture();
  const first = f.live.load('all');
  f.pending[0].resolve(page([row('a1'), row('a2')] , 2));
  f.pending[1].resolve(page([{ref: 'cat', title: 'News', sourceId: 'b'}]));
  await first;
  const more = f.live.more();
  assert.equal(f.pending[2].args.offset, 2);
  f.pending[2].resolve(page([row('b1', 'b')]));
  await more;
  assert.deepEqual(f.data.catalogs.channels.map(r => [r.id, r.sourceId]), [['a1', 'a'], ['a2', 'a'], ['b1', 'b']]);
  const favorite = f.data.setFavorite('a2', true);
  assert.deepEqual(f.pending[3].args, {ref: 'a2', enabled: true});
  f.pending[3].resolve(true);
  await favorite;
  assert.deepEqual(f.data.catalogs.channels.map(r => r.favorite), [true, true, false]);
  const category = f.live.load('category:cat');
  const categoryRequest = await confirmCategory(f);
  assert.equal(categoryRequest.args.categoryRef, 'cat');
  categoryRequest.resolve(page([row('b1', 'b')]));
  await category;
  const favorites = f.live.load('favorites');
  assert.equal(f.pending.at(-1).op, 'favorite.list');
  f.pending.at(-1).resolve(page([]));
  await favorites;
  assert.deepEqual(f.live.items, []);
});

test('refresh discards late pages and preserves shown cache on failure', async () => {
  const f = fixture();
  const first = f.live.load();
  f.pending[0].resolve(page([row('old')], 1)); f.pending[1].resolve(page([])); await first;
  const late = f.live.more();
  const refresh = f.live.load();
  f.pending[3].resolve(page([row('new')])); f.pending[4].resolve(page([])); await refresh;
  f.pending[2].resolve(page([row('stale')])); await late;
  assert.deepEqual(f.data.catalogs.channels.map(r => r.id), ['new']);
  const failed = f.live.load();
  f.pending[5].reject(new Error('offline')); f.pending[6].resolve(page([]));
  await assert.rejects(failed, /offline/);
  assert.deepEqual(f.data.catalogs.channels.map(r => r.id), ['new']);
});

test('preview → full retains generation; neighbour and Back use exact original ref', async () => {
  const f = fixture(), bounds = {x: 0, y: 0, width: 1, height: 1};
  async function open(ref, mode, generation) {
    const result = f.live.open(ref, mode, bounds);
    await tick();
    const request = f.pending.at(-1);
    assert.equal(request.op, 'player.open'); assert.deepEqual(request.args, {ref});
    request.resolve({ref, generation}); await tick();
    assert.deepEqual(f.pending.at(-1).args, {mode, bounds});
    f.pending.at(-1).resolve({ref, generation});
    await result;
    assert.deepEqual(f.live.state(), {ref, generation});
  }
  await open('occurrence-2', 'preview', 1);
  await open('occurrence-2', 'full', 1);
  await open('other-source', 'full', 2);
  await open('occurrence-2', 'preview', 3);
});

test('unknown ref refreshes rows but never retries playback against a replacement', async () => {
  const f = fixture();
  const open = f.live.open('removed', 'full', {});
  const rejected = assert.rejects(open, {code: 'UNKNOWN_REF'});
  await tick(); f.pending[0].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick();
  assert.equal(f.pending[1].op, 'player.close');
  f.pending[1].resolve({ref: null, generation: 0}); await tick();
  f.pending[2].resolve(page([row('replacement')])); f.pending[3].resolve(page([]));
  await rejected;
  assert.equal(f.pending.filter(p => p.op === 'player.open').length, 1);
  assert.equal(f.data.catalogs.channels[0].id, 'replacement');
});

test('rapid preview focus skips queued obsolete channels', async () => {
  const f = fixture();
  const a = f.live.open('old', 'preview', {});
  const b = f.live.open('current', 'full', {});
  await tick();
  assert.equal(f.pending.length, 1);
  assert.deepEqual(f.pending[0].args, {ref: 'current'});
  f.pending[0].resolve({ref: 'current', generation: 1});
  await tick(); f.pending[1].resolve({ref: 'current', generation: 1});
  await Promise.all([a, b]);
});

const fs = require('node:fs');
const vm = require('node:vm');
const apiClient = require('../../api/client.js');
function startup(sources) {
  const nodes = {}, events = {}, sent = [];
  for (const id of ['shell', 'setup', 'playlist-form', 'playlist-url', 'setup-status', 'import-playlist', 'demo-mode', 'classic-mode', 'startup-type', 'startup-user', 'startup-password', 'startup-account', 'startup-language']) {
    nodes[id] = {value: '', focus() {}, setAttribute() {}};
  }
  const demo = {catalogs: {channels: [{id: 'demo'}], movies: [], series: []}};
  const window = {FervoI18n: require('../../i18n.js'), FervoData: demo, FervoApi: apiClient, FervoLive: {create},
    FervoGuide: require('../../api/guide.js'), FervoSettings: require('../../api/settings.js'),
    FervoSources: sources || {create() { return {read() { return Promise.resolve(); }}; }}, addEventListener(name, fn) { events[name] = fn; }};
  const timers = new Map(); let timer = 0;
  vm.runInNewContext(fs.readFileSync(require.resolve('../../startup.js'), 'utf8'), {
    window, location: {search: '?host=android'}, sessionStorage: {getItem() {}},
    setTimeout(fn) { timers.set(++timer, fn); return timer; }, clearTimeout(id) { timers.delete(id); },
    document: {getElementById(id) { return nodes[id]; }, createElement() { return {}; }, body: {appendChild() {}}}
  });
  const port = {postMessage(raw) {
    if (raw === 'fervo-design-ready-v1') return;
    const request = JSON.parse(raw); sent.push(request);
    if (request.op === 'settings.get') queueMicrotask(() => port.onmessage({data: JSON.stringify({v: 1, id: request.id,
      value: {values: {theme: 'graphite', shadows: true, muted: false, cover: false}}})}));
  }};
  const reply = (op, value) => {
    const request = sent.findLast(r => r.op === op);
    port.onmessage({data: JSON.stringify({v: 1, id: request.id, value})});
  };
  events.message({data: 'fervo-design-v1', ports: [port]});
  return {nodes, window, demo, sent, reply};
}

test('startup connects the actual transport and a late catalogue cannot replace demo mode', async () => {
  const f = startup();
  f.reply('source.state', {configured: true, pending: false});
  await tick();
  assert.deepEqual(f.sent.map(r => r.op), ['source.state', 'settings.get', 'catalog.list', 'catalog.categories']);
  assert.notEqual(f.sent[0].id, f.sent[1].id);
  f.nodes['demo-mode'].onclick();
  f.reply('catalog.list', page([row('private')])); f.reply('catalog.categories', page([]));
  await tick();
  assert.equal(f.window.FervoData, f.demo);
  assert.equal(f.demo.catalogs.channels[0].id, 'demo');
  assert.equal(f.demo.live, undefined);
});

test('startup installs real rows and functions without demo channels', async () => {
  const f = startup();
  f.reply('source.state', {configured: true, pending: false}); await tick();
  f.reply('catalog.list', page([row('private')])); f.reply('catalog.categories', page([])); await tick();
  assert.equal(f.window.FervoData.connected, true);
  assert.equal(f.window.FervoData.item('channels', 'private').ref, 'private');
  assert.equal(f.window.FervoData.item('channels', 'demo'), undefined);
  assert.equal(f.nodes.setup.hidden, true);
});

test('search and the favorites screen query the entire selected source, independently of live filters', async () => {
  const f = fixture();
  const all = f.live.load('all');
  f.pending[0].resolve(page([row('first-page')])); f.pending[1].resolve(page([{ref: 'cat'}])); await all;
  const category = f.live.load('category:cat'); (await confirmCategory(f)).resolve(page([row('in-category')])); await category;
  assert.deepEqual(f.data.catalogs.channels.map(r => r.id), ['first-page']);
  const search = f.live.collect('search', 'outside');
  assert.equal(f.pending.at(-1).op, 'search.list');
  assert.deepEqual(f.pending.at(-1).args, {kind: 'live', offset: 0, limit: 100, query: 'outside'});
  f.pending.at(-1).resolve(page([row('outside-category')])); await search;
  const favorites = f.live.collect('favorites');
  assert.equal(f.pending.at(-1).op, 'favorite.list');
  f.pending.at(-1).resolve(page([{...row('favorite-on-page-two'), favorite: true}])); await favorites;
  assert.equal(f.data.item('channels', 'outside-category').ref, 'outside-category');
  assert.equal(f.data.item('channels', 'favorite-on-page-two').favorite, true);
  assert.deepEqual(f.live.items.map(r => r.id), ['in-category']);
});

test('removing the first of 101 favorites reissues page zero and keeps the last item in both views', async () => {
  let saved = Array.from({length: 101}, (_, i) => ({...row('ref-' + i), favoriteGroup: 'key-' + i, favorite: true}));
  const calls = [];
  const api = {async call(op, args) {
    calls.push({op, args});
    if (op === 'catalog.categories') return page([]);
    if (op === 'favorite.list') return page(saved.slice(args.offset, args.offset + 100), saved.length > args.offset + 100 ? args.offset + 100 : null);
    if (op === 'favorite.set') { saved = saved.filter(r => r.ref !== args.ref); return args.enabled; }
    assert.fail(op);
  }};
  const data = {catalogs: {channels: []}, item() {}};
  const live = create(data, api);
  await live.load('favorites'); await live.collect('favorites');
  await data.setFavorite('ref-0', false);
  await live.more(); await live.collect('favorites', '', true);
  for (const items of [live.items, live.collections.favorites.items]) {
    assert.equal(items.length, 100);
    assert.equal(new Set(items.map(r => r.ref)).size, 100);
    assert.equal(items.at(-1).ref, 'ref-100');
    assert.equal(items.some(r => r.ref === 'ref-0'), false);
  }
  assert.equal(live.hasMore(), false);
  assert.ok(calls.filter(c => c.op === 'favorite.list').every(c => c.args.offset === 0));
});

test('a stale UNKNOWN_REF does not close or refresh a newer channel selection', async () => {
  const f = fixture();
  const old = f.live.open('removed', 'preview', {});
  const rejected = assert.rejects(old, {code: 'UNKNOWN_REF'});
  await tick();
  const current = f.live.open('current', 'full', {});
  f.pending[0].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick();
  assert.equal(f.pending[1].op, 'player.open'); assert.equal(f.pending[1].args.ref, 'current');
  f.pending[1].resolve({ref: 'current', generation: 2}); await tick();
  f.pending[2].resolve({ref: 'current', generation: 2}); await current; await rejected;
  assert.equal(f.live.state().ref, 'current');
  assert.equal(f.pending.some(p => p.op === 'player.close' || p.op === 'catalog.list'), false);
});

test('recovery cannot publish a stale catalog after a new playback intent', async () => {
  const f = fixture();
  const old = f.live.open('removed', 'full', {});
  const rejected = assert.rejects(old, {code: 'UNKNOWN_REF'});
  await tick(); f.pending[0].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick(); f.pending[1].resolve({ref: null}); await tick();
  const current = f.live.open('current', 'full', {}); await tick();
  f.pending[2].resolve(page([row('stale-replacement')])); f.pending[3].resolve(page([]));
  f.pending[4].resolve({ref: 'current', generation: 2}); await tick();
  f.pending[5].resolve({ref: 'current', generation: 2}); await current; await rejected;
  assert.deepEqual(f.live.items, []);
  assert.equal(f.live.state().ref, 'current');
});

test('category pagination shares one pending request and survives selecting a category from page two', async () => {
  const f = fixture(), cats = Array.from({length: 100}, (_, i) => ({ref: 'cat-' + i}));
  const first = f.live.load(); f.pending[0].resolve(page([])); f.pending[1].resolve(page(cats, 100)); await first;
  const a = f.live.moreCategories(), b = f.live.moreCategories();
  assert.equal(a, b);
  assert.equal(f.pending.length, 3);
  f.pending[2].resolve(page([{ref: 'cat-100'}])); await a;
  const choose = f.live.load('category:cat-100');
  const chosenRequest = await confirmCategory(f);
  assert.equal(chosenRequest.args.categoryRef, 'cat-100');
  assert.equal(f.pending.at(-2).args.offset, 100);
  chosenRequest.resolve(page([row('chosen')])); await choose;
  assert.equal(f.data.liveCategories.length, 101);
  assert.equal(f.data.liveCategories.at(-1).ref, 'cat-100');
  assert.equal(f.pending.filter(p => p.op === 'catalog.categories').length, 3);
});

test('search ignores older responses and source invalidation clears every live view', async () => {
  const f = fixture();
  const older = f.live.collect('search', 'old'), latest = f.live.collect('search', 'new');
  f.pending[1].resolve(page([row('new-result')], 100)); await latest;
  f.pending[0].resolve(page([row('stale-result')])); await older;
  assert.equal(f.live.collections.search.items[0].ref, 'new-result');
  const next = f.live.collect('search', 'new', true);
  assert.equal(f.pending[2].args.offset, 100);
  f.live.invalidate();
  f.pending[2].resolve(page([row('other-source')])); await next; await tick();
  assert.deepEqual(f.live.collections.search.items, []);
  assert.deepEqual(f.data.catalogs.channels, []);
  f.pending[3].resolve({ref: null});
});

test('mute preference is part of the native open command', async () => {
  const f = fixture();
  const open = f.live.open('channel', 'preview', {}, true); await tick();
  assert.deepEqual(f.pending[0].args, {ref: 'channel', muted: true});
  f.pending[0].resolve({ref: 'channel', generation: 1}); await tick();
  f.pending[1].resolve({ref: 'channel', generation: 1}); await open;
});

test('source adapter callbacks reload through the live API instead of catalog.channels', async () => {
  const f = startup({create(call, reload, invalidate) { return {reload, invalidate, read() { return Promise.resolve(); }}; }});
  f.reply('source.state', {configured: true, pending: false}); await tick();
  f.reply('catalog.list', page([row('old-source')])); f.reply('catalog.categories', page([])); await tick();
  const reload = f.window.fervoSources.reload(); await tick();
  f.reply('player.close', {ref: null});
  f.reply('catalog.list', page([row('new-source')])); f.reply('catalog.categories', page([])); await reload;
  assert.equal(f.window.FervoData.item('channels', 'old-source'), undefined);
  assert.equal(f.window.FervoData.item('channels', 'new-source').ref, 'new-source');
  assert.equal(f.sent.some(r => r.op === 'catalog.channels'), false);
});

test('a failed collection can be retried from page zero without skipping rows', async () => {
  const f = fixture();
  const failed = f.live.collect('favorites');
  const rejected = assert.rejects(failed, /offline/);
  f.pending[0].reject(new Error('offline')); await rejected;
  assert.equal(f.live.collections.favorites.dirty, true);
  const retry = f.live.collect('favorites', '', true);
  assert.equal(f.pending[1].args.offset, 0);
  f.pending[1].resolve(page([{...row('last'), favorite: true}])); await retry;
  assert.equal(f.live.collections.favorites.dirty, false);
  assert.equal(f.live.collections.favorites.items[0].ref, 'last');
});

test('a newer favorites response updates the same row already cached by the live page', async () => {
  const f = fixture();
  const all = f.live.load(); f.pending[0].resolve(page([row('same')])); f.pending[1].resolve(page([])); await all;
  const favorite = f.live.collect('favorites');
  f.pending[2].resolve(page([{...row('same'), favorite: true, title: 'Edited remotely'}])); await favorite;
  assert.equal(f.data.item('channels', 'same').favorite, true);
  assert.equal(f.data.catalogs.channels[0].title, 'Edited remotely');
  assert.equal(f.live.collections.favorites.items[0], f.live.items[0]);
});

test('UNKNOWN_REF refreshes its search collection and a repeated user choice uses the new ref', async () => {
  const f = fixture();
  const search = f.live.collect('search', 'News'); f.pending[0].resolve(page([row('old-ref')])); await search;
  const old = f.live.open('old-ref', 'full', {}, false, 'search');
  const rejected = assert.rejects(old, {code: 'UNKNOWN_REF'});
  await tick(); f.pending[1].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick(); f.pending[2].resolve({ref: null}); await tick();
  assert.equal(f.pending[3].op, 'search.list'); assert.equal(f.pending[3].args.query, 'News');
  f.pending[3].resolve(page([row('fresh-ref')])); await rejected;
  assert.equal(f.live.collections.search.items[0].ref, 'fresh-ref');
  assert.equal(f.data.item('channels', 'old-ref'), undefined);
  const retry = f.live.open('fresh-ref', 'full', {}, false, 'search'); await tick();
  assert.equal(f.pending[4].args.ref, 'fresh-ref');
  f.pending[4].resolve({ref: 'fresh-ref', generation: 1}); await tick();
  f.pending[5].resolve({ref: 'fresh-ref', generation: 1}); await retry;
  assert.equal(f.live.state().ref, 'fresh-ref');
  assert.equal(f.pending.some(p => p.op === 'catalog.list'), false);
});

test('UNKNOWN_REF rereads favorites from the beginning through the originating second page', async () => {
  const f = fixture(), first = Array.from({length: 100}, (_, i) => row('first-' + i));
  const a = f.live.collect('favorites'); f.pending[0].resolve(page(first, 100)); await a;
  const b = f.live.collect('favorites', '', true); f.pending[1].resolve(page([row('old-tail')])); await b;
  const open = f.live.open('old-tail', 'full', {}, false, 'favorites');
  const rejected = assert.rejects(open, {code: 'UNKNOWN_REF'});
  await tick(); f.pending[2].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick(); f.pending[3].resolve({ref: null}); await tick();
  assert.equal(f.pending[4].op, 'favorite.list'); assert.equal(f.pending[4].args.offset, 0);
  f.pending[4].resolve(page(first, 100)); await tick();
  assert.equal(f.pending[5].args.offset, 100);
  f.pending[5].resolve(page([row('fresh-tail')])); await rejected;
  assert.equal(f.live.collections.favorites.items.length, 101);
  assert.equal(f.live.collections.favorites.items[0].ref, 'first-0');
  assert.equal(f.live.collections.favorites.items[100].ref, 'fresh-tail');
});

test('an obsolete opening cannot refresh a newer search query', async () => {
  const f = fixture();
  const search = f.live.collect('search', 'old'); f.pending[0].resolve(page([row('removed')])); await search;
  const opening = f.live.open('removed', 'full', {}, false, 'search');
  const rejected = assert.rejects(opening, {code: 'UNKNOWN_REF'}); await tick();
  const newer = f.live.collect('search', 'new');
  f.pending[1].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  f.pending[2].resolve(page([row('new-result')])); await newer; await rejected;
  assert.equal(f.pending.length, 3);
  assert.equal(f.live.collections.search.query, 'new');
  assert.equal(f.live.collections.search.items[0].ref, 'new-result');
});

test('a favorite write does not cancel a category request started before its reply', async () => {
  const f = fixture();
  const first = f.live.load('favorites'); f.pending[0].resolve(page([{...row('saved'), favorite: true}])); f.pending[1].resolve(page([{ref: 'new'}])); await first;
  const save = f.data.setFavorite('saved', false);
  const category = f.live.load('category:new');
  const categoryRequest = await confirmCategory(f);
  f.pending[2].resolve(false); assert.equal(await save, false);
  assert.equal(f.pending.length, 5, 'saving did not issue another favorite filter request');
  categoryRequest.resolve(page([row('category-result')])); await category;
  assert.equal(f.live.currentFilter, 'category:new');
  assert.equal(f.live.items[0].ref, 'category-result');
});

test('a successful favorite write remains successful when rereading the active filter fails', async () => {
  const f = fixture();
  const first = f.live.load('favorites'); f.pending[0].resolve(page([{...row('saved'), favorite: true}], 100)); f.pending[1].resolve(page([])); await first;
  const save = f.data.setFavorite('saved', false); f.pending[2].resolve(false); await tick();
  f.pending[3].reject(Object.assign(new Error('offline'), {code: 'UNAVAILABLE'}));
  assert.equal(await save, false);
  assert.equal(f.live.items[0].favorite, false);
  assert.equal(f.live.readError, true);
  const retry = f.live.more(); assert.equal(f.pending[4].args.offset, 0);
  f.pending[4].resolve(page([row('last')])); await retry;
  assert.equal(f.live.readError, false);
});

test('a saved favorite is acknowledged separately from a failed collection refresh', async () => {
  const f = fixture();
  const first = f.live.collect('favorites'); f.pending[0].resolve(page([{...row('saved'), favorite: true}])); await first;
  const save = f.data.setFavorite('saved', false, 'favorites'); f.pending[1].resolve(false); await tick();
  f.pending[2].reject(new Error('offline'));
  assert.equal(await save, false);
  assert.equal(f.live.collections.favorites.dirty, true);
  assert.equal(f.live.collections.favorites.items[0].favorite, false);
});

test('an explicit refresh reloads every already loaded category page', async () => {
  const f = fixture(), cats = Array.from({length: 100}, (_, i) => ({ref: 'c' + i, title: 'old'}));
  const first = f.live.load(); f.pending[0].resolve(page([row('old')])); f.pending[1].resolve(page(cats, 100)); await first;
  const more = f.live.moreCategories(); f.pending[2].resolve(page([{ref: 'tail', title: 'old'}])); await more;
  const refresh = f.live.load('all');
  f.pending[3].resolve(page([row('new')]));
  f.pending[4].resolve(page(cats.map(c => ({...c, title: 'new'})), 100)); await tick();
  assert.equal(f.pending[5].args.offset, 100);
  assert.equal(f.data.liveCategories[0].title, 'old', 'old categories stay until all replacement pages arrive');
  f.pending[5].resolve(page([{ref: 'tail', title: 'new'}])); await refresh;
  assert.equal(f.data.liveCategories.length, 101);
  assert.ok(f.data.liveCategories.every(c => c.title === 'new'));
  assert.equal(f.live.nextCategory, null);
});

test('long collection searches are bounded to the search.list contract', async () => {
  const f = fixture();
  const search = f.live.collect('search', 'я'.repeat(300));
  assert.equal(f.pending[0].args.query.length, 256);
  f.pending[0].resolve(page([])); await search;
  assert.equal(f.live.collections.search.query.length, 256);
  assert.equal(f.live.collections.search.dirty, false);
});

for (const outcome of ['success', 'failure']) {
  test(`search recovery ${outcome} after player close releases pending and permits a fresh request`, async () => {
    const f = fixture();
    const first = f.live.collect('search', 'News'); f.pending[0].resolve(page([row('old')], 100)); await first;
    const opening = f.live.open('old', 'full', {}, false, 'search');
    const rejected = assert.rejects(opening, {code: 'UNKNOWN_REF'});
    await tick(); f.pending[1].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
    await tick(); f.pending[2].resolve({ref: null}); await tick();
    assert.equal(f.pending[3].op, 'search.list');
    const close = f.live.close(); await tick(); f.pending[4].resolve({ref: null}); await close;
    if (outcome === 'failure') f.pending[3].reject(new Error('offline'));
    else f.pending[3].resolve(page([row('discarded')]));
    await rejected;
    assert.equal(f.live.collections.search.pending, null);
    assert.equal(f.live.collections.search.dirty, true);
    assert.equal(f.live.collections.search.items[0].ref, 'old', 'obsolete playback recovery did not publish data');
    const retry = f.live.collect('search', 'News', true);
    assert.equal(f.pending[5].args.offset, 0);
    f.pending[5].resolve(page([row('fresh')])); await retry;
    assert.equal(f.live.collections.search.items[0].ref, 'fresh');
  });

  test(`live recovery ${outcome} after preview close releases loading and permits a fresh request`, async () => {
    const f = fixture();
    const first = f.live.load(); f.pending[0].resolve(page([row('old')], 100)); f.pending[1].resolve(page([])); await first;
    const opening = f.live.open('old', 'preview', {});
    const rejected = assert.rejects(opening, {code: 'UNKNOWN_REF'});
    await tick(); f.pending[2].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
    await tick(); f.pending[3].resolve({ref: null}); await tick();
    const close = f.live.close(); await tick(); f.pending[5].resolve({ref: null}); await close;
    if (outcome === 'failure') f.pending[4].reject(new Error('offline'));
    else f.pending[4].resolve(page([row('discarded')]));
    await rejected;
    assert.equal(f.live.items[0].ref, 'old');
    const retry = f.live.more();
    assert.equal(f.pending[6].args.offset, 0);
    f.pending[6].resolve(page([row('fresh')])); await retry;
    assert.equal(f.live.items[0].ref, 'fresh');
  });
}

test('a favorite deletion replaces in-flight pagination in both views regardless of reply order', async () => {
  for (const view of ['live', 'collection']) for (const order of ['save-first', 'more-first']) {
    const f = fixture();
    const all = Array.from({length: 101}, (_, i) => ({...row('ref-' + i), favoriteGroup: 'key-' + i, favorite: true}));
    const initial = view === 'live' ? f.live.load('favorites') : f.live.collect('favorites');
    f.pending[0].resolve(page(all.slice(0, 100), 100));
    if (view === 'live') f.pending[1].resolve(page([]));
    await initial;
    const start = f.pending.length;
    const save = f.data.setFavorite('ref-0', false, view === 'collection' ? 'favorites' : 'channels');
    const more = view === 'live' ? f.live.more() : f.live.collect('favorites', '', true);
    assert.equal(f.pending[start + 1].args.offset, 100);
    if (order === 'more-first') { f.pending[start + 1].resolve(page([all[100]])); await more; }
    f.pending[start].resolve(false); await tick();
    assert.equal(f.pending[start + 2].op, 'favorite.list', view + '/' + order);
    assert.equal(f.pending[start + 2].args.offset, 0);
    f.pending[start + 2].resolve(page(all.slice(1))); await save;
    if (order === 'save-first') { f.pending[start + 1].resolve(page([])); await more; }
    const items = view === 'live' ? f.live.items : f.live.collections.favorites.items;
    assert.deepEqual(items.map(item => item.ref), all.slice(1).map(item => item.ref), view + '/' + order);
    assert.equal(new Set(items.map(item => item.ref)).size, 100);
    assert.equal(items.at(-1).ref, 'ref-100');
    assert.equal(f.pending.filter(p => p.op === 'favorite.set').length, 1);
  }
});

test('a moved search result is found on the refreshed first page without duplicating its neighbours', async () => {
  const f = fixture(), first = Array.from({length: 100}, (_, i) => row('first-' + i));
  const a = f.live.collect('search', 'News'); f.pending[0].resolve(page(first, 100)); await a;
  const b = f.live.collect('search', 'News', true); f.pending[1].resolve(page([row('old-target'), row('neighbour')])); await b;
  const opening = f.live.open('old-target', 'full', {}, false, 'search');
  const rejected = assert.rejects(opening, {code: 'UNKNOWN_REF'});
  await tick(); f.pending[2].reject(Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'}));
  await tick(); f.pending[3].resolve({ref: null}); await tick();
  assert.equal(f.pending[4].args.offset, 0);
  f.pending[4].resolve(page([row('new-target'), ...first.slice(0, 99)], 100)); await tick();
  assert.equal(f.pending[5].args.offset, 100);
  f.pending[5].resolve(page([first[99], row('neighbour')])); await rejected;
  const items = f.live.collections.search.items;
  assert.equal(items.length, 102);
  assert.equal(new Set(items.map(item => item.ref)).size, 102);
  assert.equal(items[0].ref, 'new-target');
  assert.equal(items.some(item => item.ref === 'old-target'), false);
});

test('a non-advancing page fails once and releases the collection request', async () => {
  const f = fixture();
  const search = f.live.collect('search', 'News');
  const rejected = assert.rejects(search, /INVALID_PAGE/);
  f.pending[0].resolve(page([], 0)); await rejected;
  assert.equal(f.pending.length, 1);
  assert.equal(f.live.collections.search.pending, null);
  assert.equal(f.live.collections.search.dirty, true);
});

test('a failed category change preserves the current list and its next offset', async () => {
  const f = fixture(), all = Array.from({length: 300}, (_, i) => row('channel-' + i));
  const first = f.live.load('all');
  f.pending[0].resolve(page(all.slice(0, 100), 100)); f.pending[1].resolve(page([{ref: 'unavailable'}])); await first;
  const second = f.live.more(); f.pending[2].resolve(page(all.slice(100, 200), 200)); await second;
  const category = f.live.load('category:unavailable');
  await tick();
  f.pending[3].reject(new Error('offline')); await assert.rejects(category, /offline/);
  assert.equal(f.live.currentFilter, 'all');
  assert.equal(f.live.items.length, 200);
  const more = f.live.more();
  assert.equal(f.pending[4].args.offset, 200);
  assert.equal(f.pending[4].args.categoryRef, undefined);
  f.pending[4].resolve(page(all.slice(200))); await more;
  assert.deepEqual(f.live.items.map(item => item.ref), all.map(item => item.ref));
});

for (const enabled of [true, false]) {
  test(`multi-page search keeps a confirmed favorite=${enabled} saved between its responses`, async () => {
    const f = fixture();
    const original = {...row('original'), favorite: !enabled};
    const initial = f.live.collect('search', 'News');
    f.pending[0].resolve(page([original], 100)); await initial;
    const refresh = f.live.collect('search', 'News', false, true, undefined, 100);
    f.pending[1].resolve(page([{...original, ref: 'new-ref'}], 100)); await tick();
    assert.equal(f.pending[2].args.offset, 100);
    const save = f.data.setFavorite('original', enabled, 'search');
    f.pending[3].resolve(enabled); await save;
    f.pending[2].resolve(page([{...original, ref: 'another-occurrence'}])); await refresh;
    assert.deepEqual(f.live.collections.search.items.map(item => item.favorite), [enabled, enabled]);
    assert.deepEqual(f.live.collections.search.items.map(item => item.ref), ['new-ref', 'another-occurrence']);
    // A later read can observe changes made outside this UI; the overlay belongs only to older reads.
    const fresh = f.live.collect('search', 'News', false, true);
    f.pending[4].resolve(page([{...original, ref: 'fresh-ref'}])); await fresh;
    assert.equal(f.live.collections.search.items[0].favorite, !enabled);
  });
}

test('a live page cannot undo a favorite confirmed while it was pending', async () => {
  const f = fixture();
  const initial = f.live.load();
  f.pending[0].resolve(page([row('original')], 100)); f.pending[1].resolve(page([])); await initial;
  const more = f.live.more();
  const save = f.data.setFavorite('original', true);
  f.pending[3].resolve(true); await save;
  f.pending[2].resolve(page([row('another-occurrence')])); await more;
  assert.deepEqual(f.live.items.map(item => item.favorite), [true, true]);
});

test('failed writes and writes from an invalidated scope do not override returned favorites', async () => {
  const f = fixture();
  const initial = f.live.collect('search', 'News'); f.pending[0].resolve(page([row('old')])); await initial;
  const failed = f.data.setFavorite('old', true, 'search');
  f.pending[1].reject(new Error('offline')); await assert.rejects(failed, /offline/);
  const save = f.data.setFavorite('old', true, 'search');
  f.live.invalidate(); await tick(); f.pending[3].resolve({ref: null});
  const fresh = f.live.collect('search', 'News');
  f.pending[2].resolve(true); await save;
  f.pending[4].resolve(page([row('fresh')])); await fresh;
  assert.equal(f.live.collections.search.items[0].favorite, false);
});

test('registered catalog change handler clears shared guide history once and Back uses fresh rows', () => {
  const nodes = {}, clicks = {}, events = {}, states = [];
  const node = id => nodes[id] || (nodes[id] = {
    id, hidden: true, style: {}, innerHTML: '', classList: {add() {}, remove() {}, toggle() {}},
    contains() { return true; }, querySelectorAll() { return []; }, querySelector() { return null; },
    parentNode: {addEventListener() {}}, getClientRects() { return []; }, setAttribute() {}, removeAttribute() {}, addEventListener() {}
  });
  const history = {
    state: null, pushState(state) { states.push(state); this.state = state; },
    replaceState(state) { states[states.length ? states.length - 1 : 0] = state; this.state = state; }
  };
  const window = {FervoI18n: require('../../i18n.js'), innerWidth: 800, addEventListener(name, fn) { events[name] = fn; }};
  const context = vm.createContext({window, history, location: {search: '?mode=mobile'},
    navigator: {userAgent: ''}, localStorage: {getItem() { return null; }, setItem() {}},
    setInterval() {}, setTimeout() {}, clearTimeout() {},
    document: {getElementById: node, activeElement: node('active'), documentElement: node('html'),
      querySelector() { return node('meta'); }, querySelectorAll() { return []; },
      addEventListener(name, fn) { clicks[name] = fn; }}
  });
  vm.runInContext(fs.readFileSync(require.resolve('../../demo-data.js'), 'utf8'), context);
  const data = window.FervoData;
  let changed;
  data.live = {items: data.catalogs.channels,
    guideSelection() { return {rows: this.items.slice(), filter: 'all', category: null}; },
    onChange(fn) { changed = fn; }, close() { return Promise.resolve(); }};
  vm.runInContext(fs.readFileSync(require.resolve('../../app.js'), 'utf8'), context);
  const click = (action, value, id) => clicks.click({target: {id: 'action',
    hasAttribute(name) { return name === 'data-action'; },
    getAttribute(name) { return {'data-action': action, 'data-value': value, 'data-id': id}[name]; }
  }});
  for (let i = 0; i < 50; i++) {
    click('guide-for', null, data.catalogs.channels[0].id);
    click('navigate', 'home');
  }
  assert.equal(states.length, 101);
  const guideState = states[states.length - 2];
  let visits = 0, visited;
  context.visitTrail = list => { visits++; visited = list; };
  vm.runInContext(`var originalForEach = Array.prototype.forEach;
    Array.prototype.forEach = function (fn, self) {
      if (this[0] && this[0].page) visitTrail(this);
      return originalForEach.call(this, fn, self);
    };`, context);
  const fresh = {...data.catalogs.channels[0], id: 'fresh', title: 'Fresh source channel', programmes: []};
  data.catalogs.channels = [fresh]; data.live.items = [fresh];
  changed({invalidated: true, stale: true});
  assert.equal(visits, 1);
  const guides = visited.filter(entry => entry.page.screen === 'guide');
  assert.equal(guides.length, 50);
  for (const entry of guides) {
    assert.equal(entry.page.guideRows, undefined);
    assert.equal(entry.page.channel, null);
    assert.equal(entry.layers.length, 0);
    assert.equal(entry.focus, null);
    assert.equal(entry.scroll, null);
  }
  history.state = guideState;
  events.popstate({state: guideState});
  assert.match(node('main').innerHTML, /Fresh source channel/);
  assert.equal(guides.at(-1).page.channel, 'fresh');
});

for (const outcome of ['failure', 'success']) for (const order of ['save-first', 'category-first']) {
  test(`favorite removal with category ${outcome}, ${order}, keeps the selected view and correct offset`, async () => {
    const f = fixture();
    const all = Array.from({length: 101}, (_, i) => ({...row('ref-' + i), favoriteGroup: 'key-' + i, favorite: true}));
    const initial = f.live.load('favorites');
    f.pending[0].resolve(page(all.slice(0, 100), 100)); f.pending[1].resolve(page([{ref: 'new'}])); await initial;
    const save = f.data.setFavorite('ref-0', false);
    const category = f.live.load('category:new');
    const loaded = outcome === 'failure' ? assert.rejects(category, /offline/) : category;
    const categoryRequest = await confirmCategory(f);
    const replyCategory = () => {
      if (outcome === 'failure') categoryRequest.reject(new Error('offline'));
      else categoryRequest.resolve(page([row('category-row')], 100));
    };
    if (order === 'save-first') { f.pending[2].resolve(false); await save; replyCategory(); await loaded; }
    else { replyCategory(); await loaded; f.pending[2].resolve(false); await save; }
    assert.equal(f.pending.length, 5, 'saving did not supersede the newer category request');
    const more = f.live.more();
    if (outcome === 'failure') {
      assert.equal(f.live.currentFilter, 'favorites');
      assert.equal(f.pending.at(-1).op, 'favorite.list');
      assert.equal(f.pending.at(-1).args.offset, 0);
      f.pending.at(-1).resolve(page(all.slice(1))); await more;
      assert.deepEqual(f.live.items.map(item => item.ref), all.slice(1).map(item => item.ref));
      assert.equal(f.live.items.length, 100);
      assert.equal(f.live.items.at(-1).ref, 'ref-100');
    } else {
      assert.equal(f.live.currentFilter, 'category:new');
      const moreRequest = await confirmCategory(f);
      assert.equal(moreRequest.args.categoryRef, 'new');
      assert.equal(moreRequest.args.offset, 100);
      moreRequest.resolve(page([row('category-more')])); await more;
      assert.deepEqual(f.live.items.map(item => item.ref), ['category-row', 'category-more']);
    }
    assert.equal(f.pending.filter(p => p.op === 'favorite.set').length, 1);
  });
}
