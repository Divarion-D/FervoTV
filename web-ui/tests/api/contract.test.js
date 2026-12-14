'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const contract = require('../../api/contract.js');
const api = require('../../api/client.js');

function fixture() {
  const sent = [];
  const client = api.create(raw => sent.push(JSON.parse(raw)));
  const respond = (request, value, error) => client.receive(JSON.stringify({v: 1, id: request.id, value, error}));
  return {sent, client, respond};
}

test('Kotlin and JS declare exactly the same v1 operations', () => {
  const kotlin = fs.readFileSync(path.join(__dirname,
    '../../../platforms/android/src/main/java/app/iptvplayer/webapi/WebApiContract.kt'), 'utf8');
  const names = Array.from(kotlin.matchAll(/"([a-z]+(?:\.[A-Za-z]+)?)"/g), m => m[1]);
  assert.deepEqual(names.sort(), contract.operations.slice().sort());
  assert.match(kotlin, /const val VERSION = 1/);
  assert.match(kotlin, /const val MAX_PAGE = 100/);
});

test('facade keeps identical titles from two sources separate and sends only ref to player', async () => {
  const f = fixture();
  const data = api.connect({catalogs: {channels: ['demo'], movies: ['demo'], series: ['demo']}}, f.client);
  assert.equal(data.connected, true);
  assert.deepEqual(data.catalogs, {channels: [], movies: [], series: []});
  assert.deepEqual(data.home, {feature: null, picks: []});
  const rows = [
    {ref: 'private-a', sourceId: 'source-a', title: 'Same news', kind: 'live'},
    {ref: 'private-b', sourceId: 'source-b', title: 'Same news', kind: 'live'}
  ];
  const first = data.loadPage({limit: 1});
  f.respond(f.sent[0], {items: [rows[0]], nextOffset: 1});
  assert.equal((await first).nextOffset, 1);
  const second = data.loadPage({offset: 1, limit: 1});
  f.respond(f.sent[1], {items: [rows[1]], nextOffset: null});
  await second;
  assert.deepEqual(data.catalogs.channels.map(row => row.id), ['private-a', 'private-b']);
  assert.deepEqual(data.catalogs.channels.map(row => row.sourceId), ['source-a', 'source-b']);
  const open = data.openPlayer('private-b');
  assert.deepEqual(f.sent[2].args, {ref: 'private-b'});
  f.respond(f.sent[2], {ref: 'private-b', accepted: true});
  assert.equal((await open).accepted, true);
  const favorite = data.setFavorite('private-a', true);
  assert.deepEqual(f.sent[3].args, {ref: 'private-a', enabled: true});
  f.respond(f.sent[3], true);
  await favorite;
  f.client.dispose();
});

test('old replies cannot finish a v1 request; errors are explicit', async () => {
  const f = fixture();
  const request = f.client.call('player.open', {ref: 'missing'});
  f.client.receive({v: 0, id: request.id, value: 'old'});
  f.client.receive({v: 1, id: 'toString', value: 'foreign'});
  f.respond(f.sent[0], undefined, 'UNKNOWN_REF');
  await assert.rejects(request, {code: 'UNKNOWN_REF'});
  const version = f.client.call('hello');
  f.respond(f.sent[1], undefined, 'VERSION');
  await assert.rejects(version, {code: 'VERSION'});
  await assert.rejects(f.client.call('not-an-operation'), {code: 'UNSUPPORTED'});
  const tracks = f.client.call('player.tracks');
  f.respond(f.sent[2], undefined, 'UNSUPPORTED');
  await assert.rejects(tracks, {code: 'UNSUPPORTED'});
  f.client.dispose();
});

test('reloading a nonzero offset replaces its range and a shorter final page removes the stale tail', async () => {
  const f = fixture();
  const data = api.connect({catalogs: {}}, f.client);
  const row = ref => ({ref, sourceId: 'source', kind: 'live', title: 'Same news'});
  let loading = data.loadPage({limit: 2});
  f.respond(f.sent.at(-1), {items: [row('a'), row('b')], nextOffset: 2});
  await loading;
  loading = data.loadPage({offset: 2, limit: 2});
  f.respond(f.sent.at(-1), {items: [row('c'), row('d')], nextOffset: null});
  await loading;
  loading = data.loadPage({offset: 2, limit: 2});
  f.respond(f.sent.at(-1), {items: [row('c-new'), row('d-new')], nextOffset: null});
  await loading;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a', 'b', 'c-new', 'd-new']);
  loading = data.loadPage({offset: 2, limit: 2});
  f.respond(f.sent.at(-1), {items: [row('c-last')], nextOffset: null});
  await loading;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a', 'b', 'c-last']);
  loading = data.loadPage({offset: 9007199254740991, limit: 2});
  f.respond(f.sent.at(-1), {items: [], nextOffset: null});
  await loading;
  assert.equal(data.catalogs.channels.length, 3);
  f.client.dispose();
});

test('a failed first-page refresh keeps displayed pages for subsequent pagination', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const row = ref => ({ref, sourceId: 'source', title: ref});
  let loading = data.loadPage({limit: 2});
  f.respond(f.sent.at(-1), {items: ['a', 'b'].map(row), nextOffset: 2});
  await loading;
  const displayed = data.catalogs.channels;
  loading = data.loadPage({limit: 2});
  const rejected = assert.rejects(loading, {code: 'UNAVAILABLE'});
  f.respond(f.sent.at(-1), undefined, 'UNAVAILABLE');
  await rejected;
  assert.equal(data.catalogs.channels, displayed);
  loading = data.loadPage({offset: 2, limit: 2});
  f.respond(f.sent.at(-1), {items: ['c', 'd'].map(row), nextOffset: null});
  await loading;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a', 'b', 'c', 'd']);
  loading = data.loadPage({limit: 2});
  f.respond(f.sent.at(-1), {items: ['a-new', 'b-new'].map(row), nextOffset: 2});
  await loading;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a-new', 'b-new']);
  f.client.dispose();
});

test('pages loaded during a first-page refresh survive its successful replacement', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const row = ref => ({ref, sourceId: 'source', title: ref});
  const initial = data.loadPage({limit: 2});
  f.respond(f.sent[0], {items: ['a', 'b'].map(row), nextOffset: 2});
  await initial;
  const refresh = data.loadPage({limit: 2});
  const tail = data.loadPage({offset: 2, limit: 2});
  f.respond(f.sent[2], {items: ['c-new', 'd-new'].map(row), nextOffset: null});
  await tail;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a', 'b', 'c-new', 'd-new']);
  f.respond(f.sent[1], {items: ['a-new', 'b-new'].map(row), nextOffset: 2});
  await refresh;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['a-new', 'b-new', 'c-new', 'd-new']);
  f.client.dispose();
});

test('moved refs survive tail-first refresh and truncation of their former positions', async () => {
  for (const [before, after] of [
    [['A', 'B', 'C', 'D'], ['B', 'C', 'D', 'E']],
    [['A', 'B', 'C', 'D', 'E', 'F'], ['B', 'C', 'E']]
  ]) {
    const f = fixture(), data = api.connect({catalogs: {}}, f.client);
    const row = ref => ({ref, sourceId: 'source', title: ref});
    for (let offset = 0; offset < before.length; offset += 2) {
      const loading = data.loadPage({offset, limit: 2});
      f.respond(f.sent.at(-1), {items: before.slice(offset, offset + 2).map(row),
        nextOffset: offset + 2 < before.length ? offset + 2 : null});
      await loading;
    }
    const refresh = data.loadPage({limit: 2}), firstRequest = f.sent.at(-1);
    const tail = data.loadPage({offset: 2, limit: 2}), tailRequest = f.sent.at(-1);
    f.respond(tailRequest, {items: after.slice(2).map(row), nextOffset: null});
    await tail;
    f.respond(firstRequest, {items: after.slice(0, 2).map(row), nextOffset: 2});
    await refresh;
    assert.deepEqual(data.catalogs.channels.map(item => item.ref), after);
    assert.equal(new Set(data.catalogs.channels.map(item => item.ref)).size, after.length);
    const action = data.openPlayer(after[2]);
    const rejected = assert.rejects(action, {code: 'UNKNOWN_REF'});
    f.respond(f.sent.at(-1), undefined, 'UNKNOWN_REF');
    await Promise.resolve();
    assert.equal(f.sent.at(-1).op, 'catalog.list');
    assert.equal(f.sent.at(-1).args.offset, 2);
    f.respond(f.sent.at(-1), {items: after.slice(2).map(row), nextOffset: null});
    await rejected;
    assert.deepEqual(data.catalogs.channels.map(item => item.ref), after);
    f.client.dispose();
  }
});

test('sequential pages extend the published array without rebuilding its prefix', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const row = ref => ({ref, sourceId: 'source', title: ref});
  const initial = data.loadPage({limit: 2});
  f.respond(f.sent[0], {items: ['a', 'b'].map(row), nextOffset: 2});
  await initial;
  const catalog = data.catalogs.channels, first = catalog[0];
  for (const [offset, refs, nextOffset] of [[2, ['c', 'd'], 4], [4, ['e'], null]]) {
    const loading = data.loadPage({offset, limit: 2});
    f.respond(f.sent.at(-1), {items: refs.map(row), nextOffset});
    await loading;
    assert.equal(data.catalogs.channels, catalog);
    assert.equal(catalog[0], first);
  }
  assert.deepEqual(catalog.map(item => item.ref), ['a', 'b', 'c', 'd', 'e']);
  f.client.dispose();
});

test('an evicted ref refreshes its page among 2049 rows before a new action without opening a different channel', async () => {
  const available = new Set(), calls = [];
  let generation = 0;
  const client = {call: async (op, args) => {
    calls.push({op, args});
    if (op === 'catalog.list') {
      const offset = args.offset || 0;
      const items = Array.from({length: Math.min(args.limit, 2049 - offset)}, (_, index) => {
        const ref = `ref-${offset + index}-${generation}`;
        available.add(ref);
        if (available.size > 2048) available.delete(available.values().next().value);
        return {ref, sourceId: 'source', kind: 'live', title: `Channel ${offset + index}`};
      });
      return {items, nextOffset: offset + items.length < 2049 ? offset + items.length : null};
    }
    if (!available.has(args.ref)) throw Object.assign(new Error('UNKNOWN_REF'), {code: 'UNKNOWN_REF'});
    return {ref: args.ref, accepted: true};
  }};
  const data = api.connect({catalogs: {}}, client);
  const firstArgs = {offset: 0, limit: 100};
  await data.loadPage(firstArgs);
  firstArgs.offset = 2000; // Recovery must keep the original request, rather than this caller's mutable object.
  for (let offset = 100; offset < 2049; offset += 100) await data.loadPage({offset, limit: 100});
  const oldRef = data.catalogs.channels[0].ref;
  generation++;
  await assert.rejects(data.openPlayer(oldRef), {code: 'UNKNOWN_REF'});
  assert.equal(data.catalogs.channels.length, 2049);
  assert.equal(data.catalogs.channels[0].ref, 'ref-0-1');
  assert.equal(calls.filter(call => call.op === 'player.open').length, 1);
  assert.equal((await data.openPlayer(data.catalogs.channels[0].ref)).accepted, true);
  // The same recovery applies to favorites; it never mutates a replacement channel automatically.
  available.delete(data.catalogs.channels[0].ref);
  generation++;
  await assert.rejects(data.setFavorite(data.catalogs.channels[0].ref, true), {code: 'UNKNOWN_REF'});
  assert.equal(data.catalogs.channels[0].ref, 'ref-0-2');
  assert.equal(calls.filter(call => call.op === 'favorite.set').length, 1);
});

test('a first nonzero page and disjoint ranges give the renderer a dense array', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const row = ref => ({ref, sourceId: 'source', title: ref, kind: 'live'});
  for (const [offset, refs, nextOffset] of [[2, ['c'], 3], [5, ['f'], null], [3, ['d', 'e'], 5], [2, ['c-new'], 3]]) {
    const loading = data.loadPage({offset, limit: 2});
    f.respond(f.sent.at(-1), {items: refs.map(row), nextOffset});
    await loading;
    assert.equal(Object.keys(data.catalogs.channels).length, data.catalogs.channels.length);
    assert.ok(data.catalogs.channels[0].id);
  }
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['c-new', 'd', 'e', 'f']);
  f.client.dispose();
});

test('invalid loadPage arguments do not issue a request or change the current catalogue', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const loading = data.loadPage();
  f.respond(f.sent[0], {items: [{ref: 'current', sourceId: 'source', title: 'Current'}], nextOffset: null});
  await loading;
  const current = data.catalogs.channels;
  for (const invalid of [false, 0, '', null, [], 'invalid']) await assert.rejects(data.loadPage(invalid), {code: 'INVALID'});
  assert.equal(f.sent.length, 1);
  assert.equal(data.catalogs.channels, current);
  f.client.dispose();
});

test('kind is checked before property-key coercion and always fails through a Promise', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const initial = data.loadPage();
  f.respond(f.sent[0], {items: [{ref: 'current', sourceId: 'source', title: 'Current'}], nextOffset: null});
  await initial;
  const catalog = data.catalogs.channels;
  for (const kind of [null, false, 0, {}, [], {toString: 0}, {toString() { throw new Error('coercion'); }}]) {
    let loading;
    assert.doesNotThrow(() => { loading = data.loadPage({kind}); });
    await assert.rejects(loading, {code: 'INVALID'});
  }
  assert.equal(f.sent.length, 1);
  assert.equal(data.catalogs.channels, catalog);
  const valid = data.loadPage({kind: 'live'});
  f.respond(f.sent[1], {items: [{ref: 'valid', sourceId: 'source', title: 'Valid'}], nextOffset: null});
  await valid;
  assert.equal(data.catalogs.channels[0].ref, 'valid');
  f.client.dispose();
});

test('a late ordinary response cannot replace a newer source, query or fresh read of the same selection', async () => {
  for (const [before, after] of [
    [{sourceId: 'source-a'}, {sourceId: 'source-b'}],
    [{sourceId: 'source-a', query: 'old'}, {sourceId: 'source-a', query: 'new'}],
    [{sourceId: 'source-a'}, {sourceId: 'source-a'}]
  ]) {
    const f = fixture(), data = api.connect({catalogs: {}}, f.client);
    const old = data.loadPage(before);
    const rejected = assert.rejects(old, {code: 'CANCELLED'});
    const next = data.loadPage(after);
    f.respond(f.sent[1], {items: [{ref: 'b', sourceId: after.sourceId, title: 'B'}], nextOffset: null});
    await next;
    f.respond(f.sent[0], {items: [{ref: 'a', sourceId: before.sourceId, title: 'A'}], nextOffset: null});
    await rejected;
    assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['b']);
    f.client.dispose();
  }
});

test('a late UNKNOWN_REF reread cannot restore a previous source', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const initial = data.loadPage({sourceId: 'source-a', limit: 1});
  f.respond(f.sent[0], {items: [{ref: 'a', sourceId: 'source-a', title: 'A'}], nextOffset: null});
  await initial;
  const action = data.openPlayer('a');
  const rejected = assert.rejects(action, {code: 'UNKNOWN_REF'});
  f.respond(f.sent[1], undefined, 'UNKNOWN_REF');
  await Promise.resolve();
  assert.equal(f.sent[2].args.sourceId, 'source-a');
  const next = data.loadPage({sourceId: 'source-b', limit: 1});
  f.respond(f.sent[3], {items: [{ref: 'b', sourceId: 'source-b', title: 'B'}], nextOffset: null});
  await next;
  f.respond(f.sent[2], {items: [{ref: 'a-new', sourceId: 'source-a', title: 'A'}], nextOffset: null});
  await rejected;
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['b']);
  f.client.dispose();
});

test('UNKNOWN_REF arriving after a new selection never starts an old-source reread', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const initial = data.loadPage({sourceId: 'source-a'});
  f.respond(f.sent[0], {items: [{ref: 'a', sourceId: 'source-a', title: 'A'}], nextOffset: null});
  await initial;
  const action = data.setFavorite('a', true);
  const rejected = assert.rejects(action, {code: 'UNKNOWN_REF'});
  const next = data.loadPage({sourceId: 'source-b'});
  f.respond(f.sent[2], {items: [{ref: 'b', sourceId: 'source-b', title: 'B'}], nextOffset: null});
  await next;
  f.respond(f.sent[1], undefined, 'UNKNOWN_REF');
  await rejected;
  assert.equal(f.sent.length, 3);
  assert.deepEqual(data.catalogs.channels.map(item => item.ref), ['b']);
  f.client.dispose();
});

test('a failed reread preserves the original UNKNOWN_REF after source removal', async () => {
  const f = fixture(), data = api.connect({catalogs: {}}, f.client);
  const initial = data.loadPage({sourceId: 'removed'});
  f.respond(f.sent[0], {items: [{ref: 'old', sourceId: 'removed', title: 'Old'}], nextOffset: null});
  await initial;
  const action = data.openPlayer('old');
  const rejected = assert.rejects(action, {code: 'UNKNOWN_REF'});
  f.respond(f.sent[1], undefined, 'UNKNOWN_REF');
  await Promise.resolve();
  f.respond(f.sent[2], undefined, 'INVALID');
  await rejected;
  assert.equal(f.sent.filter(request => request.op === 'player.open').length, 1);
  f.client.dispose();
});

test('cancel correlates both responses, including an already completed target', async () => {
  const f = fixture();
  const data = api.connect({catalogs: {}}, f.client);
  const request = data.openPlayer('private-a');
  const rejected = assert.rejects(request, {code: 'CANCELLED'});
  const cancel = request.cancel();
  assert.equal(f.sent[1].op, 'request.cancel');
  assert.deepEqual(f.sent[1].args, {id: request.id});
  f.respond(f.sent[1], {cancelled: true});
  f.respond(f.sent[0], undefined, 'CANCELLED');
  assert.equal((await cancel).cancelled, true);
  await rejected;
  assert.equal((await request.cancel()).cancelled, false);
  f.client.dispose();
});

test('payload bounds, transport failure, timeout and disposal settle promises', async () => {
  const f = fixture();
  await assert.rejects(f.client.call('catalog.list', false), {code: 'INVALID'});
  await assert.rejects(f.client.call('catalog.list', {query: 'x'.repeat(8192)}), {code: 'TOO_LARGE'});
  assert.equal(f.sent.length, 0);
  const request = f.client.call('catalog.list');
  const rejected = assert.rejects(request, {code: 'UNAVAILABLE'});
  f.client.dispose();
  await rejected;
  await assert.rejects(f.client.call('hello'), {code: 'UNAVAILABLE'});
  const broken = api.create(() => { throw new Error('https://SENTINEL'); });
  await assert.rejects(broken.call('hello'), {message: 'UNAVAILABLE'});
  const silent = api.create(() => {}, {timeoutMs: 1});
  await assert.rejects(silent.call('hello'), {code: 'TIMEOUT'});
  silent.dispose();
  broken.dispose();
});

test('optional player events stay separate from replies and listeners detach', () => {
  const f = fixture(), seen = [];
  const off = f.client.onEvent(event => seen.push(event));
  const event = {v: 1, event: 'player.state', subscription: 'sub-1', sequence: 0, value: {ref: 'private-a'}};
  f.client.receive(event);
  f.client.receive({...event, v: 0});
  f.client.receive({...event, event: 'unknown'});
  off();
  f.client.receive(event);
  assert.deepEqual(seen, [event]);
  f.client.dispose();
});
