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
  assert.equal(f.pending[4].args.categoryRef, 'cat');
  f.pending[4].resolve(page([row('b1', 'b')]));
  f.pending[5].resolve(page([]));
  await category;
  const favorites = f.live.load('favorites');
  assert.equal(f.pending[6].op, 'favorite.list');
  f.pending[6].resolve(page([]));
  f.pending[7].resolve(page([]));
  await favorites;
  assert.deepEqual(f.data.catalogs.channels, []);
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
function startup() {
  const nodes = {}, events = {}, sent = [];
  for (const id of ['shell', 'setup', 'playlist-form', 'playlist-url', 'setup-status', 'import-playlist', 'demo-mode', 'classic-mode']) {
    nodes[id] = {value: '', focus() {}};
  }
  const demo = {catalogs: {channels: [{id: 'demo'}], movies: [], series: []}};
  const window = {FervoData: demo, FervoApi: apiClient, FervoLive: {create}, addEventListener(name, fn) { events[name] = fn; }};
  const timers = new Map(); let timer = 0;
  vm.runInNewContext(fs.readFileSync(require.resolve('../../startup.js'), 'utf8'), {
    window, location: {search: '?host=android'}, sessionStorage: {getItem() {}},
    setTimeout(fn) { timers.set(++timer, fn); return timer; }, clearTimeout(id) { timers.delete(id); },
    document: {getElementById(id) { return nodes[id]; }, createElement() { return {}; }, body: {appendChild() {}}}
  });
  const port = {postMessage(raw) { if (raw !== 'fervo-design-ready-v1') sent.push(JSON.parse(raw)); }};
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
  assert.deepEqual(f.sent.map(r => r.op), ['source.state', 'catalog.list', 'catalog.categories']);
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
