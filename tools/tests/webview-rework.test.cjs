const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {resolve} = require('node:path');
const vm = require('node:vm');
const root = resolve(__dirname, '../..');
const load = (path, context) => vm.runInNewContext(readFileSync(resolve(root, path), 'utf8'), context);
const flush = () => new Promise(setImmediate);
function clock() {
  let id = 0;
  const timers = new Map();
  return {
    setTimeout(fn, ms) { timers.set(++id, {fn, ms}); return id; },
    clearTimeout(id) { timers.delete(id); },
    fire(ms) {
      for (const [id, timer] of [...timers]) if (timer.ms === ms) {
        timers.delete(id);
        timer.fn();
      }
    }
  };
}

test('pilot retries through a port received after the startup timeout', async () => {
  const timers = clock(), events = {}, window = {addEventListener: (name, fn) => events[name] = fn};
  load('poc/webview/src/main/assets/bridge.js', {window, ...timers});
  const first = assert.rejects(window.Pilot.call('hello'), /BRIDGE_TIMEOUT/);
  timers.fire(8000);
  await first;
  const port = {postMessage(raw) {
    const request = JSON.parse(raw);
    port.onmessage({data: JSON.stringify({v: 1, id: request.id, value: 'connected'})});
  }};
  events.message({data: 'fervo-pilot-v1', ports: [port]});
  assert.equal(await window.Pilot.call('hello'), 'connected');
});

test('a rejected autoplay attempt can open the same channel again', async () => {
  let plays = 0;
  const video = {currentTime: 0, duration: 0, readyState: 0, paused: true, error: null,
    setAttribute() {}, addEventListener() {},
    play() { return ++plays === 1 ? Promise.reject(new Error('NotAllowedError')) : Promise.resolve(); }};
  const window = {addEventListener() {}};
  load('poc/webview/browser/bridge.js', {window, document: {createElement: () => video,
    body: {insertBefore() {}}}, localStorage: {getItem: () => null, setItem() {}}});
  await assert.rejects(window.Pilot.call('player.open', {ref: 'hls'}), /NotAllowedError/);
  assert.equal((await window.Pilot.call('player.open', {ref: 'hls'})).ref, 'hls');
  assert.equal(plays, 2);
});

function startup(reply) {
  const timers = clock(), events = {}, requests = [], nodes = {};
  for (const id of ['shell', 'setup', 'playlist-form', 'playlist-url', 'setup-status', 'import-playlist', 'demo-mode', 'classic-mode', 'startup-type', 'startup-user', 'startup-password', 'startup-account']) {
    nodes[id] = {value: '', disabled: false, focus() {}};
  }
  const window = {FervoData: {catalogs: {}}, FervoApi: require('../../web-ui/api/client.js'),
    FervoGuide: require('../../web-ui/api/guide.js'), FervoSettings: require('../../web-ui/api/settings.js'),
    FervoLive: require('../../web-ui/api/live.js'), addEventListener: (name, fn) => events[name] = fn};
  load('web-ui/api/sources.js', Object.assign(window, {...timers}));
  load('web-ui/startup.js', {window, ...timers, location: {search: '?host=android'},
    sessionStorage: {getItem: () => null}, document: {getElementById: id => nodes[id],
      createElement: () => ({}), body: {appendChild() {}}}});
  const port = {postMessage(raw) {
    if (raw === 'fervo-design-ready-v1') return;
    const request = JSON.parse(raw);
    requests.push(request);
    if (request.op === 'settings.get') {
      port.onmessage({data: JSON.stringify({v: 1, id: request.id, value: {values: {}, writable: []}})});
      return;
    }
    const response = reply(request, requests.length);
    if (response) port.onmessage({data: JSON.stringify({v: 1, id: request.id, ...response})});
  }};
  events.message({data: 'fervo-design-v1', ports: [port]});
  return {timers, nodes, requests, submit: () => nodes['playlist-form'].onsubmit({preventDefault() {}})};
}

test('failed import and failed state refresh leave the form usable', async () => {
  const ui = startup((request, n) => n === 1 ? {value: {configured: false, pending: false}} : {error: 'UNAVAILABLE'});
  await flush();
  ui.nodes['playlist-url'].value = 'https://fixture.invalid/list.m3u';
  ui.submit();
  await flush();
  assert.equal(ui.nodes['import-playlist'].disabled, false);
  assert.match(ui.nodes['setup-status'].textContent, /Повторить чтение/);
  assert.equal(ui.nodes['playlist-url'].required, false);
  assert.equal(ui.nodes['import-playlist'].formNoValidate, true);
});

test('silent replies time out and unlock retry, with no pending call required', async () => {
  const ui = startup((request, n) => n === 1 ? {value: {configured: false, pending: false}} : null);
  await flush();
  ui.nodes['playlist-url'].value = 'https://fixture.invalid/list.m3u';
  ui.submit();
  ui.timers.fire(120000);
  await flush();
  ui.timers.fire(15000);
  await flush();
  assert.equal(ui.nodes['import-playlist'].disabled, false);
  assert.match(ui.nodes['setup-status'].textContent, /Повторить чтение/);
  assert.equal(ui.nodes['playlist-url'].required, false);
  assert.equal(ui.nodes['import-playlist'].formNoValidate, true);
});

test('URL and serialized-message limits reject before posting source.add', async () => {
  const ui = startup(() => ({value: {configured: false, pending: false}}));
  await flush();
  ui.nodes['playlist-url'].value = 'https://' + 'a'.repeat(4096);
  ui.submit();
  assert.match(ui.nodes['setup-status'].textContent, /4096/);
  ui.nodes['playlist-url'].value = 'https://' + '\\'.repeat(4088);
  ui.submit();
  await flush();
  assert.equal(ui.nodes['import-playlist'].disabled, false);
  assert.equal(ui.requests.filter(request => request.op === 'source.add').length, 0);
});

for (const failedOperation of ['source.state', 'catalog.list']) {
  test(`retry after ${failedOperation} fails reads the saved catalogue without a URL`, async () => {
    let failed = false;
    const ui = startup(request => {
      if (request.op === failedOperation && !failed) { failed = true; return {error: 'UNAVAILABLE'}; }
      if (request.op === 'source.state') return {value: {configured: true, pending: false, loading: false}};
      if (request.op === 'catalog.list' || request.op === 'catalog.categories') return {value: {items: [], nextOffset: null}};
      assert.fail('Unexpected import: ' + request.op);
    });
    await flush();
    assert.equal(ui.nodes['playlist-url'].value, '');
    assert.equal(ui.nodes['playlist-url'].required, false);
    assert.equal(ui.nodes['import-playlist'].disabled, false);
    ui.submit();
    await flush();
    assert.equal(ui.nodes.setup.hidden, true);
    assert.equal(ui.requests.filter(request => /^source\.(add|retry)$/.test(request.op)).length, 0);
  });
}

test('an import timeout polls native progress and never starts a duplicate import', async () => {
  let began = false, loading = false;
  const ui = startup(request => {
    if (request.op === 'source.add') { began = loading = true; return null; }
    if (request.op === 'source.state') return {value: {configured: began, pending: false, loading}};
    if (request.op === 'catalog.list' || request.op === 'catalog.categories') return {value: {items: [], nextOffset: null}};
    assert.fail('Unexpected operation: ' + request.op);
  });
  await flush();
  ui.nodes['playlist-url'].value = 'https://fixture.invalid/slow.m3u';
  ui.submit();
  ui.timers.fire(120000);
  await flush();
  assert.equal(ui.nodes['import-playlist'].disabled, true);
  assert.match(ui.nodes['setup-status'].textContent, /продолжается/);
  ui.submit();
  ui.timers.fire(1000);
  await flush();
  loading = false;
  ui.timers.fire(1000);
  await flush();
  assert.equal(ui.nodes.setup.hidden, true);
  assert.equal(ui.requests.filter(request => /^source\.(add|retry)$/.test(request.op)).length, 1);
});
