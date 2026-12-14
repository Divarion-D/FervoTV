'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');
const {create: createLive} = require('../api/live.js');
const script = fs.readFileSync(path.join(__dirname, '../playback.js'), 'utf8');
const tick = () => new Promise(setImmediate);
function platform() {
  const calls = [], changes = [], pending = [];
  let listener, state = {ref: 'ep-1', generation: 1, positionMs: 12000, durationMs: 120000, paused: false, seekable: true};
  const api = {onEvent(fn) { listener = fn; return () => { listener = null; }; }, call(op, args) {
    calls.push({op, args});
    if (op === 'player.subscribe') return Promise.resolve({subscription: 'sub', state});
    return new Promise((resolve, reject) => pending.push({op, args, resolve, reject}));
  }};
  const data = {catalogs: {channels: []}, item() {}};
  const live = createLive(data, api);
  // Establish through the public open/present path, as the real UI does.
  const context = {window: {}}; vm.runInNewContext(script, context);
  const controls = context.window.FervoPlayback.createPlatform(live, api, value => changes.push(value));
  return {api, live, controls, calls, changes, pending, event: value => listener(value),
    async open(ref = 'ep-1', generation = 1) {
      const p = live.open(ref, 'full', {}, undefined, 'library'); await tick();
      state = {...state, ref, generation}; pending.shift().resolve(state); await tick();
      pending.shift().resolve(state); await p;
      controls.receive(state); await tick(); return state;
    }};
}
test('panel commands use seconds only at UI, real tracks and generation guarded API requests', async () => {
  const f = platform(); const state = await f.open();
  f.event({event: 'player.tracks', subscription: 'sub', sequence: 1,
    value: {...state, audioTracks: [{label: 'ru · AAC · 2 ch', selected: false}, {label: 'en', selected: true}],
      subtitleTracks: [{label: 'ru', selected: true}]}});
  assert.equal(f.controls.snapshot().audio, 1); assert.equal(f.controls.snapshot().subtitle, 0);
  const seek = f.controls.seek(21.25); await tick();
  assert.deepEqual(JSON.parse(JSON.stringify(f.pending[0].args)), {positionMs: 21250, ref: 'ep-1', generation: 1});
  f.pending.shift().resolve({...state, positionMs: 21250}); await seek;
  assert.equal(f.controls.snapshot().position, 21.25);
  const mute = f.controls.mute(); await tick();
  assert.equal(f.pending[0].op, 'player.setMuted'); assert.equal(f.pending[0].args.muted, true);
  f.pending.shift().resolve({...state, muted: true}); await mute;
  const audio = f.controls.setAudio(1); await tick();
  assert.equal(f.pending[0].op, 'player.selectTrack'); assert.equal(f.pending[0].args.kind, 'audio');
  f.pending.shift().resolve(state); await audio;
  const subtitle = f.controls.setSubtitle(-1); await tick();
  assert.equal(f.pending[0].args.index, -1); assert.equal(f.pending[0].args.kind, 'subtitle');
  f.pending.shift().resolve(state); await subtitle;
});
test('late events, wrong subscription, duplicate sequence and old generation cannot replace the episode', async () => {
  const f = platform(); const old = await f.open(); const current = await f.open('ep-2', 2);
  for (const event of [
    {subscription: 'other', sequence: 1, value: {...current, positionMs: 90000}},
    {subscription: 'sub', sequence: 2, value: {...old, positionMs: 90000}},
    {subscription: 'sub', sequence: 3, value: {...current, generation: 1, positionMs: 90000}}
  ]) f.event({event: 'player.state', ...event});
  assert.equal(f.controls.snapshot().position, 12);
  f.event({event: 'player.state', subscription: 'sub', sequence: 4, value: {...current, positionMs: 22000}});
  f.event({event: 'player.state', subscription: 'sub', sequence: 4, value: {...current, positionMs: 90000}});
  assert.equal(f.controls.snapshot().position, 22);
});
test('playback error, Retry and command failure update the existing status; stale failures are ignored', async () => {
  const f = platform(); const state = await f.open();
  f.event({event: 'player.error', subscription: 'sub', sequence: 1, value: {...state, error: 'Network'}});
  assert.equal(f.controls.snapshot().state, 'error');
  const retry = f.controls.retry(); await tick();
  assert.equal(f.pending[0].op, 'player.retry');
  f.pending.shift().resolve({...state, generation: 2, buffering: true}); await retry;
  assert.equal(f.controls.snapshot().state, 'loading');
  const pause = f.controls.toggle(); await tick();
  f.pending.shift().reject({code: 'UNAVAILABLE'}); await pause;
  assert.equal(f.changes.at(-1).state, 'error');
  const late = f.controls.mute(); await tick(); const failed = f.pending.shift();
  const count = f.changes.length;
  const opening = f.live.open('ep-2', 'full', {}, undefined, 'library');
  failed.reject({code: 'UNAVAILABLE'}); await late; await tick();
  assert.equal(f.changes.length, count, 'old failure must not repaint while next open is pending');
  assert.equal(f.pending[0].op, 'player.open');
  f.pending.shift().resolve({...state, ref: 'ep-2', generation: 3}); await tick();
  f.pending.shift().resolve({...state, ref: 'ep-2', generation: 3}); await opening;
});
function lg() {
  const events = {}, saved = {}, messages = [], documentEvents = {}, writes = [];
  const video = {duration: 120, currentTime: 0, paused: true, ended: false, muted: false, style: {},
    audioTracks: [{language: 'ru', enabled: true}, {language: 'en', enabled: false}],
    textTracks: [{language: 'ru', mode: 'disabled'}],
    seekable: {length: 1, start: () => 0, end: () => 120}, canPlayType: () => 'probably',
    addEventListener(name, fn) { events[name] = fn; },
    play() { this.paused = false; events.playing(); return Promise.resolve(); },
    pause() { this.paused = true; if (events.pause) events.pause(); }, load() { this.currentTime = 0; this.ended = false; },
    setAttribute() {}, removeAttribute(name) { delete this[name]; }, appendChild() {}, removeChild() {}};
  const document = {hidden: false, addEventListener(name, fn) { documentEvents[name] = fn; },
    createElement: () => video, getElementById: () => null, body: {insertBefore() {}}};
  const context = {document, Date, isFinite, Number, Promise}; context.window = context;
  vm.runInNewContext(script, context);
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../platforms/webos/player/adapter.js'), 'utf8'), context);
  const data = {media: async ref => ({key: ref, source: {src: 'https://fixture/' + ref + '.mp4'}}),
    call: async (op, args) => {
      if (op === 'position.get') return saved[args.ref] || {positionMs: 0, durationMs: 120000, watched: false};
      assert.equal(op, 'position.set'); writes.push(args); saved[args.ref] = args; return args;
    }};
  const api = context.FervoWebOSPlayer.createApi(data, raw => messages.push(JSON.parse(raw)));
  return {api, data, video, events, saved, writes, messages, document, documentEvents, context};
}
test('LG adapter shares platform commands, events, seek, native tracks and independent episode saves', async () => {
  const f = lg(); const call = (op, args = {}) => f.api.call('player.' + op, args);
  assert.equal(typeof f.context.FervoPlayback.createPlatform, 'function');
  await call('subscribe');
  const first = await call('open', {ref: 'ep-1'}); f.events.loadedmetadata();
  await call('present', {mode: 'full'});
  await call('seek', {positionMs: 20000});
  await call('selectTrack', {kind: 'audio', index: 1});
  await call('selectTrack', {kind: 'subtitle', index: 0});
  assert.equal(f.video.audioTracks[1].enabled, true); assert.equal(f.video.textTracks[0].mode, 'showing');
  await call('setMuted', {muted: true}); assert.equal(f.video.muted, true);
  await call('open', {ref: 'ep-2'}); f.events.loadedmetadata();
  await call('seek', {positionMs: 40000}); await call('close');
  assert.equal(f.saved['ep-1'].positionMs, 20000); assert.equal(f.saved['ep-2'].positionMs, 40000);
  const reopened = await call('open', {ref: 'ep-1'}); f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 20);
  await assert.rejects(call('seek', {positionMs: 90000, ref: 'ep-1', generation: first.generation}), {code: 'UNKNOWN_REF'});
  assert.ok(reopened.generation > first.generation); assert.ok(f.messages.some(e => e.event === 'player.state'));
  await assert.rejects(call('selectTrack', {kind: 'audio', index: 8}), {code: 'INVALID'});
  await assert.rejects(call('setPaused', {paused: 'yes'}), {code: 'INVALID'});
  f.document.hidden = true; f.documentEvents.visibilitychange(); assert.equal(f.video.paused, true);
  f.document.hidden = false; f.documentEvents.visibilitychange(); assert.equal(f.video.paused, false);
  await call('setPaused', {paused: true});
  f.document.hidden = true; f.documentEvents.visibilitychange();
  f.document.hidden = false; f.documentEvents.visibilitychange(); assert.equal(f.video.paused, true);
  await f.api.dispose();
});

async function panelSite(t, mode) {
  const {chromium} = require('playwright');
  const browser = await chromium.launch({headless: true, executablePath: process.env.CHROMIUM_EXECUTABLE || '/usr/bin/google-chrome'});
  t.after(() => browser.close());
  const context = await browser.newContext({locale: 'ru-RU', viewport: mode === 'tv' ? {width: 1280, height: 720} : {width: 390, height: 844}});
  const root = path.resolve(__dirname, '..');
  const mime = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff'};
  await context.route('http://fervo.test/**', async route => {
    const file = path.resolve(root, '.' + new URL(route.request().url()).pathname);
    assert.ok(file.startsWith(root + path.sep));
    await route.fulfill({body: fs.readFileSync(file), contentType: mime[path.extname(file)] || 'application/octet-stream'});
  });
  const page = await context.newPage(); page.setDefaultTimeout(5000);
  const errors = []; page.on('pageerror', e => errors.push(e.message));
  await page.goto('http://fervo.test/index.html?host=android&mode=' + mode);
  const connect = () => page.evaluate(() => {
    const channel = new MessageChannel();
    const channels = [1, 2].map(n => ({ref: 'ch-' + n, kind: 'live', number: n, title: 'Channel ' + n, sourceId: 's'}));
    const host = window.host = {calls: [], positions: {}, historyItems: [], pendingHistory: [], sequence: 0, state: {ref: null, generation: 0}};
    host.finishHistory = error => {
      host.holdHistory = false;
      for (const {id, args} of host.pendingHistory.splice(0)) channel.port1.postMessage(JSON.stringify({v: 1, id,
        ...(error ? {error: 'UNAVAILABLE'} : {value: {items: args.unfinished ? [] : host.historyItems, nextOffset: null}})}));
    };
    host.send = (event, state) => channel.port1.postMessage(JSON.stringify({v: 1, subscription: 'panel',
      sequence: ++host.sequence, event, value: state || host.state}));
    function save() {
      if (host.state.ref) host.positions[host.state.ref] = {positionMs: host.state.positionMs, durationMs: host.state.durationMs, watched: false};
    }
    channel.port1.onmessage = ({data}) => {
      if (data === 'fervo-design-ready-v1') return;
      const {id, op, args} = JSON.parse(data); host.calls.push({op, args});
      let value; const page = items => ({items, nextOffset: null});
      if (op === 'source.state') value = {configured: true, cached: true, pending: false, items: [], selected: null};
      else if (op === 'settings.get') value = {values: {autoNext: true}, writable: []};
      else if (op === 'catalog.categories') value = page([]);
      else if (op === 'history.list') {
        if (host.holdHistory) { host.pendingHistory.push({id, args}); return; }
        value = page(args.unfinished ? [] : host.historyItems);
      }
      else if (op === 'catalog.list') value = page(args.kind === 'live' ? channels : args.kind === 'series' ? [{ref: 'show', kind: 'series', title: 'Panel Series', sourceId: 's'}] : []);
      else if (op === 'catalog.episodes') value = page([1, 2].map(n => ({ref: 'ep-' + n, kind: 'episode', title: 'Episode ' + n,
        season: 1, episode: n, progress: {positionMs: 0, durationMs: 120000, watched: false}})));
      else if (op === 'player.open') {
        if (host.state.ref !== args.ref) {
          save(); host.state = {ref: args.ref, generation: host.state.generation + 1,
            positionMs: (host.positions[args.ref] || {}).positionMs || 0, durationMs: 120000, seekable: true, paused: false, muted: false,
            audioTracks: [{label: 'ru · AAC · 2 ch', selected: true}, {label: 'en · AAC · 2 ch', selected: false}],
            subtitleTracks: [{label: 'ru · mov_text', selected: false}]};
        }
        value = host.state;
      } else if (op === 'player.subscribe') value = {subscription: 'panel', state: host.state};
      else if (op === 'player.unsubscribe') value = {unsubscribed: true};
      else if (op === 'player.present' || op === 'player.tracks') value = host.state;
      else if (op === 'player.state') { save(); value = host.state; }
      else if (op === 'player.close') { save(); value = host.state = {...host.state, ref: null, generation: host.state.generation + 1}; }
      else if (op === 'position.get') value = host.positions[args.ref] || {positionMs: 0, durationMs: 120000, watched: false};
      else if (op === 'player.seek') value = host.state = {...host.state, positionMs: Math.min(args.positionMs, host.state.durationMs)};
      else if (op === 'player.setPaused') value = host.state = {...host.state, paused: args.paused};
      else if (op === 'player.setMuted') value = host.state = {...host.state, muted: args.muted};
      else if (op === 'player.selectTrack') {
        const name = args.kind === 'audio' ? 'audioTracks' : 'subtitleTracks';
        host.state[name] = host.state[name].map((track, i) => ({...track, selected: i === args.index})); value = host.state;
        host.send('player.tracks');
      } else if (op === 'player.retry') value = host.state = {...host.state, error: null, generation: host.state.generation + 1, paused: false};
      else { channel.port1.postMessage(JSON.stringify({v: 1, id, error: 'UNSUPPORTED'})); return; }
      channel.port1.postMessage(JSON.stringify({v: 1, id, value}));
    };
    window.postMessage('fervo-design-v1', '*', [channel.port2]);
  });
  await connect();
  return {page, errors, connect};
}

for (const mode of ['mobile', 'tv']) test('existing panel → platform API → tracks, Retry and next episode (' + mode + ')', {timeout: 30000}, async t => {
  const {page, errors} = await panelSite(t, mode);
  await page.locator('#nav-series').click(); await page.locator('#card-series-show').click();
  await page.locator('#episode-ep-1').click();
  await page.locator('#player-audio').waitFor({state: 'visible'});
  const initialGeneration = await page.evaluate(() => host.state.generation);
  await page.locator('#player-toggle').click();
  await page.waitForFunction(() => host.state.paused);
  await page.locator('#player-forward').click(); await page.waitForFunction(() => host.state.positionMs === 10000);
  await page.locator('#player-audio').click(); await page.locator('#track-option-1').click();
  await page.waitForFunction(() => host.state.audioTracks[1].selected);
  await page.locator('#player-subtitles').click(); await page.locator('#track-option-0').click();
  await page.waitForFunction(() => host.state.subtitleTracks[0].selected);
  await page.locator('#player-mute').click(); await page.waitForFunction(() => host.state.muted);
  assert.equal(await page.locator('#player-mute').getAttribute('aria-pressed'), 'true');
  await page.evaluate(() => { host.state.error = 'Network'; host.send('player.error'); });
  await page.locator('#player-retry').click();
  await page.waitForFunction(generation => !host.state.error && host.state.generation === generation + 1, initialGeneration);
  await page.locator('#player-next-episode').click();
  await page.waitForFunction(() => host.state.ref === 'ep-2');
  await page.locator('#player-forward').click(); await page.locator('#player-forward').click();
  await page.waitForFunction(() => host.state.positionMs === 20000);
  await page.evaluate(() => host.send('player.error', {...host.state, ref: 'ep-1', generation: 1, error: 'Old'}));
  assert.equal(await page.locator('#player-status').getAttribute('data-state'), 'playing');
  await page.locator('#player-back').click(); await page.waitForFunction(() => host.state.ref === null);
  assert.deepEqual(await page.evaluate(() => [host.positions['ep-1'].positionMs, host.positions['ep-2'].positionMs]), [10000, 20000]);
  await page.locator('#episode-ep-1').click(); await page.waitForFunction(() => host.state.ref === 'ep-1' && host.state.positionMs === 10000);
  await page.evaluate(() => {
    host.state = {...host.state, positionMs: 115000, paused: false}; host.send('player.state');
  });
  await page.locator('#auto-next-cancel').waitFor({state: 'visible'});
  if (mode === 'tv') await page.keyboard.press('Escape');
  else await page.locator('#auto-next-cancel').click();
  assert.equal(await page.locator('#auto-next').isVisible(), false);
  assert.equal(await page.evaluate(() => host.state.ref), 'ep-1');
  await page.evaluate(() => {
    host.state = {...host.state, ended: true, positionMs: 120000}; host.send('player.state');
  });
  await page.waitForFunction(() => host.state.ref === null);
  assert.equal(await page.locator('#player').isVisible(), false);
  await page.locator('#episode-ep-1').click(); await page.waitForFunction(() => host.state.ref === 'ep-1');
  await page.evaluate(() => document.dispatchEvent(new KeyboardEvent('keydown', {key: 'MediaTrackNext', bubbles: true, cancelable: true})));
  await page.waitForFunction(() => host.state.ref === 'ep-2');
  await page.locator('#player-back').click(); await page.waitForFunction(() => host.state.ref === null);
  await page.locator('#episode-ep-1').click(); await page.waitForFunction(() => host.state.ref === 'ep-1');
  await page.locator('#player-audio').click(); await page.locator('#track-option-1').waitFor({state: 'visible'});
  await page.evaluate(() => {
    host.state = {...host.state, ended: true, positionMs: 120000, paused: false}; host.send('player.state');
  });
  await page.waitForFunction(() => host.state.ref === 'ep-2');
  assert.equal(await page.locator('#overlay').isVisible(), false, 'auto advance closes the audio dialog');
  assert.equal(await page.locator('#player').getAttribute('aria-hidden'), 'false');
  const callsBeforeBack = await page.evaluate(() => host.calls.length);
  await page.locator('#player-back').click(); await page.waitForFunction(() => host.state.ref === null);
  assert.equal(await page.locator('#episode-ep-1').isVisible(), true);
  assert.deepEqual(await page.evaluate(n => host.calls.slice(n).filter(c => c.op === 'player.open'), callsBeforeBack), [],
    'Back goes straight to the series card without reopening the completed episode');
  await page.goForward(); await page.waitForFunction(() => host.state.ref === 'ep-2');
  assert.equal(await page.locator('#overlay').isVisible(), false);
  await page.locator('#player-back').click(); await page.waitForFunction(() => host.state.ref === null);
  assert.deepEqual(errors, []);
});

test('F79 review: native live keys focus the visible player and restore it after panels', {timeout: 30000}, async t => {
  const {page, errors} = await panelSite(t, 'tv');
  await page.locator('#nav-channels').click(); await page.locator('#ch-ch-1').click();
  await page.waitForFunction(() => host.state.ref === 'ch-1');
  assert.equal(await page.locator('#media').evaluate(node => getComputedStyle(node).visibility), 'hidden');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'player');
  await page.keyboard.press('ArrowUp'); await page.waitForFunction(() => host.state.ref === 'ch-2');
  await page.keyboard.press('ArrowDown'); await page.waitForFunction(() => host.state.ref === 'ch-1');
  for (const [key, pane] of [['ArrowLeft', 'channels'], ['ArrowRight', 'recent']]) {
    await page.keyboard.press(key); await page.locator('[data-player-panel="' + pane + '"]').waitFor({state: 'attached'});
    assert.equal(await page.locator('#dialog-close').isVisible(), true);
    await page.keyboard.press('Escape');
    await page.waitForFunction(() => document.activeElement.id === 'player');
  }
  await page.keyboard.press('Enter');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'player-toggle');
  assert.deepEqual(errors, []);
});

test('F79 review: restored live screen opens recent history before its first reply and recovers after failure', {timeout: 30000}, async t => {
  const {page, errors, connect} = await panelSite(t, 'mobile');
  await page.locator('#nav-channels').click(); await page.reload(); await connect();
  await page.locator('.screen-live').waitFor();
  assert.equal(await page.evaluate(() => FervoData.discovery.home().history === undefined), true);
  await page.evaluate(() => {
    host.holdHistory = true;
    host.historyItems = [{ref: 'ch-1', kind: 'live', title: 'Channel 1', number: 1, sourceId: 's', watchedAt: Date.now()}];
  });
  await page.locator('#ch-ch-1').click(); await page.waitForFunction(() => host.state.ref === 'ch-1');
  const touch = await page.context().newCDPSession(page);
  async function recent() {
    await touch.send('Input.dispatchTouchEvent', {type: 'touchStart', touchPoints: [{x: 340, y: 400}]});
    await touch.send('Input.dispatchTouchEvent', {type: 'touchMove', touchPoints: [{x: 120, y: 400}]});
    await touch.send('Input.dispatchTouchEvent', {type: 'touchEnd', touchPoints: []});
  }
  await recent(); await page.locator('[data-player-panel="recent"]').waitFor({state: 'attached'});
  assert.equal(await page.locator('#dialog-close').isVisible(), true);
  await page.waitForFunction(() => host.pendingHistory.length === 2);
  assert.equal(await page.locator('[data-player-panel="recent"] button').count(), 0);
  await page.keyboard.press('Escape'); await page.waitForFunction(() => document.getElementById('overlay').hidden);
  await page.evaluate(() => host.finishHistory(true));
  await page.waitForFunction(() => FervoData.discovery.home().historyError === true && !FervoData.discovery.home().pending);
  assert.equal(await page.locator('#overlay').isVisible(), false, 'late failure must not reopen a closed panel');
  await recent(); await page.locator('#player-channel-ch-1').waitFor();
  await page.locator('#player-channel-ch-1').click();
  await page.waitForFunction(() => document.getElementById('overlay').hidden);
  assert.equal(await page.evaluate(() => host.state.ref), 'ch-1');
  assert.deepEqual(errors, []);
});

test('F79 review: autoplay closes the player on Back when browser history is unavailable', {timeout: 30000}, async t => {
  const {page, errors} = await panelSite(t, 'tv');
  await page.evaluate(() => { history.pushState = () => { throw new Error('fixture: unavailable browser history'); }; });
  await page.locator('#nav-series').click(); await page.locator('#card-series-show').click();
  await page.locator('#episode-ep-1').click(); await page.waitForFunction(() => host.state.ref === 'ep-1');
  await page.locator('#player-audio').click(); await page.locator('#track-option-1').waitFor({state: 'visible'});
  await page.evaluate(() => {
    host.state = {...host.state, ended: true, positionMs: 120000, paused: false}; host.send('player.state');
  });
  await page.waitForFunction(() => host.state.ref === 'ep-2');
  assert.equal(await page.locator('#overlay').isVisible(), false);
  const callsBeforeBack = await page.evaluate(() => host.calls.length);
  await page.locator('#player-back').click(); await page.waitForFunction(() => host.state.ref === null);
  assert.equal(await page.locator('#episode-ep-1').isVisible(), true);
  assert.deepEqual(await page.evaluate(n => host.calls.slice(n).filter(c => c.op === 'player.open'), callsBeforeBack), []);
  assert.deepEqual(errors, []);
});

test('numeric live tuning selects a unique loaded number and refuses ambiguous providers', {timeout: 30000}, async t => {
  const {chromium} = require('playwright');
  const browser = await chromium.launch({headless: true, executablePath: process.env.CHROMIUM_EXECUTABLE || '/usr/bin/google-chrome'});
  t.after(() => browser.close());
  const page = await browser.newPage({viewport: {width: 1280, height: 720}});
  page.setDefaultTimeout(5000);
  await page.goto(require('node:url').pathToFileURL(path.resolve(__dirname, '../index.html')).href + '?mode=tv');
  await page.locator('#nav-channels').click();
  const rows = await page.evaluate(() => FervoData.catalogs.channels.slice(0, 3).map(row => ({id: row.id, title: row.title})));
  await page.locator('#ch-' + rows[0].id).click();
  await page.keyboard.press('3'); await page.keyboard.press('Enter');
  await page.waitForFunction(title => document.querySelector('#transport-line strong').textContent === title, rows[2].title);
  await page.evaluate(() => { FervoData.catalogs.channels[1].number = 3; });
  await page.keyboard.press('1'); await page.keyboard.press('Enter');
  await page.waitForFunction(title => document.querySelector('#transport-line strong').textContent === title, rows[0].title);
  await page.keyboard.press('3'); await page.keyboard.press('Enter');
  assert.equal(await page.locator('#transport-line strong').textContent(), rows[0].title);
});

test('LG close reports a save failure and the next open recovers without reloading the document', async () => {
  const f = lg(), original = f.data.call; let fail = false;
  f.data.call = (op, args) => fail && op === 'position.set' ? Promise.reject({code: 'UNAVAILABLE'}) : original(op, args);
  await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  await f.api.call('player.seek', {positionMs: 20000}); fail = true;
  await assert.rejects(f.api.call('player.close', {}), {code: 'UNAVAILABLE'});
  fail = false;
  assert.equal((await f.api.call('player.open', {ref: 'ep-2'})).ref, 'ep-2'); f.events.loadedmetadata();
  await f.api.call('player.seek', {positionMs: 40000}); await f.api.call('player.close', {});
  assert.equal(f.saved['ep-2'].positionMs, 40000);
});
test('LG paused polls preserve history time and failed saves can be retried at the same position', async () => {
  const f = lg();
  await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  await f.api.call('player.seek', {positionMs: 20000}); await f.api.call('player.setPaused', {paused: true});
  for (let i = 0; i < 5; i++) await f.api.call('player.state', {});
  assert.equal(f.writes.length, 1);
  await f.api.call('player.seek', {positionMs: 21000});
  const original = f.data.call; let fail = true;
  f.data.call = (op, args) => fail && op === 'position.set' ? Promise.reject({code: 'UNAVAILABLE'}) : original(op, args);
  await assert.rejects(f.api.call('player.state', {}), {code: 'UNAVAILABLE'});
  fail = false; await f.api.call('player.state', {});
  assert.equal(f.writes.length, 2); assert.equal(f.saved['ep-1'].positionMs, 21000);
  await f.api.dispose();
});
test('LG repeat after ended starts at zero while an ordinary Retry preserves position', async () => {
  const f = lg();
  await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  await f.api.call('player.seek', {positionMs: 25000});
  await f.api.call('player.retry', {}); f.events.loadedmetadata(); assert.equal(f.video.currentTime, 25);
  f.video.currentTime = f.video.duration; f.video.ended = true; f.events.ended();
  await f.api.call('player.retry', {}); f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 0); assert.equal(f.video.paused, false);
  await f.api.dispose();
});
test('LG seek rejects a gap or an unprepared resource and clamps only valid boundaries', async () => {
  const f = lg();
  await f.api.call('player.open', {ref: 'ep-1'});
  await assert.rejects(f.api.call('player.seek', {positionMs: 9000}), {code: 'UNSUPPORTED'});
  f.events.loadedmetadata(); await f.api.call('player.seek', {positionMs: 9000});
  f.video.seekable = {length: 2, start: i => [0, 30][i], end: i => [10, 80][i]};
  await assert.rejects(f.api.call('player.seek', {positionMs: 20000}), {code: 'UNSUPPORTED'});
  assert.equal(f.video.currentTime, 9);
  await f.api.call('player.seek', {positionMs: 35000}); assert.equal(f.video.currentTime, 35);
  f.video.seekable = {length: 1, start: () => 0, end: () => 120};
  await f.api.call('player.seek', {positionMs: 130000}); assert.equal(f.video.currentTime, 120);
  await f.api.dispose();
});
function dataBridge(f) {
  f.context.FervoWebOSData = {error(code) { return Object.assign(new Error(code), {code}); }};
  f.context.FervoApiContract = require('../api/contract.js');
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../platforms/webos/data/api.js'), 'utf8'), f.context);
  const api = f.context.FervoWebOSData.create({transaction: () => Promise.resolve()});
  api.player = f.api;
  return (id, op, args = {}) => api.reply(JSON.stringify({v: 1, id, op, args})).then(JSON.parse);
}
test('LG acknowledged cancellation prevents a queued player command and an open awaiting media', async () => {
  const f = lg(), reply = dataBridge(f); let resolveMedia;
  f.data.media = () => new Promise(resolve => { resolveMedia = resolve; });
  const opening = reply('1', 'player.open', {ref: 'ep-1'}); await tick();
  const queued = reply('2', 'player.setMuted', {muted: true});
  assert.equal((await reply('3', 'request.cancel', {id: '2'})).value.cancelled, true);
  assert.equal((await reply('4', 'request.cancel', {id: '1'})).value.cancelled, true);
  resolveMedia({key: 'ep-1', source: {src: 'https://fixture/ep-1.mp4'}});
  assert.equal((await opening).error, 'CANCELLED'); assert.equal((await queued).error, 'CANCELLED');
  assert.equal(f.video.src, undefined); assert.equal(f.video.muted, false);
  assert.equal((await f.api.call('player.state', {})).ref, null);
  await f.api.dispose();
});
test('LG pagehide closes the port and store even when disposal rejects or throws', async () => {
  for (const synchronous of [false, true]) {
    const events = {}, closed = [];
    const context = {FervoI18n: require('../i18n.js'), Promise, location: {search: '?host=android&mode=tv'},
      document: {getElementById: () => null}, addEventListener(name, fn) { events[name] = fn; }, postMessage() {},
      MessageChannel: class { constructor() { this.port1 = {close() { closed.push('port'); }}; this.port2 = {}; } },
      FervoWebOSData: {open: async () => ({close() { closed.push('store'); }}), create: () => ({})},
      FervoWebOSPlayer: {createApi: () => ({dispose() {
        if (synchronous) throw new Error('save failed');
        return Promise.reject(new Error('save failed'));
      }})}};
    context.window = context;
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../platforms/webos/data/bootstrap.js'), 'utf8'), context);
    events.load(); await tick(); events.pagehide(); await tick();
    assert.deepEqual(closed, ['port', 'store']);
  }
});

test('LG new viewing saves the same position again after external history removal', async () => {
  const f = lg();
  const opened = await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  await f.api.call('player.seek', {positionMs: 20000}); await f.api.call('player.state', {});
  assert.equal(f.writes.length, 1);
  await f.api.call('player.present', {mode: 'full'});
  assert.equal((await f.api.call('player.open', {ref: 'ep-1'})).generation, opened.generation);
  await f.api.call('player.state', {}); await f.api.call('player.close', {});
  assert.equal(f.writes.length, 1, 'same session still deduplicates writes');
  delete f.saved['ep-1'];
  await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 0);
  await f.api.call('player.seek', {positionMs: 20000}); await f.api.call('player.close', {});
  assert.equal(f.saved['ep-1']?.positionMs, 20000);
  assert.equal(f.writes.length, 2);
  await f.api.call('player.open', {ref: 'ep-1'}); f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 20);
  await f.api.dispose();
});
test('LG acknowledged open cancellation wins over media and position read errors', async () => {
  for (const stage of ['media', 'position.get']) for (const cancel of [true, false]) {
    const f = lg(), reply = dataBridge(f);
    const current = await f.api.call('player.open', {ref: 'current'}); f.events.loadedmetadata();
    const src = f.video.src, original = f.data.call; let rejectRead;
    if (stage === 'media') f.data.media = () => new Promise((resolve, reject) => { rejectRead = reject; });
    else f.data.call = (op, args) => op === stage && args.ref === 'next' ?
      new Promise((resolve, reject) => { rejectRead = reject; }) : original(op, args);
    const opening = reply('1', 'player.open', {ref: 'next'}); await tick();
    assert.equal(typeof rejectRead, 'function', stage);
    if (cancel) assert.equal((await reply('2', 'request.cancel', {id: '1'})).value.cancelled, true);
    rejectRead({code: 'UNKNOWN_REF'});
    assert.equal((await opening).error, cancel ? 'CANCELLED' : 'UNKNOWN_REF', stage);
    const state = await f.api.call('player.state', {});
    assert.equal(state.ref, 'current'); assert.equal(state.generation, current.generation); assert.equal(f.video.src, src);
    await f.api.dispose();
  }
});
