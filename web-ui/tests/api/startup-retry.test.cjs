const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {resolve} = require('node:path');
const vm = require('node:vm');
const root = resolve(__dirname, '../../..');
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

function startup(reply, connect = true) {
  const timers = clock(), events = {}, requests = [], shell = {hidden: true}, scripts = [];
  const i18n = require('../../i18n.js'); i18n.use('ru');
  const window = {FervoI18n: i18n, FervoData: {catalogs: {channels: [{id: 'demo'}]}},
    FervoApi: require('../../api/client.js'), FervoGuide: require('../../api/guide.js'),
    FervoSettings: require('../../api/settings.js'), FervoLive: require('../../api/live.js'),
    addEventListener: (name, fn) => events[name] = fn};
  load('web-ui/api/sources.js', Object.assign(window, timers));
  load('web-ui/startup.js', {window, ...timers, document: {
    getElementById: id => { assert.equal(id, 'shell'); return shell; },
    createElement: () => ({}), body: {appendChild(script) { scripts.push(script.src); }}
  }});
  window.fervoSources.bind({updatePage() {}});
  const port = {postMessage(raw) {
    if (raw === 'fervo-design-ready-v1') return;
    const request = JSON.parse(raw); requests.push(request);
    const result = reply(request);
    if (result) port.onmessage({data: JSON.stringify({v: 1, id: request.id, ...result})});
  }};
  const attach = () => events.message({data: 'fervo-design-v1', ports: [port]});
  if (connect) attach();
  return {timers, shell, scripts, requests, window, attach};
}
function response(request, state = {}) {
  if (request.op === 'settings.get') return {value: {values: {language: 'ru'}}};
  if (request.op === 'source.state') return {value: {configured: false, loading: false, pending: false, items: [], ...state}};
  if (request.op === 'catalog.list' || request.op === 'catalog.categories') return {value: {items: [], nextOffset: null}};
  assert.fail('Unexpected operation: ' + request.op);
}
for (const state of [{}, {configured: true}, {pending: true, pendingSourceId: 'pending', items: [{sourceId: 'pending', pending: true}]}]) {
  test('empty, configured and pending profiles launch the shell without an import: ' + JSON.stringify(state), async () => {
    const ui = startup(request => response(request, state)); await flush();
    assert.equal(ui.shell.hidden, false);
    assert.deepEqual(ui.scripts, ['app.js']);
    assert.equal(ui.window.FervoData.catalogs.channels.length, 0);
    assert.equal(ui.window.FervoData.catalogAvailable, true);
    assert.equal(ui.window.fervoSources.isEmpty(), !state.configured && !state.pending);
    assert.equal(ui.requests.some(r => /^source\.(add|retry)$/.test(r.op)), false);
  });
}
for (const operation of ['source.state', 'catalog.list']) test(operation + ' failure opens the shell; source settings can refresh without a URL', async () => {
  let failed = false;
  const ui = startup(request => {
    if (request.op === operation && !failed) { failed = true; return {error: 'UNAVAILABLE'}; }
    return response(request, {configured: true});
  });
  await flush(); assert.equal(ui.shell.hidden, false);
  assert.equal(ui.window.FervoData.catalogAvailable, false);
  ui.window.fervoSources.action('source-read', '', 'source-read'); await flush();
  assert.equal(ui.window.FervoData.catalogAvailable, true);
  assert.deepEqual(ui.scripts, ['app.js']);
});
test('loading source opens the shell while polling; completion updates the catalogue', async () => {
  let loading = true;
  const ui = startup(request => response(request, {configured: true, loading}));
  await flush(); ui.timers.fire(8000);
  assert.equal(ui.shell.hidden, false);
  loading = false; ui.timers.fire(1000); await flush();
  assert.equal(ui.window.FervoData.catalogAvailable, true);
  assert.deepEqual(ui.scripts, ['app.js']);
});
test('missing bridge opens usable shell and a late bridge reuses the same data and app', async () => {
  const ui = startup(response, false), data = ui.window.FervoData;
  ui.timers.fire(8000); assert.equal(ui.shell.hidden, false);
  assert.equal(data.catalogAvailable, false);
  assert.equal(ui.window.fervoSources.isEmpty(), false, 'unknown source state is not an empty profile');
  ui.attach(); await flush();
  assert.equal(ui.window.FervoData, data);
  assert.equal(data.catalogAvailable, true);
  assert.deepEqual(ui.scripts, ['app.js']);
});
test('silent source state timeout opens shell without duplicate import', async () => {
  const ui = startup(request => request.op === 'settings.get' ? response(request) : null);
  await flush(); ui.timers.fire(8000); ui.timers.fire(15000); await flush();
  assert.equal(ui.shell.hidden, false);
  assert.equal(ui.window.FervoData.catalogAvailable, false);
  assert.deepEqual(ui.scripts, ['app.js']);
});
test('unavailable settings keep the language and still launch the empty Home data', async () => {
  const ui = startup(request => request.op === 'settings.get' ? {error: 'UNAVAILABLE'} : response(request));
  await flush();
  assert.equal(ui.shell.hidden, false);
  assert.equal(ui.window.FervoI18n.selection(), 'ru');
  assert.equal(ui.window.FervoData.catalogAvailable, true);
});
