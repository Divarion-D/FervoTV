'use strict';
const {test, before, after} = require('node:test');
const assert = require('node:assert/strict');
const http = require('node:http');
const https = require('node:https');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {execFileSync} = require('node:child_process');
const {createHash} = require('node:crypto');
const {chromium} = require('../../tools/node_modules/playwright');
const acorn = require('../../tools/node_modules/acorn');
const repo = path.resolve(__dirname, '../../../..');
const scripts = ['web-ui/api/contract.js', ...['store', 'transport', 'parsers', 'api'].map(name => `platforms/webos/data/${name}.js`)];
const sentinel = 'synthetic-private-70';
const epgSecret = 'private-epg/70';
const rawEpgSecret = 'pr%69vate%2fEpG%3a70+value';
let server, origin, provider, remote, browser, tls, tlsOrigin, certificates;
const requests = [];
const rotatingHeaders = new Set();
function playlist(prefix = 'News', count = 3) {
  return '#EXTM3U\n' + Array.from({length: count}, (_, i) =>
    `#EXTINF:-1 tvg-id="same" group-title="General",${prefix} ${i}\nhttps://media.invalid/channel/${i}.m3u8\n`).join('');
}
function listen(handler) {
  return new Promise(resolve => {
    const instance = http.createServer(handler);
    instance.listen(0, '127.0.0.1', () => resolve(instance));
  });
}
before(async () => {
  certificates = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-data-tls-'));
  execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '1',
    '-subj', '/CN=localhost', '-keyout', path.join(certificates, 'key.pem'), '-out', path.join(certificates, 'cert.pem')], {stdio: 'ignore'});
  tls = https.createServer({key: fs.readFileSync(path.join(certificates, 'key.pem')), cert: fs.readFileSync(path.join(certificates, 'cert.pem'))}, (req, res) => {
    res.setHeader('Access-Control-Allow-Origin', '*'); res.end(playlist());
  });
  await new Promise(resolve => tls.listen(0, '127.0.0.1', resolve));
  tlsOrigin = `https://127.0.0.1:${tls.address().port}`;
  provider = await listen((req, res) => {
    const url = new URL(req.url, 'http://fixture.invalid');
    requests.push({path: url.pathname, userAgent: req.headers['user-agent'], referer: req.headers.referer});
    if (url.pathname !== '/deny') res.setHeader('Access-Control-Allow-Origin', '*');
    if (url.pathname === '/redirect') { res.writeHead(302, {Location: '/allowed'}); res.end(); return; }
    res.setHeader('Content-Type', 'text/plain; charset=utf-8');
    if (url.pathname === '/interrupted' || url.pathname === '/slow') {
      res.write(playlist('Staging', 110));
      const timer = setTimeout(() => {
        if (url.pathname === '/interrupted') res.destroy(); else res.end(playlist('Tail', 110).split('\n').slice(1).join('\n'));
      }, url.pathname === '/slow' ? 10000 : 150);
      res.on('close', () => clearTimeout(timer));
      return;
    }
    if (url.pathname === '/xmltv.php' || url.pathname === '/epg') {
      res.end('<?xml version="1.0"?><tv><channel id="same"><display-name>News</display-name></channel>' +
        '<programme channel="same" start="20261213080000 +0300" stop="20261213090000 +0300"><title>Morning</title></programme></tv>'); return;
    }
    if (url.pathname === '/dtd') { res.end('<!DOCTYPE tv [<!ENTITY x SYSTEM "file:///private">]><tv></tv>'); return; }
    if (url.pathname.endsWith('/player_api.php')) {
      const action = url.searchParams.get('action');
      const pendingAccount = url.searchParams.get('username') === 'pending-user';
      if ((url.pathname === '/broken/player_api.php' || pendingAccount) && action === 'get_live_streams') { res.end('{"error":"fixture failure"}'); return; }
      const records = {
        get_live_streams: [{stream_id: 7, name: 'News', category_id: 1, epg_channel_id: 'same'}],
        get_vod_streams: [{stream_id: 7, name: 'Film', category_id: 1, container_extension: 'mp4'}],
        get_series: [{series_id: 7, name: 'Series', category_id: 1}],
        get_series_info: {episodes: {1: [{id: '7', title: 'Episode', episode_num: 1,
          container_extension: url.pathname === '/array-extension/player_api.php' ? ['mp4'] : 'mp4'}]}}
      };
      res.end(JSON.stringify(records[action] || {user_info: {auth: 1, status: pendingAccount ? 'Disabled' : 'Active', active_cons: '1',
        max_connections: pendingAccount ? '9' : '2', exp_date: pendingAccount ? '0' : '1900000000'}})); return;
    }
    if (url.pathname === '/invalid') { res.end('#EXTM3U\n#EXTINF:-1,Unfinished'); return; }
    if (url.pathname === '/double-extinf') { res.end(playlist('Staging', 110) + '#EXTINF:-1,Missing URL\n#EXTINF:-1,Next\nhttps://media.invalid/next.m3u8\n'); return; }
    if (url.pathname === '/epg-secret') { res.end(playlist(epgSecret + ' ' + encodeURIComponent(epgSecret))); return; }
    if (url.pathname === '/raw-epg-secret') { res.end(playlist(rawEpgSecret).replace(/group-title="General"/g, 'group-title="' + rawEpgSecret + '"')); return; }
    if (url.pathname === '/header-secret') {
      res.end(playlist(epgSecret).replace('#EXTM3U', `#EXTM3U x-tvg-url="${remote}/epg?token=${encodeURIComponent(epgSecret)}"`)); return;
    }
    if (url.pathname === '/rotating-header') {
      const body = playlist(epgSecret);
      res.end(rotatingHeaders.has(req.url) ? body : body.replace('#EXTM3U', `#EXTM3U x-tvg-url="${remote}/epg?token=${encodeURIComponent(epgSecret)}"`));
      rotatingHeaders.add(req.url); return;
    }
    if (url.pathname === '/with-epg') { res.end(playlist().replace('#EXTM3U', `#EXTM3U x-tvg-url="${remote}/epg"`)); return; }
    if (url.pathname === '/bad-epg-header') { res.end(playlist().replace('#EXTM3U', `#EXTM3U x-tvg-url="${remote}/dtd"`)); return; }
    if (url.pathname === '/duplicates') { const row = playlist().split('\n').slice(1, 3).join('\n') + '\n'; res.end('#EXTM3U\n' + row + row); return; }
    res.end(playlist('News', url.pathname === '/many' ? 225 : 3));
  });
  remote = `http://127.0.0.1:${provider.address().port}`;
  server = await listen((req, res) => {
    const file = new URL(req.url, 'http://fixture.invalid').pathname.slice(1);
    if (file === 'bridge.html') {
      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      res.end('<div id="shell"></div><div id="setup"><form id="playlist-form">' +
        '<select id="startup-type"><option value="M3U">M3U</option></select><div id="startup-account">' +
        '<input id="startup-user"><input id="startup-password"></div><input id="playlist-url">' +
        '<button id="import-playlist">Import</button></form><p id="setup-status"></p>' +
        '<button id="demo-mode">Demo</button><button id="classic-mode">Classic</button></div>' +
        scripts.concat(['web-ui/api/client.js', 'web-ui/api/live.js', 'web-ui/api/sources.js', 'web-ui/api/guide.js', 'web-ui/api/settings.js', 'web-ui/demo-data.js',
          'platforms/webos/data/bootstrap.js', 'web-ui/startup.js']).map(name => `<script src="/${name}"></script>`).join('')); return;
    }
    if (file === 'app.js') { res.end('window.FervoAppStarted = true;'); return; }
    if (!file) {
      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      res.end(scripts.map(name => `<script src="/${name}"></script>`).join('')); return;
    }
    if (scripts.includes(file) || ['platforms/webos/data/bootstrap.js', 'web-ui/api/client.js', 'web-ui/api/live.js',
      'web-ui/api/sources.js', 'web-ui/api/guide.js', 'web-ui/api/settings.js', 'web-ui/demo-data.js', 'web-ui/startup.js'].includes(file)) {
      res.setHeader('Content-Type', 'text/javascript; charset=utf-8'); res.end(fs.readFileSync(path.join(repo, file))); return;
    }
    res.writeHead(404); res.end();
  });
  origin = `http://127.0.0.1:${server.address().port}`;
  browser = await chromium.launch({headless: true, executablePath: process.env.CHROMIUM_EXECUTABLE || '/usr/bin/google-chrome'});
});
after(async () => {
  if (browser) await browser.close();
  for (const instance of [server, provider, tls]) if (instance) await new Promise(resolve => instance.close(resolve));
  if (certificates) fs.rmSync(certificates, {recursive: true, force: true});
});
async function fixture(t) {
  const context = await browser.newContext();
  t.after(() => context.close());
  const page = await context.newPage();
  await page.goto(origin);
  const name = 'recovery-' + Math.random();
  await page.evaluate(async name => {
    window.store = await FervoWebOSData.open(name); window.api = FervoWebOSData.create(store);
  }, name);
  const call = (op, args = {}) => page.evaluate(async ({op, args}) => {
    try { return await api.call(op, args); } catch (e) { return {error: e.code}; }
  }, {op, args});
  const add = async (url = remote + '/allowed', title = 'Provider') => call('source.add', {title, connection: {type: 'M3U', url}});
  const reopen = async () => {
    await page.evaluate(() => store.close());
    await page.reload();
    await page.evaluate(async name => { window.store = await FervoWebOSData.open(name); window.api = FervoWebOSData.create(store); }, name);
  };
  return {page, call, add, reopen, context};
}

test('changed runtime JS has ES5 syntax; parser framing handles byte-sized chunks', async t => {
  for (const name of ['store', 'transport', 'parsers', 'api', 'bootstrap']) {
    acorn.parse(fs.readFileSync(path.join(repo, `platforms/webos/data/${name}.js`), 'utf8'), {ecmaVersion: 5});
  }
  const f = await fixture(t);
  const result = await f.page.evaluate(async () => {
    const rows = [], json = FervoWebOSData.jsonArray(row => rows.push(row));
    const text = JSON.stringify([{name: 'escaped \\" } [ {', nested: [1, {}]}, {name: 'Two'}]);
    for (const ch of text) await json.feed(ch, false);
    await json.feed('', true);
    let bad;
    try { await FervoWebOSData.jsonArray(() => {}).feed('[{},]', true); } catch (e) { bad = e.code; }
    return {rows, bad};
  });
  assert.equal(result.rows.length, 2);
  assert.equal(result.rows[1].name, 'Two');
  assert.equal(result.bad, 'INVALID_SOURCE');
});

test('overlapping IDs stay isolated; favorites, positions and settings survive document restart', async t => {
  const f = await fixture(t);
  const a = await f.add(remote + '/allowed?password=' + sentinel, 'First');
  const b = await f.add(remote + '/allowed?other=1', 'Second');
  assert.ok(a.sourceId && b.sourceId && a.sourceId !== b.sourceId);
  assert.match(a.sourceId, /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
  await f.call('source.select', {sourceId: null});
  const items = (await f.call('catalog.list')).items;
  assert.equal(items.length, 6);
  const first = items.find(row => row.sourceId === a.sourceId), second = items.find(row => row.sourceId === b.sourceId);
  assert.notEqual(first.ref, second.ref);
  assert.notEqual(first.favoriteGroup, second.favoriteGroup);
  assert.equal(await f.call('favorite.set', {ref: first.ref, enabled: true}), true);
  assert.deepEqual(await f.call('position.set', {ref: first.ref, positionMs: 12000, durationMs: 60000}), {positionMs: 12000, durationMs: 60000, watched: false});
  assert.equal((await f.call('settings.set', {values: {theme: 'pine', muted: true}})).values.theme, 'pine');
  const safe = JSON.stringify([await f.call('source.list'), items, await f.call('history.list'), await f.call('settings.get')]);
  assert.ok(!safe.includes(sentinel));
  assert.ok(!safe.includes('https://media.invalid'));
  await f.reopen();
  assert.deepEqual(await f.call('position.get', {ref: first.ref}), {error: 'UNKNOWN_REF'});
  const restored = (await f.call('catalog.list', {sourceId: a.sourceId})).items[0];
  assert.equal(restored.favorite, true);
  assert.equal((await f.call('position.get', {ref: restored.ref})).positionMs, 12000);
  assert.equal((await f.call('catalog.list', {sourceId: b.sourceId})).items[0].favorite, false);
  assert.equal((await f.call('settings.get')).values.muted, true);
  assert.deepEqual(await f.call('settings.set', {values: {pass: sentinel}}), {error: 'INVALID'});
  await f.call('source.remove', {sourceId: a.sourceId, confirmed: true});
  assert.equal((await f.call('source.state')).primaryId, b.sourceId);
  assert.ok((await f.call('source.retry')).savedAtMs);
  assert.equal((await f.call('catalog.list', {sourceId: b.sourceId})).items.length, 3);
});

test('interrupted import never publishes staging; reopen reclaims it and retains edits', async t => {
  const f = await fixture(t), s = await f.add();
  const before = (await f.call('catalog.list')).items;
  await f.call('favorite.set', {ref: before[0].ref, enabled: true});
  const result = await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/interrupted'}});
  assert.equal(result.error, 'NETWORK_CORS_TLS');
  assert.deepEqual((await f.call('catalog.list')).items.map(row => row.title), before.map(row => row.title));
  assert.equal((await f.call('catalog.list')).items[0].favorite, true);
  await f.reopen();
  assert.equal((await f.call('catalog.list')).items.length, 3);
  const counts = await f.page.evaluate(async () => store.transaction(['rows'], 'readonly', (tx, done) => {
    tx.objectStore('rows').count().onsuccess = e => done(e.target.result);
  }));
  assert.equal(counts, 4); // Three channels plus their category; staging was deleted.
});

test('quota fault during a batch or final publication preserves active generation and user stores', async t => {
  const f = await fixture(t), s = await f.add();
  const row = (await f.call('catalog.list')).items[0];
  await f.call('favorite.set', {ref: row.ref, enabled: true});
  await f.call('position.set', {ref: row.ref, positionMs: 10, durationMs: 100000});
  for (const phase of ['batch', 'publish']) {
    await f.page.evaluate(phase => {
      const put = IDBObjectStore.prototype.put;
      window.restorePut = () => { IDBObjectStore.prototype.put = put; };
      IDBObjectStore.prototype.put = function (value, ...keys) {
        if (phase === 'batch' && this.name === 'rows' && value.order === 150 ||
            phase === 'publish' && this.name === 'sources' && value.pending === false) {
          throw new DOMException('Synthetic quota fault', 'QuotaExceededError');
        }
        return put.call(this, value, ...keys);
      };
    }, phase);
    const result = await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/many'}});
    assert.equal(result.error, 'QUOTA');
    await f.page.evaluate(() => restorePut());
    await f.reopen();
    const saved = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
    assert.equal(saved.connection.url, remote + '/allowed');
    assert.equal(saved.pendingConnection.url, remote + '/many');
    const fresh = (await f.call('catalog.list')).items;
    assert.equal(fresh.length, 3); assert.equal(fresh[0].favorite, true);
    assert.equal((await f.call('position.get', {ref: fresh[0].ref})).positionMs, 10);
  }
});

test('CORS allowed/denied, untrusted TLS, redirect and mandatory headers use real browser networking', async t => {
  const f = await fixture(t);
  const allowed = await f.add(); assert.ok(allowed.sourceId);
  assert.deepEqual(await f.add(remote + '/deny'), {error: 'NETWORK_CORS_TLS'});
  assert.deepEqual(await f.add(remote + '/redirect'), {error: 'NETWORK_CORS_TLS'});
  assert.deepEqual(await f.add(tlsOrigin + '/allowed'), {error: 'NETWORK_CORS_TLS'});
  const count = requests.length;
  assert.deepEqual(await f.call('source.add', {connection: {type: 'M3U', url: remote + '/allowed', userAgent: 'required-agent'}}), {error: 'UNSUPPORTED_HEADERS'});
  assert.deepEqual(await f.call('source.add', {connection: {type: 'M3U', url: remote + '/allowed', referer: origin}}), {error: 'UNSUPPORTED_HEADERS'});
  assert.equal(requests.length, count);
  assert.ok(requests.filter(row => row.path === '/allowed').every(row => !row.referer));
  assert.equal((await f.call('catalog.list', {sourceId: allowed.sourceId})).items.length, 3);
});

test('bounded pages, categories, prefix search and successful refresh invalidate refs', async t => {
  const f = await fixture(t), s = await f.add(remote + '/many');
  const refs = [];
  for (let offset = 0; offset < 225; offset += 100) {
    const page = await f.call('catalog.list', {offset, limit: 100});
    refs.push(...page.items.map(row => row.ref));
    assert.equal(page.nextOffset, offset < 200 ? offset + 100 : null);
  }
  assert.equal(new Set(refs).size, 225);
  assert.deepEqual(await f.call('catalog.list', {limit: 101}), {error: 'INVALID'});
  const category = (await f.call('catalog.categories')).items[0];
  assert.equal(category.title, 'General'); assert.equal(category.count, 225);
  assert.equal((await f.call('catalog.list', {categoryRef: category.ref, offset: 200})).items.length, 25);
  assert.equal((await f.call('search.list', {query: 'News 224'})).items.length, 1);
  await f.call('favorite.set', {ref: refs[0], enabled: true});
  assert.equal((await f.call('source.refresh', {sourceId: s.sourceId})).error, undefined);
  assert.deepEqual(await f.call('favorite.set', {ref: refs[0], enabled: false}), {error: 'UNKNOWN_REF'});
  assert.equal((await f.call('favorite.list')).items.length, 1);
});

test('Xtream live/movie/series/episodes and XMLTV share source-scoped identities', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {title: 'Xtream', connection: {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel}});
  assert.ok(s.sourceId);
  const live = (await f.call('catalog.list')).items[0];
  const film = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  assert.equal(new Set([live.ref, film.ref, series.ref]).size, 3);
  const episodes = await f.call('catalog.episodes', {ref: series.ref});
  assert.equal(episodes.items[0].kind, 'episode');
  assert.equal(episodes.items[0].season, 1);
  assert.equal((await f.call('source.check', {sourceId: s.sourceId})).maxConnections, 2);
  assert.ok((await f.call('epg.refresh', {sourceId: s.sourceId})).savedAtMs);
  const fromMs = Date.parse('2026-12-13T05:30:00Z');
  assert.deepEqual(await f.call('epg.window', {ref: live.ref, fromMs, toMs: fromMs + 3600000}),
    [{fromMs: Date.parse('2026-12-13T05:00:00Z'), toMs: Date.parse('2026-12-13T06:00:00Z'), title: 'Morning'}]);
  const safe = JSON.stringify([s, live, film, series, episodes, await f.call('source.list')]);
  assert.ok(!safe.includes(sentinel)); assert.ok(!safe.includes('synthetic-user'));
});

test('DTD, unfinished M3U and absent streaming support fail without replacing cache', async t => {
  const f = await fixture(t), s = await f.add();
  assert.deepEqual(await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/invalid'}}), {error: 'INVALID_SOURCE'});
  assert.equal((await f.call('catalog.list')).items.length, 3);
  assert.deepEqual(await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/allowed', epgUrl: remote + '/dtd'}}).then(() => f.call('epg.refresh', {sourceId: s.sourceId})), {error: 'UNSUPPORTED_XML'});
  await f.page.evaluate(() => { window.ReadableStream = undefined; });
  assert.deepEqual(await f.call('source.refresh', {sourceId: s.sourceId}), {error: 'UNSUPPORTED_STREAMING'});
  assert.equal((await f.call('catalog.list')).items.length, 3);
});

test('protocol cancellation aborts pending import and leaves last whole catalog', async t => {
  const f = await fixture(t), s = await f.add();
  await f.page.evaluate(({sourceId, url}) => {
    window.importReply = api.reply(JSON.stringify({v: 1, id: '70', op: 'source.update', args: {sourceId, connection: {type: 'M3U', url}}}));
  }, {sourceId: s.sourceId, url: remote + '/slow'});
  await f.page.waitForFunction(async () => {
    const state = await api.call('source.state'); return state.loading;
  });
  const cancel = await f.page.evaluate(async () => {
    const result = await api.reply(JSON.stringify({v: 1, id: '71', op: 'request.cancel', args: {id: '70'}}));
    return {cancel: JSON.parse(result), original: JSON.parse(await window.importReply)};
  });
  assert.equal(cancel.cancel.value.cancelled, true); assert.equal(cancel.original.error, 'CANCELLED');
  assert.equal((await f.call('catalog.list')).items.length, 3);
  const bad = await f.page.evaluate(async () => JSON.parse(await api.reply(JSON.stringify({v: 0, id: '72', op: 'source.list', args: {}}))));
  assert.equal(bad.error, 'VERSION');
});

test('webOS bootstrap connects the unchanged shared startup through a real MessageChannel', async t => {
  const f = await fixture(t);
  await f.page.goto(origin + '/bridge.html?mode=tv&host=android');
  await f.page.waitForFunction(() => !document.getElementById('import-playlist').disabled);
  assert.equal(await f.page.locator('#classic-mode').isVisible(), false);
  await f.page.locator('#playlist-url').fill(remote + '/allowed');
  await f.page.locator('#import-playlist').click();
  await f.page.waitForFunction(() => window.FervoAppStarted === true);
  assert.equal(await f.page.evaluate(() => FervoData.catalogs.channels.length), 3);
  await f.page.reload();
  await f.page.waitForFunction(() => window.FervoAppStarted === true);
  assert.equal(await f.page.evaluate(() => FervoData.catalogs.channels.length), 3);
});

test('duplicate occurrences remain distinct while indexed favorites/history use one persistent identity', async t => {
  const f = await fixture(t);
  const s = await f.add(remote + '/duplicates');
  const rows = (await f.call('catalog.list')).items;
  assert.equal(rows.length, 2); assert.notEqual(rows[0].ref, rows[1].ref);
  assert.equal(rows[0].favoriteGroup, rows[1].favoriteGroup);
  await f.call('favorite.set', {ref: rows[1].ref, enabled: true});
  await f.call('position.set', {ref: rows[1].ref, positionMs: 42, durationMs: 100000});
  const favorites = await f.call('favorite.list', {limit: 1});
  assert.equal(favorites.items.length, 1); assert.equal(favorites.nextOffset, null);
  const history = await f.call('history.list');
  assert.equal(history.items.length, 1); assert.equal(history.items[0].positionMs, 42);
  await f.call('history.remove', {ref: rows[0].ref});
  assert.equal((await f.call('history.list')).items.length, 0);
  assert.equal((await f.call('favorite.list')).items.length, 1);
  await f.call('source.refresh', {sourceId: s.sourceId});
  assert.equal((await f.call('favorite.list')).items.length, 1);
});

test('public fields redact explicit/discovered EPG and server query credentials', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {title: epgSecret, label: encodeURIComponent(epgSecret), connection: {
    type: 'M3U', url: remote + '/epg-secret', epgUrl: remote + '/epg?token=' + encodeURIComponent(epgSecret)
  }});
  assert.ok(s.sourceId);
  const row = (await f.call('catalog.list')).items[0];
  await f.call('favorite.set', {ref: row.ref, enabled: true});
  await f.call('position.set', {ref: row.ref, positionMs: 12000, durationMs: 100000});
  const replies = [s, await f.call('source.list'), await f.call('catalog.list'), await f.call('catalog.categories'),
    await f.call('favorite.list'), await f.call('history.list')];
  await f.reopen();
  replies.push(await f.call('catalog.list'));
  replies.push(await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/header-secret', epgUrl: ''}}));
  replies.push(await f.call('catalog.list'));
  replies.push(await f.call('source.add', {title: epgSecret, connection: {
    type: 'XTREAM', server: remote + '?token=' + encodeURIComponent(epgSecret), user: 'synthetic-user', pass: sentinel
  }}));
  const rotating = await f.call('source.add', {title: epgSecret, connection: {type: 'M3U', url: remote + '/rotating-header?id=' + Math.random()}});
  await f.call('source.refresh', {sourceId: rotating.sourceId});
  replies.push(await f.call('source.list'), await f.call('catalog.list', {sourceId: rotating.sourceId}));
  const safe = JSON.stringify(replies);
  assert.ok(!safe.includes(epgSecret)); assert.ok(!safe.includes(encodeURIComponent(epgSecret)));
  assert.ok(!safe.includes(sentinel));
});

test('a second EXTINF without a URL rolls back the incomplete import across chunks', async t => {
  const f = await fixture(t), s = await f.add();
  const row = (await f.call('catalog.list')).items[0];
  await f.call('favorite.set', {ref: row.ref, enabled: true});
  assert.deepEqual(await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/double-extinf'}}), {error: 'INVALID_SOURCE'});
  await f.reopen();
  const rows = (await f.call('catalog.list')).items;
  assert.equal(rows.length, 3); assert.equal(rows[0].title, 'News 0'); assert.equal(rows[0].favorite, true);
  const framing = await f.page.evaluate(async () => {
    const parser = FervoWebOSData.m3u(() => {});
    await parser.feed('#EXTM3U\n#EXTINF:-1,Missing URL\n', false);
    try { await parser.feed('#EXTINF:-1,Next\nhttps://media.invalid/next.m3u8\n', true); }
    catch (e) { return e.code; }
  });
  assert.equal(framing, 'INVALID_SOURCE');
});

test('startup correction reuses the only uncached source and its selection', async t => {
  const f = await fixture(t);
  assert.deepEqual(await f.call('source.add', {startup: true, connection: {type: 'M3U', url: remote + '/invalid'}}), {error: 'INVALID_SOURCE'});
  const failed = await f.call('source.state');
  assert.equal(failed.items.length, 1);
  const id = failed.items[0].sourceId;
  const fixed = await f.call('source.add', {startup: true, connection: {type: 'M3U', url: remote + '/allowed'}});
  assert.equal(fixed.sourceId, id);
  await f.reopen();
  const ready = await f.call('source.state');
  assert.equal(ready.items.length, 1); assert.equal(ready.primaryId, id); assert.equal(ready.selected, id);
  assert.equal(ready.pending, false); assert.equal((await f.call('catalog.list')).items.length, 3);
  const additional = await f.call('source.add', {startup: true, connection: {type: 'M3U', url: remote + '/many'}});
  assert.notEqual(additional.sourceId, id); assert.equal((await f.call('source.state')).selected, id);
});

test('failed provider changes keep active connection for uncached episodes until publication', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'XTREAM', server: remote + '/old', user: 'old-user', pass: 'old-pass'}});
  const before = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
  const fail = await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'XTREAM', server: remote + '/broken', user: 'new-user', pass: 'new-pass'}});
  assert.equal(fail.error, 'INVALID_SOURCE');
  await f.reopen();
  const saved = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
  assert.deepEqual(saved.connection, before.connection); assert.equal(saved.generation, before.generation);
  assert.equal(saved.pendingConnection.server, remote + '/broken');
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const start = requests.length;
  assert.equal((await f.call('catalog.episodes', {ref: series.ref})).items[0].title, 'Episode');
  assert.deepEqual(requests.slice(start).map(row => row.path), ['/old/player_api.php']);
  const success = await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'XTREAM', server: remote + '/next', user: 'new-user', pass: 'new-pass'}});
  assert.equal(success.error, undefined);
  const published = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
  assert.equal(published.connection.server, remote + '/next'); assert.equal(published.pendingConnection, undefined);
  assert.notEqual(published.generation, before.generation);
  assert.deepEqual(await f.call('catalog.episodes', {ref: series.ref}), {error: 'UNKNOWN_REF'});
});

test('episode history and actionable progress survive catalog refresh without loading series', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel}});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const episode = (await f.call('catalog.episodes', {ref: series.ref})).items[0];
  const expected = {positionMs: 15000, durationMs: 120000, watched: false};
  assert.deepEqual(episode.progress, {positionMs: 0, durationMs: 0, watched: false});
  await f.call('position.set', {ref: episode.ref, ...expected});
  assert.deepEqual((await f.call('catalog.episodes', {ref: series.ref})).items[0].progress, expected);
  await f.call('source.refresh', {sourceId: s.sourceId});
  await f.reopen();
  const start = requests.length;
  const history = await f.call('history.list');
  assert.equal(history.items.length, 1); assert.equal(history.items[0].title, 'Series');
  assert.equal(history.items[0].kind, 'series'); assert.equal(history.items[0].playback.title, 'Episode');
  assert.deepEqual(history.items[0].progress, expected);
  assert.deepEqual(await f.call('position.get', {ref: history.items[0].playback.ref}), expected);
  const media = await f.page.evaluate(ref => api.media(ref), history.items[0].playback.ref);
  assert.equal(media.source.src, remote + '/series/synthetic-user/' + sentinel + '/7.mp4');
  assert.equal(requests.length, start);
  await f.call('history.remove', {ref: history.items[0].playback.ref});
  assert.equal((await f.call('history.list')).items.length, 0);
});

test('movie progress follows core 95 percent and ten-second completion thresholds', async t => {
  const f = await fixture(t);
  await f.call('source.add', {connection: {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel}});
  const movie = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  assert.deepEqual(movie.progress, {positionMs: 0, durationMs: 0, watched: false});
  for (const [positionMs, durationMs, watched, saved] of [
    [949999, 1000000, false, 949999], [950000, 1000000, true, 0],
    [89999, 100000, false, 89999], [90000, 100000, true, 0], [12000, 0, false, 12000]
  ]) {
    const expected = {positionMs: saved, durationMs, watched};
    assert.deepEqual(await f.call('position.set', {ref: movie.ref, positionMs, durationMs}), expected);
    assert.deepEqual((await f.call('catalog.list', {kind: 'movie'})).items[0].progress, expected);
  }
  await f.reopen();
  assert.deepEqual((await f.call('catalog.list', {kind: 'movie'})).items[0].progress, {positionMs: 12000, durationMs: 0, watched: false});
});

test('explicit EPG address wins and discovered addresses are replaced on every successful import', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'M3U', url: remote + '/bad-epg-header', epgUrl: remote + '/epg'}});
  assert.ok((await f.call('epg.refresh', {sourceId: s.sourceId})).savedAtMs);
  await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/with-epg', epgUrl: ''}});
  assert.ok((await f.call('epg.refresh', {sourceId: s.sourceId})).savedAtMs);
  await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/allowed'}});
  await f.reopen();
  const start = requests.length;
  assert.deepEqual(await f.call('epg.refresh', {sourceId: s.sourceId}), {error: 'UNSUPPORTED_SOURCE'});
  assert.equal(requests.length, start);
});

test('far pages read user state only for returned rows and keep offsets across sources', async t => {
  const f = await fixture(t);
  await f.add(remote + '/many'); await f.add(remote + '/many');
  await f.call('source.select', {sourceId: null});
  await f.page.evaluate(() => {
    const get = IDBObjectStore.prototype.get;
    window.userReads = 0;
    IDBObjectStore.prototype.get = function (...args) {
      if (this.name === 'users') window.userReads++;
      return get.apply(this, args);
    };
  });
  const sources = (await f.call('source.list')).items;
  const within = await f.call('catalog.list', {sourceId: sources[0].sourceId, offset: 200, limit: 10});
  assert.equal(within.items[0].number, 201); assert.equal(within.nextOffset, 210);
  const across = await f.call('catalog.list', {offset: 230, limit: 10});
  assert.equal(across.items[0].sourceId, sources[1].sourceId); assert.equal(across.items[0].number, 6);
  assert.ok(await f.page.evaluate(() => userReads <= 22));
});

test('episode load markers are pruned with stale generations and leave other sources alone', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel}});
  await f.page.evaluate(() => store.put('meta', true, ['episodes', 'other-source', 'old', '7']));
  async function markers(id) {
    return f.page.evaluate(id => store.transaction(['meta'], 'readonly', (tx, done) => {
      tx.objectStore('meta').count(IDBKeyRange.bound(['episodes', id], ['episodes', id, []])).onsuccess = e => done(e.target.result);
    }), id);
  }
  for (let i = 0; i < 3; i++) {
    const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
    await f.call('catalog.episodes', {ref: series.ref});
    assert.equal(await markers(s.sourceId), 1);
    await f.call('source.refresh', {sourceId: s.sourceId});
    assert.equal(await markers(s.sourceId), 0);
  }
  await f.reopen();
  assert.equal(await markers(s.sourceId), 0); assert.equal(await markers('other-source'), 1);
});

test('public fields redact raw query values and mixed-case percent escapes', async t => {
  const f = await fixture(t);
  const raw = rawEpgSecret;
  const decoded = 'private/EpG:70 value';
  const variants = [raw, raw.replace(/%[0-9a-f]{2}/gi, text => text.toUpperCase()),
    decoded, encodeURIComponent(decoded), encodeURIComponent(decoded).replace(/%[0-9a-f]{2}/gi, text => text.toLowerCase())];
  const s = await f.call('source.add', {title: variants.join(' '), label: raw, connection: {
    type: 'M3U', url: remote + '/raw-epg-secret', epgUrl: remote + '/epg?token=' + raw
  }});
  assert.ok(s.sourceId);
  const row = (await f.call('catalog.list')).items[0];
  await f.call('favorite.set', {ref: row.ref, enabled: true});
  await f.call('position.set', {ref: row.ref, positionMs: 12000, durationMs: 120000});
  await f.reopen();
  const safe = JSON.stringify([s, await f.call('source.list'), await f.call('catalog.list'),
    await f.call('catalog.categories'), await f.call('favorite.list'), await f.call('history.list'),
    await f.call('search.list', {query: '[private]'})]);
  for (const variant of variants) assert.ok(!safe.includes(variant));
});

test('user state belongs to provider and account while password rotation preserves episode history', async t => {
  const f = await fixture(t), oldPass = 'old-synthetic-pass-70', newPass = 'new-synthetic-pass-70';
  const connection = (server, user, pass) => ({type: 'XTREAM', server, user, pass});
  const initial = connection(remote + '/provider-a', 'account-a', oldPass);
  const s = await f.call('source.add', {connection: initial});
  const movie = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const episode = (await f.call('catalog.episodes', {ref: series.ref})).items[0];
  await f.call('position.set', {ref: movie.ref, positionMs: 12000, durationMs: 120000});
  await f.call('position.set', {ref: episode.ref, positionMs: 15000, durationMs: 120000});
  await f.call('favorite.set', {ref: episode.ref, enabled: true});
  await f.call('source.update', {sourceId: s.sourceId, connection: {...initial, pass: newPass}});
  await f.reopen();
  const start = requests.length;
  const history = (await f.call('history.list')).items;
  assert.equal(history.length, 2);
  const resumed = history.find(row => row.playback && row.playback.kind === 'episode');
  assert.equal(resumed.positionMs, 15000);
  const media = await f.page.evaluate(ref => api.media(ref), resumed.playback.ref);
  assert.equal(media.source.src, remote + '/provider-a/series/account-a/' + newPass + '/7.mp4');
  assert.equal(requests.length, start);
  for (const next of [connection(remote + '/provider-b', 'account-a', newPass), connection(remote + '/provider-a', 'account-b', newPass)]) {
    await f.call('source.update', {sourceId: s.sourceId, connection: next});
    const film = (await f.call('catalog.list', {kind: 'movie'})).items[0];
    const show = (await f.call('catalog.list', {kind: 'series'})).items[0];
    const part = (await f.call('catalog.episodes', {ref: show.ref})).items[0];
    assert.deepEqual(film.progress, {positionMs: 0, durationMs: 0, watched: false});
    assert.deepEqual(part.progress, {positionMs: 0, durationMs: 0, watched: false});
    assert.deepEqual(await f.call('position.get', {ref: part.ref}), part.progress);
    assert.equal(part.favorite, false); assert.equal((await f.call('history.list')).items.length, 0);
    await f.call('position.set', {ref: part.ref, positionMs: 30000, durationMs: 120000});
  }
  await f.call('source.update', {sourceId: s.sourceId, connection: {...initial, pass: newPass}});
  assert.equal((await f.call('catalog.list', {kind: 'movie'})).items[0].progress.positionMs, 12000);
  assert.equal((await f.call('history.list')).items.find(row => row.playback && row.playback.kind === 'episode').positionMs, 15000);
  assert.equal((await f.call('favorite.list', {kind: 'episode'})).items.length, 1);
});

test('source.check inspects pending account after a failed account update without changing active cache', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'XTREAM', server: remote, user: 'active-user', pass: sentinel}});
  const before = (await f.call('catalog.list')).items;
  assert.equal((await f.call('source.update', {sourceId: s.sourceId, connection: {
    type: 'XTREAM', server: remote, user: 'pending-user', pass: 'pending-synthetic-pass'
  }})).error, 'INVALID_SOURCE');
  await f.reopen();
  const check = await f.call('source.check', {sourceId: s.sourceId});
  assert.equal(check.active, false); assert.equal(check.maxConnections, 9); assert.equal(check.expiresAtEpochSeconds, 0);
  assert.deepEqual((await f.call('catalog.list')).items.map(row => row.title), before.map(row => row.title));
  const saved = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
  assert.equal(saved.connection.user, 'active-user'); assert.equal(saved.pendingConnection.user, 'pending-user');
});

test('changed or removed effective XMLTV address invalidates and prunes the old EPG generation', async t => {
  const f = await fixture(t);
  const s = await f.call('source.add', {connection: {type: 'M3U', url: remote + '/rotating-header?id=' + Math.random()}});
  const fromMs = Date.parse('2026-12-13T05:30:00Z'), args = {fromMs, toMs: fromMs + 3600000};
  async function window() { return f.call('epg.window', {ref: (await f.call('catalog.list')).items[0].ref, ...args}); }
  await f.call('epg.refresh', {sourceId: s.sourceId});
  assert.equal((await window()).length, 1);
  await f.call('source.refresh', {sourceId: s.sourceId});
  await f.reopen();
  assert.deepEqual(await window(), []);
  for (const epgUrl of [remote + '/epg?version=1', remote + '/epg?version=2', '']) {
    await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/allowed', epgUrl}});
    assert.deepEqual(await window(), []);
    if (epgUrl) {
      await f.call('epg.refresh', {sourceId: s.sourceId});
      assert.equal((await window()).length, 1);
    }
  }
  const saved = await f.page.evaluate(id => store.get('sources', id), s.sourceId);
  assert.equal(saved.epgGeneration, undefined);
});

test('episode snapshots contain no credentials and disappear when both history and favorite are removed', async t => {
  const f = await fixture(t), oldPass = 'obsolete-synthetic-pass', newPass = 'rotated-synthetic-pass';
  const conn = {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: oldPass};
  const s = await f.call('source.add', {connection: conn});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const episode = (await f.call('catalog.episodes', {ref: series.ref})).items[0];
  async function users() {
    return f.page.evaluate(() => store.transaction(['users'], 'readonly', (tx, done) => {
      const rows = [];
      tx.objectStore('users').openCursor().onsuccess = e => {
        const cursor = e.target.result;
        if (cursor) { rows.push(cursor.value); cursor.continue(); } else done(rows);
      };
    }));
  }
  await f.call('position.set', {ref: episode.ref, positionMs: 15000, durationMs: 120000});
  assert.ok((await users())[0].snapshot);
  assert.ok(!JSON.stringify(await users()).includes(oldPass));
  await f.call('history.remove', {ref: episode.ref});
  assert.equal((await users())[0].snapshot, undefined);
  await f.call('favorite.set', {ref: episode.ref, enabled: true});
  await f.call('position.set', {ref: episode.ref, positionMs: 15000, durationMs: 120000});
  await f.call('history.remove', {ref: episode.ref});
  assert.ok((await users())[0].snapshot);
  await f.call('source.update', {sourceId: s.sourceId, connection: {...conn, pass: newPass}});
  await f.reopen();
  const favorite = (await f.call('favorite.list', {kind: 'episode'})).items[0];
  const media = await f.page.evaluate(ref => api.media(ref), favorite.ref);
  assert.ok(media.source.src.includes('/' + newPass + '/'));
  await f.call('favorite.set', {ref: favorite.ref, enabled: false});
  const rows = await users();
  assert.equal(rows[0].snapshot, undefined); assert.ok(!JSON.stringify(rows).includes(oldPass));
});

test('legacy user records migrate once without dropping episode progress or retaining snapshot credentials', async t => {
  const f = await fixture(t), oldPass = 'legacy/old:Secret';
  const variants = [oldPass, encodeURIComponent(oldPass), encodeURIComponent(oldPass).replace(/%[0-9a-f]{2}/gi, text => text.toLowerCase()),
    encodeURIComponent(oldPass).replace('%2F', '%2f')];
  const conn = {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: oldPass};
  const s = await f.call('source.add', {connection: conn});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  await f.call('catalog.episodes', {ref: series.ref});
  await f.page.evaluate(async ({id, conn, variants}) => {
    const saved = await store.get('sources', id);
    const row = await store.get('rows', [id, saved.generation, 'episode', '7', 0]);
    delete row.providerId; delete row.extension;
    row.title = variants.join(' '); row.category = variants.join(' ');
    await store.put('users', {key: [id, 'episode:7'], sourceId: id, identity: 'episode:7', kind: 'episode',
      position: {positionMs: 15000, durationMs: 120000, watched: false}, atMs: 1, snapshot: row,
      snapshotConnection: JSON.stringify([conn.type, conn.server + '/', conn.user, conn.pass])});
    await store.transaction(['meta'], 'readwrite', tx => tx.objectStore('meta').delete('user-account-v3'));
  }, {id: s.sourceId, conn, variants});
  await f.reopen();
  assert.equal((await f.call('history.list')).items[0].positionMs, 15000);
  await f.call('source.update', {sourceId: s.sourceId, connection: {...conn, pass: 'new-legacy-synthetic-pass'}});
  await f.reopen();
  const history = (await f.call('history.list')).items;
  assert.equal(history.length, 1); assert.equal(history[0].positionMs, 15000);
  for (const variant of variants) assert.ok(!JSON.stringify(history).includes(variant));
  const serialized = await f.page.evaluate(() => store.transaction(['users'], 'readonly', (tx, done) => {
    const rows = [];
    tx.objectStore('users').openCursor().onsuccess = e => {
      const cursor = e.target.result;
      if (cursor) { rows.push(cursor.value); cursor.continue(); } else done(JSON.stringify(rows));
    };
  }));
  for (const variant of variants) assert.ok(!serialized.includes(variant));
  assert.ok(!serialized.includes('snapshotConnection'));
});

test('unattributed legacy user records stay unbound instead of inheriting the active account', async t => {
  const f = await fixture(t), oldPass = 'unattributed-synthetic-pass';
  const old = {type: 'XTREAM', server: remote + '/old', user: 'old-user', pass: oldPass};
  const s = await f.call('source.add', {connection: old});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  await f.call('catalog.episodes', {ref: series.ref});
  const row = await f.page.evaluate(async id => {
    const saved = await store.get('sources', id);
    return store.get('rows', [id, saved.generation, 'episode', '7', 0]);
  }, s.sourceId);
  await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'XTREAM', server: remote + '/next', user: 'next-user', pass: 'next-pass'}});
  await f.page.evaluate(async ({id, row}) => {
    await store.put('users', {key: [id, 'episode:7'], sourceId: id, identity: 'episode:7', kind: 'episode',
      favorite: true, favoriteIndex: 1, position: {positionMs: 15000, durationMs: 120000, watched: false}, atMs: 1, snapshot: row});
    await store.transaction(['meta'], 'readwrite', tx => tx.objectStore('meta').delete('user-account-v3'));
  }, {id: s.sourceId, row});
  await f.reopen();
  const show = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const part = (await f.call('catalog.episodes', {ref: show.ref})).items[0];
  assert.deepEqual(part.progress, {positionMs: 0, durationMs: 0, watched: false});
  assert.equal(part.favorite, false);
  assert.equal((await f.call('history.list')).items.length, 0);
  assert.equal((await f.call('favorite.list', {kind: 'episode'})).items.length, 0);
  await f.call('position.set', {ref: part.ref, positionMs: 30000, durationMs: 120000});
  const legacy = await f.page.evaluate(id => store.get('users', [id, 'episode:7']), s.sourceId);
  assert.equal(legacy.account, undefined); assert.equal(legacy.position.positionMs, 15000);
  assert.equal(legacy.favorite, true); assert.ok(!JSON.stringify(legacy).includes(oldPass));
  await f.reopen();
  assert.equal((await f.call('history.list')).items[0].positionMs, 30000);
});

test('legacy episode URLs longer than the network limit do not block migration or history', async t => {
  const f = await fixture(t);
  const conn = {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel};
  const s = await f.call('source.add', {connection: conn});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  await f.call('catalog.episodes', {ref: series.ref});
  await f.page.evaluate(async ({id, conn}) => {
    const saved = await store.get('sources', id);
    const row = await store.get('rows', [id, saved.generation, 'episode', '7', 0]);
    delete row.extension; delete row.providerId;
    row.url = 'https://legacy.invalid/' + 'x'.repeat(5000) + '/7.mp4?token=synthetic';
    await store.put('users', {key: [id, 'episode:7'], sourceId: id, identity: 'episode:7', kind: 'episode', atMs: 1,
      position: {positionMs: 15000, durationMs: 120000, watched: false}, snapshot: row,
      snapshotConnection: JSON.stringify([conn.type, conn.server, conn.user, conn.pass])});
    await store.transaction(['meta'], 'readwrite', tx => tx.objectStore('meta').delete('user-account-v3'));
  }, {id: s.sourceId, conn});
  await f.reopen();
  assert.equal((await f.call('source.state')).cached, true);
  assert.equal((await f.call('catalog.list')).items.length, 1);
  await f.call('source.refresh', {sourceId: s.sourceId});
  await f.reopen();
  const history = (await f.call('history.list')).items;
  assert.equal(history.length, 1); assert.equal(history[0].positionMs, 15000);
  const media = await f.page.evaluate(ref => api.media(ref), history[0].playback.ref);
  assert.equal(media.source.src, remote + '/series/synthetic-user/' + sentinel + '/7.mp4');
});

test('position.get rejects a ref if the account changes after resolve and before the second source read', async t => {
  const f = await fixture(t);
  const a = {type: 'XTREAM', server: remote, user: 'account-a', pass: sentinel};
  const b = {...a, user: 'account-b'};
  const s = await f.call('source.add', {connection: a});
  let movie = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  await f.call('position.set', {ref: movie.ref, positionMs: 12000, durationMs: 120000});
  await f.call('source.update', {sourceId: s.sourceId, connection: b});
  movie = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  await f.call('position.set', {ref: movie.ref, positionMs: 30000, durationMs: 120000});
  await f.call('source.update', {sourceId: s.sourceId, connection: a});
  movie = (await f.call('catalog.list', {kind: 'movie'})).items[0];
  await f.page.evaluate(({id, ref}) => {
    const get = store.get.bind(store); let reads = 0;
    window.restoreGet = () => { store.get = get; };
    store.get = function (name, key) {
      if (name === 'sources' && key === id && ++reads === 2) {
        window.sourceReadPaused = true;
        return new Promise(resolve => { window.resumeRead = () => resolve(get(name, key)); });
      }
      return get(name, key);
    };
    window.positionReply = api.call('position.get', {ref}).then(value => ({value}), e => ({error: e.code}));
  }, {id: s.sourceId, ref: movie.ref});
  await f.page.waitForFunction(() => window.sourceReadPaused);
  await f.call('source.update', {sourceId: s.sourceId, connection: b});
  assert.equal((await f.call('catalog.list', {kind: 'movie'})).items[0].progress.positionMs, 30000);
  const reply = await f.page.evaluate(async () => { restoreGet(); resumeRead(); return positionReply; });
  assert.deepEqual(reply, {error: 'UNKNOWN_REF'});
});

test('M3U account binding uses SHA-256 of the full URL at padding boundaries and for Unicode URLs', async t => {
  const f = await fixture(t), prefix = remote + '/allowed?token=';
  const urls = [55, 56, 63, 64, 1000, 4096].map(length => prefix + 'p'.repeat(length - prefix.length));
  urls.push(prefix + encodeURIComponent('синтетический/ключ'));
  for (const url of urls) {
    const s = await f.add(url);
    const row = (await f.call('catalog.list', {sourceId: s.sourceId})).items[0];
    await f.call('favorite.set', {ref: row.ref, enabled: true});
    const account = await f.page.evaluate(id => store.transaction(['users'], 'readonly', (tx, done) => {
      tx.objectStore('users').openCursor(IDBKeyRange.bound([id], [id, []])).onsuccess = e => done(e.target.result.value.account);
    }), s.sourceId);
    assert.deepEqual(JSON.parse(account), ['M3U', 'sha256:' + createHash('sha256').update(new URL(url).href).digest('hex')]);
  }
});

test('M3U v1 account keys migrate without retaining playlist tokens or losing user state', async t => {
  const f = await fixture(t), token = 'obsolete-playlist-synthetic-token';
  const url = remote + '/allowed?token=' + token;
  const s = await f.add(url);
  const account = JSON.stringify(['M3U', url]);
  await f.page.evaluate(async ({id, account}) => {
    const saved = await store.get('sources', id);
    const row = await store.get('rows', [id, saved.generation, 'live', 0]);
    await store.put('users', {key: [id, account, row.identity], account, sourceId: id, identity: row.identity,
      kind: 'live', favorite: true, favoriteIndex: 1, position: {positionMs: 12000, durationMs: 120000, watched: false}, atMs: 1});
    await store.transaction(['meta'], 'readwrite', tx => {
      tx.objectStore('meta').put(true, 'user-account-v1'); tx.objectStore('meta').delete('user-account-v3');
    });
  }, {id: s.sourceId, account});
  await f.reopen();
  const row = (await f.call('catalog.list')).items[0];
  assert.equal(row.favorite, true); assert.equal(row.progress.positionMs, 12000);
  await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url: remote + '/allowed?token=new-synthetic-token'}});
  await f.reopen();
  const serialized = await f.page.evaluate(() => store.transaction(['users'], 'readonly', (tx, done) => {
    const users = [];
    tx.objectStore('users').openCursor().onsuccess = e => {
      const cursor = e.target.result;
      if (cursor) { users.push(cursor.value); cursor.continue(); } else done(JSON.stringify(users));
    };
  }));
  assert.ok(!serialized.includes(token));
  await f.call('source.update', {sourceId: s.sourceId, connection: {type: 'M3U', url}});
  assert.equal((await f.call('favorite.list')).items.length, 1);
});

test('v1 snapshots with discarded credentials never expose unverifiable old labels after password rotation', async t => {
  const f = await fixture(t), oldPass = 'discarded/old:Secret';
  const conn = {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: 'new-synthetic-pass'};
  const s = await f.call('source.add', {connection: conn});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  await f.call('catalog.episodes', {ref: series.ref});
  const legacy = await f.page.evaluate(async ({id, oldPass}) => {
    const saved = await store.get('sources', id);
    const row = await store.get('rows', [id, saved.generation, 'episode', '7', 0]);
    const account = JSON.stringify(['XTREAM', new URL(saved.connection.server).origin, saved.connection.user]);
    const label = oldPass + ' ' + encodeURIComponent(oldPass).replace(/%[0-9a-f]{2}/gi, text => text.toLowerCase());
    return {key: [id, account, 'episode:7'], account, sourceId: id, identity: 'episode:7', kind: 'episode',
      position: {positionMs: 15000, durationMs: 120000, watched: false}, atMs: 1,
      snapshot: {kind: 'episode', identity: row.identity, providerId: '7', extension: 'mp4', title: label,
        category: label, parentId: '7', order: 0, season: 1, episode: 1}};
  }, {id: s.sourceId, oldPass});
  await f.call('source.refresh', {sourceId: s.sourceId});
  await f.page.evaluate(async user => {
    await store.put('users', user);
    await store.transaction(['meta'], 'readwrite', tx => {
      tx.objectStore('meta').put(true, 'user-account-v1'); tx.objectStore('meta').delete('user-account-v3');
    });
  }, legacy);
  await f.reopen();
  const history = (await f.call('history.list')).items;
  assert.equal(history.length, 1); assert.equal(history[0].positionMs, 15000);
  assert.equal(history[0].playback.title, 'Без названия'); assert.equal(history[0].kind, 'series');
  assert.ok(!JSON.stringify(history).includes(oldPass)); assert.ok(!JSON.stringify(history).includes('%2f'));
});

test('all legacy snapshot labels are unsafe even with snapshotConnection when old EPG credentials are missing', async t => {
  const secret = 'old-epg/Token:70';
  const variants = [secret, encodeURIComponent(secret), encodeURIComponent(secret).replace(/%[0-9a-f]{2}/gi, text => text.toLowerCase()),
    encodeURIComponent(secret).replace('%2F', '%2f')];
  for (const version of ['original', 'v2']) {
    const f = await fixture(t);
    const conn = {type: 'XTREAM', server: remote, user: 'synthetic-user', pass: sentinel, epgUrl: remote + '/epg?token=new-synthetic-token'};
    const s = await f.call('source.add', {connection: conn});
    const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
    await f.call('catalog.episodes', {ref: series.ref});
    const old = await f.page.evaluate(async ({id, conn, label, version}) => {
      const saved = await store.get('sources', id);
      const row = await store.get('rows', [id, saved.generation, 'episode', '7', 0]);
      const account = JSON.stringify(['XTREAM', new URL(conn.server).origin, conn.user]);
      row.title = row.category = label;
      const user = {key: [id, 'episode:7'], sourceId: id, identity: 'episode:7', kind: 'episode',
        position: {positionMs: 15000, durationMs: 120000, watched: false}, atMs: 1, favorite: true, favoriteIndex: 1, snapshot: row};
      if (version === 'original') user.snapshotConnection = JSON.stringify([conn.type, conn.server, conn.user, conn.pass]);
      else { user.account = account; user.key = [id, account, 'episode:7']; }
      return user;
    }, {id: s.sourceId, conn, label: variants.join(' '), version});
    await f.call('source.refresh', {sourceId: s.sourceId});
    await f.page.evaluate(async user => {
      await store.put('users', user);
      await store.transaction(['meta'], 'readwrite', tx => {
        tx.objectStore('meta').put(true, 'user-account-v2'); tx.objectStore('meta').delete('user-account-v3');
      });
    }, old);
    await f.reopen();
    const history = (await f.call('history.list')).items;
    assert.equal(history.length, 1); assert.equal(history[0].positionMs, 15000);
    assert.equal(history[0].playback.title, 'Без названия'); assert.equal(history[0].kind, 'series');
    const favorites = await f.call('favorite.list', {kind: 'episode'});
    assert.equal(favorites.items.length, 1); assert.equal(favorites.items[0].title, 'Без названия');
    const saved = await f.page.evaluate(({id, account}) => store.get('users', [id, account, 'episode:7']),
      {id: s.sourceId, account: JSON.stringify(['XTREAM', remote, conn.user])});
    for (const variant of variants) assert.ok(!JSON.stringify([history, favorites, saved]).includes(variant));
    const show = (await f.call('catalog.list', {kind: 'series'})).items[0];
    assert.equal((await f.call('catalog.episodes', {ref: show.ref})).items[0].progress.positionMs, 15000);
    assert.equal((await f.call('history.list')).items[0].playback.title, 'Episode');
  }
});

test('previously accepted array extensions migrate to strings and do not block catalog or history', async t => {
  const f = await fixture(t);
  const conn = {type: 'XTREAM', server: remote + '/array-extension', user: 'synthetic-user', pass: sentinel};
  const s = await f.call('source.add', {connection: conn});
  const series = (await f.call('catalog.list', {kind: 'series'})).items[0];
  const episode = (await f.call('catalog.episodes', {ref: series.ref})).items[0];
  await f.call('position.set', {ref: episode.ref, positionMs: 15000, durationMs: 120000});
  await f.page.evaluate(async ({id, conn}) => {
    const saved = await store.get('sources', id);
    const row = await store.get('rows', [id, saved.generation, 'episode', '7', 0]);
    if (row.extension !== 'mp4') throw new Error('Fresh extension must be a string');
    await store.transaction(['users'], 'readwrite', tx => tx.objectStore('users').clear());
    row.extension = ['mp4'];
    await store.put('users', {key: [id, 'episode:7'], sourceId: id, identity: 'episode:7', kind: 'episode',
      position: {positionMs: 15000, durationMs: 120000, watched: false}, atMs: 1, snapshot: row,
      snapshotConnection: JSON.stringify([conn.type, conn.server, conn.user, conn.pass])});
    await store.transaction(['meta'], 'readwrite', tx => tx.objectStore('meta').delete('user-account-v3'));
  }, {id: s.sourceId, conn});
  await f.reopen();
  assert.equal((await f.call('source.state')).cached, true);
  assert.equal((await f.call('catalog.list')).items.length, 1);
  await f.call('source.refresh', {sourceId: s.sourceId});
  await f.reopen();
  const history = (await f.call('history.list')).items;
  assert.equal(history.length, 1); assert.equal(history[0].positionMs, 15000);
  const media = await f.page.evaluate(ref => api.media(ref), history[0].playback.ref);
  assert.equal(media.source.src, remote + '/array-extension/series/synthetic-user/' + sentinel + '/7.mp4');
  const saved = await f.page.evaluate(({id, account}) => store.get('users', [id, account, 'episode:7']),
    {id: s.sourceId, account: JSON.stringify(['XTREAM', remote + '/array-extension', conn.user])});
  assert.equal(saved.snapshot.extension, 'mp4');
});
