'use strict';
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const {randomUUID} = require('node:crypto');
const contract = require('../../web-ui/api/contract.js');
const locales = require('../build-web-locales.cjs');
const languages = ['', ...locales.resources().languages.map(item => item.code)];
const root = path.resolve(__dirname, '../..');
const playerOperations = contract.operations.filter(op => op.startsWith('player.'));
const supported = ['hello', 'capabilities', 'request.cancel', 'source.state', 'source.list', 'source.select',
  'source.add', 'source.remove', 'source.refresh', 'source.retry', 'catalog.list', 'catalog.categories',
  'catalog.episodes', 'epg.window', 'epg.refresh', 'search.list', 'favorite.list', 'favorite.set',
  'history.list', 'history.remove', 'position.get', 'position.set', 'settings.get', 'settings.set'];
const defaults = {language: 'ru', theme: 'graphite', shadows: true, muted: true, cover: false,
  epgDays: 7, epgShift: 0, guideEmpty: true, autoNext: false, preview: true, previewSound: false, rememberLive: true};
const rows = [
  ...[1, 2, 3].map(n => ({ref: 'ch-' + n, kind: 'live', number: n, title: 'Канал ' + n, category: 'Тестовый эфир'})),
  {ref: 'film', kind: 'movie', title: 'Тестовый фильм', category: 'Тестовое видео', durationMs: 30000},
  {ref: 'show', kind: 'series', title: 'Тестовый сериал', category: 'Тестовое видео'},
  ...[1, 2].map(n => ({ref: 'ep-' + n, kind: 'episode', title: 'Эпизод ' + n, season: 1, episode: n, seriesRef: 'show', durationMs: 30000}))
];
function fail(code) { const e = new Error(code); e.code = code; throw e; }
function createProfile(profile = 'empty') {
  return {configured: profile === 'seeded', pending: false, selected: null, favorites: {}, positions: {}, history: {}, settings: {...defaults}};
}
function operate(s, op, args = {}) {
  function item() { const row = s.configured && rows.find(row => row.ref === args.ref); if (!row) fail('UNKNOWN_REF'); return row; }
  function dto(row) { return {...row, sourceId: 'fixture', favorite: !!s.favorites[row.ref], progress: s.positions[row.ref]}; }
  function page(items) {
    const offset = args.offset === undefined ? 0 : args.offset, limit = args.limit === undefined ? 100 : args.limit;
    if (!Number.isSafeInteger(offset) || offset < 0 || !Number.isInteger(limit) || limit < 1 || limit > 100) fail('INVALID');
    return {items: items.slice(offset, offset + limit), nextOffset: offset + limit < items.length ? offset + limit : null};
  }
  if (op === 'hello' || op === 'capabilities') return {version: 1, maxPage: 100, catalogKinds: ['live', 'movie', 'series'],
    operations: Object.fromEntries([...new Set(contract.operations.concat(supported))].map(name => [name, supported.includes(name) || playerOperations.includes(name)])),
    network: {direct: false, externalConnections: false, hardwareVerified: false},
    player: {engine: 'browser-dom-video', drm: false, requestHeaders: false, audio: false, subtitles: false, hardwareVerified: false}};
  if (op === 'request.cancel') return {cancelled: false};
  if (op === 'source.state' || op === 'source.list') return {configured: s.configured, cached: s.configured, loading: false,
    pending: s.pending, pendingSourceId: s.pending ? 'fixture' : null, selected: s.selected, primaryId: s.configured ? 'fixture' : null,
    editableOptions: false, items: s.configured || s.pending ? [{sourceId: 'fixture', title: 'Тестовый источник', label: '', type: 'M3U',
      channels: 3, movies: 1, series: 1, savedAt: 1800000000000, pending: s.pending}] : []};
  if (op === 'source.add') {
    const c = args.connection;
    if (!c || !['M3U', 'XTREAM'].includes(c.type)) fail('INVALID');
    const address = c.url || c.server;
    if (!['https://fixture.test/playlist.m3u', 'https://fixture.test/retry.m3u', 'https://fixture.test/xtream'].includes(address)) fail('UNSUPPORTED_SOURCE');
    if (address.endsWith('/retry.m3u') && !s.pending) { s.pending = true; fail('UNAVAILABLE'); }
    s.configured = true; s.pending = false; return {sourceId: 'fixture'};
  }
  if (op === 'source.retry') { if (!s.pending) fail('INVALID'); s.configured = true; s.pending = false; return {sourceId: 'fixture'}; }
  if (op === 'source.select') { if (args.sourceId !== null && args.sourceId !== 'fixture') fail('INVALID'); s.selected = args.sourceId; return {selected: s.selected}; }
  if (op === 'source.remove') { if (args.sourceId !== 'fixture') fail('INVALID'); s.configured = s.pending = false; s.selected = null; s.favorites = {}; s.positions = {}; s.history = {}; return {removed: true}; }
  if (op === 'source.refresh' && s.pending) return operate(s, 'source.retry', args);
  if (op === 'source.refresh' || op === 'epg.refresh') return {savedAtMs: 1800000000000};
  if (op === 'settings.get') return {values: s.settings, writable: Object.keys(defaults), systemLanguage: 'ru'};
  if (op === 'settings.set') {
    if (!args.values || typeof args.values !== 'object' || Array.isArray(args.values)) fail('INVALID');
    for (const [key, value] of Object.entries(args.values)) {
      if (!Object.hasOwn(defaults, key)) fail('UNSUPPORTED');
      if (typeof value !== typeof defaults[key] || typeof value === 'number' && !Number.isFinite(value)) fail('INVALID');
      if (key === 'language' && !languages.includes(value) || key === 'theme' && !['graphite', 'fjord', 'pine', 'plum'].includes(value)) fail('INVALID');
    }
    Object.assign(s.settings, args.values); return operate(s, 'settings.get');
  }
  if (op === 'epg.window') {
    if (item().kind !== 'live' || !Number.isSafeInteger(args.fromMs) || !Number.isSafeInteger(args.toMs) || args.toMs <= args.fromMs || args.toMs - args.fromMs > 86400000) fail('INVALID');
    const programmes = [];
    for (let at = Math.floor(args.fromMs / 1800000) * 1800000; at < args.toMs; at += 1800000) programmes.push({fromMs: at, toMs: at + 1800000, title: 'Тестовая передача', description: 'Локальная программа'});
    return programmes;
  }
  if (op === 'favorite.set') { item(); if (typeof args.enabled !== 'boolean') fail('INVALID'); s.favorites[args.ref] = args.enabled; return {enabled: args.enabled}; }
  if (op === 'position.get') { item(); return s.positions[args.ref] || {positionMs: 0, durationMs: 30000, watched: false}; }
  if (op === 'position.set') {
    item();
    if (![args.positionMs, args.durationMs].every(n => Number.isSafeInteger(n) && n >= 0) || args.positionMs > args.durationMs) fail('INVALID');
    s.positions[args.ref] = {positionMs: args.positionMs, durationMs: args.durationMs, watched: args.watched === true};
    s.history[args.ref] = Date.now(); return s.positions[args.ref];
  }
  if (op === 'history.remove') { item(); delete s.history[args.ref]; return {removed: true}; }
  if (op === 'catalog.categories') return page(s.configured ? [{ref: 'category-' + (args.kind || 'live'), sourceId: 'fixture', title: args.kind === 'live' ? 'Тестовый эфир' : 'Тестовое видео'}] : []);
  if (['catalog.list', 'catalog.episodes', 'search.list', 'favorite.list', 'history.list'].includes(op)) {
    if (args.kind && !['live', 'movie', 'series', 'episode'].includes(args.kind)) fail('UNSUPPORTED');
    if (op === 'catalog.episodes' && item().kind !== 'series') fail('INVALID');
    if (args.categoryRef && args.categoryRef !== 'category-' + args.kind) fail('UNKNOWN_REF');
    let items = s.configured ? rows.filter(row => op === 'catalog.episodes' ? row.seriesRef === args.ref : row.kind !== 'episode') : [];
    if (args.kind) items = items.filter(row => row.kind === args.kind);
    if (args.sourceId && args.sourceId !== 'fixture') items = [];
    if (op === 'search.list') { if (typeof args.query !== 'string' || args.query.length > 256) fail('INVALID'); items = items.filter(row => row.title.toLowerCase().includes(args.query.trim().toLowerCase())); }
    if (op === 'favorite.list') items = items.filter(row => s.favorites[row.ref]);
    if (op === 'history.list') {
      items = rows.filter(row => s.configured && s.history[row.ref]);
      if (args.unfinished) items = items.filter(row => !s.positions[row.ref].watched);
      items.sort((a, b) => s.history[b.ref] - s.history[a.ref]);
      return page(items.map(row => ({...dto(row.kind === 'episode' ? rows.find(parent => parent.ref === row.seriesRef) : row),
        watchedAt: s.history[row.ref], playback: {...dto(row), available: true, progress: s.positions[row.ref]}})));
    }
    return page(items.map(dto));
  }
  fail('UNSUPPORTED');
}
function reply(s, raw) {
  let request;
  try {
    if (typeof raw !== 'string' || raw.length > contract.maxRequest) fail('TOO_LARGE');
    try { request = JSON.parse(raw); } catch { fail('INVALID'); }
    if (!request || request.v !== 1 || !/^[0-9]{1,10}$/.test(request.id) || typeof request.id !== 'string' || typeof request.op !== 'string' || !request.args || typeof request.args !== 'object' || Array.isArray(request.args)) fail('INVALID');
    return {v: 1, id: request.id, value: operate(s, request.op, request.args)};
  } catch (e) { return {v: 1, id: request && request.id || '0', error: e.code || 'INVALID'}; }
}
function createServer() {
  const sessions = new Map();
  const server = http.createServer(async (req, res) => {
    try {
      const origin = 'http://' + req.headers.host;
      if (req.headers.host !== '127.0.0.1:' + server.address().port && req.headers.host !== 'localhost:' + server.address().port) { res.writeHead(403).end(); return; }
      if (req.headers.origin && req.headers.origin !== origin) { res.writeHead(403).end(); return; }
      const url = new URL(req.url, origin);
      let id = /(?:^|; )fervo-test=([a-f0-9-]+)/.exec(req.headers.cookie || ''); id = id && id[1];
      if (!sessions.has(id)) { id = randomUUID(); if (sessions.size >= 100) sessions.delete(sessions.keys().next().value); sessions.set(id, createProfile()); res.setHeader('Set-Cookie', 'fervo-test=' + id + '; HttpOnly; SameSite=Strict; Path=/'); }
      res.setHeader('Cache-Control', 'no-store');
      if (url.pathname === '/__test/api' && req.method === 'POST') {
        const chunks = []; let bytes = 0;
        for await (const chunk of req) { bytes += chunk.length; if (bytes > contract.maxRequest * 4) { res.writeHead(413).end(); return; } chunks.push(chunk); }
        const raw = Buffer.concat(chunks).toString('utf8');
        res.setHeader('Content-Type', 'application/json; charset=utf-8'); res.end(JSON.stringify(reply(sessions.get(id), raw))); return;
      }
      if (req.method !== 'GET' && req.method !== 'HEAD') { res.writeHead(405).end(); return; }
      if (url.pathname === '/__test/reset') {
        if (!['empty', 'seeded'].includes(url.searchParams.get('profile'))) { res.writeHead(400).end(); return; }
        sessions.set(id, createProfile(url.searchParams.get('profile'))); res.writeHead(303, {Location: '/?mode=' + (url.searchParams.get('mode') === 'tv' ? 'tv' : 'mobile')}).end(); return;
      }
      const special = {'/__test/transport.js': 'tools/web-ui-test/transport.js', '/__test/player.js': 'platforms/webos/player/adapter.js', '/__test/clip.mp4': 'tools/web-ui-test/fixtures/clip.mp4'};
      let name = decodeURIComponent(url.pathname).replace(/^\//, '') || 'index.html';
      const runtime = /^(?:index\.html|(?:app|startup|data|playback|i18n|locales)\.js|styles\.css|api\/[a-z]+\.js|assets\/[\w.-]+\.(?:svg|woff|txt))$/;
      if (!special[url.pathname] && !runtime.test(name)) { res.writeHead(404).end(); return; }
      const file = path.join(root, special[url.pathname] || 'web-ui/' + name);
      if (fs.realpathSync(file) !== file) { res.writeHead(404).end(); return; }
      let body = fs.readFileSync(file);
      if (name === 'locales.js') body = Buffer.from(locales.bundle());
      if (name === 'index.html') body = Buffer.from(body.toString().replace('  <script src="startup.js"></script>', '  <script src="/__test/player.js"></script>\n  <script src="/__test/transport.js"></script>\n  <script src="startup.js"></script>'));
      const mime = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.woff': 'font/woff', '.mp4': 'video/mp4', '.txt': 'text/plain'};
      res.setHeader('Content-Type', (mime[path.extname(file)] || 'application/octet-stream') + (['.html', '.js', '.css', '.txt'].includes(path.extname(file)) ? '; charset=utf-8' : ''));
      if (req.headers.range && path.extname(file) === '.mp4') {
        const match = /^bytes=(\d+)-(\d*)$/.exec(req.headers.range);
        const start = match ? Number(match[1]) : NaN, end = match && match[2] ? Math.min(Number(match[2]), body.length - 1) : body.length - 1;
        if (!Number.isSafeInteger(start) || start < 0 || start > end) { res.writeHead(416, {'Content-Range': 'bytes */' + body.length}).end(); return; }
        res.writeHead(206, {'Content-Range': `bytes ${start}-${end}/${body.length}`, 'Accept-Ranges': 'bytes', 'Content-Length': end - start + 1});
        res.end(req.method === 'HEAD' ? undefined : body.subarray(start, end + 1)); return;
      }
      res.setHeader('Content-Length', body.length); res.end(req.method === 'HEAD' ? undefined : body);
    } catch { if (!res.headersSent) res.writeHead(404); res.end(); }
  });
  return server;
}
module.exports = {createServer, createProfile, reply, operate};
if (require.main === module) {
  const server = createServer();
  server.listen(Number(process.env.PORT || 8766), '127.0.0.1', () => console.log('Fervo browser test API: http://127.0.0.1:' + server.address().port + '/__test/reset?profile=empty&mode=mobile'));
}
