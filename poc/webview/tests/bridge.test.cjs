const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const {resolve} = require('node:path');
const vm = require('node:vm');
const root = resolve(__dirname, '../../..');
const load = (path, context) => vm.runInNewContext(readFileSync(resolve(root, path), 'utf8'), context);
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
