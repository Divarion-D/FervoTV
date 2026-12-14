'use strict';
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const os = require('node:os');
const { spawnSync } = require('node:child_process');
const { pathToFileURL } = require('node:url');
const { chromium } = require('../../tools/node_modules/playwright');
const platform = path.resolve(__dirname, '../..');
const repo = path.resolve(platform, '../..');

function fixture(hls = true) {
  const events = {}, documentEvents = {}, saved = {}, states = [];
  const message = { textContent: '' };
  const status = { hidden: true, querySelector: () => message,
    get textContent() { return message.textContent; } };
  const document = { hidden: false, getElementById: () => status,
    createElement: () => ({ track: {} }),
    addEventListener: (name, fn) => { documentEvents[name] = fn; } };
  const video = { duration: 30, currentTime: 0, paused: true, muted: false, ended: false,
    loads: 0, plays: 0, children: [],
    seekable: { length: 1, start: () => 0, end: () => 30 },
    canPlayType: type => /mp4/.test(type) || (hls && /mpegurl/i.test(type)) ? 'maybe' : '',
    addEventListener: (name, fn) => { events[name] = fn; },
    play() { this.plays++; this.paused = false; events.playing(); },
    pause() { this.paused = true; if (events.pause) events.pause(); },
    load() { this.loads++; },
    removeAttribute(name) { delete this[name]; },
    appendChild(track) { this.children.push(track); },
    removeChild(track) { this.children.splice(this.children.indexOf(track), 1); }
  };
  const context = vm.createContext({ document, Date, isFinite });
  context.window = context;
  for (const file of [path.join(repo, 'web-ui/playback.js'), path.join(platform, 'player/adapter.js')]) {
    vm.runInContext(fs.readFileSync(file, 'utf8'), context, { filename: file });
  }
  const positions = { get: key => saved[key], set: (key, value) => { saved[key] = value; } };
  const adapter = context.FervoPlayback.create(video, positions, state => states.push(state));
  return { adapter, video, events, document, documentEvents, saved, states, status };
}
const vod = () => ({ key: 'synthetic-vod', source: { src: 'assets/demo.mp4',
  audio: [{ src: 'assets/demo.mp4' }, { src: 'assets/demo-ambient.mp4' }],
  subtitles: [{ src: 'assets/demo-ru.vtt', label: 'Русский', language: 'ru' }] } });

test('native HLS probe and VOD retain shared lifecycle, tracks, resume and bounded seek', () => {
  const f = fixture();
  f.adapter.open({ source: { src: 'fixtures/live.m3u8' } });
  assert.equal(f.video.src, 'fixtures/live.m3u8');
  assert.equal(f.adapter.snapshot().state, 'playing');
  assert.equal(f.adapter.capabilities().hls, true);
  assert.equal(f.adapter.capabilities().drm, false);
  assert.equal(f.adapter.capabilities().hardwareVerified, false);
  f.adapter.open(vod());
  f.events.loadedmetadata();
  f.adapter.seek(12);
  assert.equal(f.video.currentTime, 12);
  f.adapter.seek(31);
  assert.equal(f.video.currentTime, 30);
  f.adapter.seek(12);
  f.adapter.setAudio(1);
  assert.equal(f.video.src, 'assets/demo-ambient.mp4');
  f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 12);
  f.adapter.setSubtitle(0);
  assert.equal(f.video.children[0].track.mode, 'showing');
  f.video.currentTime = 15;
  f.adapter.flush();
  f.adapter.stop();
  assert.equal(f.adapter.snapshot().state, 'idle');
  assert.equal(f.video.src, undefined);
  f.adapter.open(vod());
  f.events.loadedmetadata();
  assert.equal(f.video.currentTime, 15);
  const loads = f.video.loads;
  f.adapter.snapshot(); // Reading/presenting the same video must not load it again.
  assert.equal(f.video.loads, loads);
});

test('seek clamps both film boundaries before checking seekable ranges', () => {
  const f = fixture();
  f.adapter.open(vod());
  f.events.loadedmetadata();
  f.video.currentTime = 6;
  f.adapter.seek(f.video.currentTime - 10);
  assert.equal(f.video.currentTime, 0);
  f.video.currentTime = 26;
  f.adapter.seek(f.video.currentTime + 10);
  assert.equal(f.video.currentTime, 30);
  f.video.seekable = { length: 1, start: () => 10, end: () => 20 };
  f.video.currentTime = 12;
  f.adapter.seek(5);
  assert.equal(f.video.currentTime, 12, 'a real unseekable gap still cannot be selected');
  f.adapter.seek(Infinity);
  f.adapter.seek(NaN);
  f.video.duration = Infinity;
  f.adapter.seek(15);
  assert.equal(f.video.currentTime, 12);
  f.video.duration = 30;
  f.adapter.open({ source: { src: 'assets/live.mp4' } });
  f.events.loadedmetadata();
  f.video.currentTime = 6;
  f.adapter.seek(0);
  assert.equal(f.video.currentTime, 6, 'a finite live duration must not enable VOD seeking');
});

test('audio selection after a malformed open or stop does not throw or reload', () => {
  const f = fixture();
  for (const media of [{}, null, { source: {} }]) {
    f.adapter.open(media);
    assert.equal(f.adapter.snapshot().error.code, 'UNSUPPORTED');
    const loads = f.video.loads;
    assert.doesNotThrow(() => f.adapter.setAudio(0));
    assert.equal(f.video.loads, loads);
  }
  f.adapter.stop();
  assert.doesNotThrow(() => f.adapter.setAudio(0));
});

test('unsupported HLS, DRM and headers stop the old stream with an actionable error', () => {
  for (const source of [{ src: 'fixtures/live.m3u8' }, { src: 'a.mp4', drm: 'widevine' },
    { src: 'a.mp4', headers: { Authorization: 'synthetic' } }, { src: 'javascript:alert(1)' },
    { src: 'a.mp4', audio: [{ src: ' javascript:alert(1)' }] },
    { src: 'a.mp4', subtitles: [{ src: 'data:text/plain,synthetic' }] }]) {
    const f = fixture(false);
    f.adapter.open(vod());
    f.adapter.open({ source });
    assert.equal(f.video.src, undefined);
    assert.equal(f.adapter.snapshot().error.code, 'UNSUPPORTED');
    assert.equal(f.adapter.snapshot().state, 'error');
    assert.match(f.status.textContent, /Не поддерживается/);
    const plays = f.video.plays;
    f.adapter.retry();
    assert.equal(f.video.plays, plays);
    f.adapter.stop();
    assert.equal(f.adapter.snapshot().error, null);
  }
});

test('unknown codec maps DOM error 4 to UNSUPPORTED; network errors remain retryable', () => {
  const f = fixture();
  f.adapter.open({ source: { src: 'https://synthetic.invalid/stream' } });
  f.video.error = { code: 4 };
  f.events.error();
  assert.equal(f.states.at(-1).error.code, 'UNSUPPORTED');
  f.video.error = { code: 2 };
  f.events.error();
  assert.equal(f.states.at(-1).error.code, 'PLAYBACK_ERROR');
  const loads = f.video.loads;
  f.adapter.retry();
  assert.equal(f.video.loads, loads + 1);
});

test('visibility resumes previously playing VOD and preserves an explicit pause', () => {
  const f = fixture();
  f.adapter.open(vod());
  f.events.loadedmetadata();
  f.video.currentTime = 8;
  f.document.hidden = true;
  f.documentEvents.visibilitychange();
  assert.equal(f.saved['synthetic-vod'].position, 8);
  assert.equal(f.video.paused, true);
  f.document.hidden = false;
  f.documentEvents.visibilitychange();
  assert.equal(f.video.paused, false);
  f.adapter.toggle();
  assert.equal(f.video.paused, true);
  f.document.hidden = true;
  f.documentEvents.visibilitychange();
  f.document.hidden = false;
  f.documentEvents.visibilitychange();
  assert.equal(f.video.paused, true);
});

test('packaged inventory contains exactly the explicit shared and platform resources', () => {
  const allowlist = require('../../tools/resources.json');
  const report = JSON.parse(fs.readFileSync(path.join(platform, 'build/package-report.json')));
  const sharedFiles = [...new Set(allowlist.shared.concat(report.entryScripts))];
  assert.deepEqual(report.resources.map(row => row.file), sharedFiles);
  function files(dir, prefix = '') {
    return fs.readdirSync(dir, { withFileTypes: true }).flatMap(entry => entry.isDirectory() ?
      files(path.join(dir, entry.name), prefix + entry.name + '/') : [prefix + entry.name]);
  }
  const expected = [...sharedFiles, ...allowlist.app.map(name => name === 'bootstrap.js' ?
    'webos/bootstrap.js' : name), ...allowlist.data.map(name => 'webos/data/' + name), 'webos/adapter.js', 'LICENSE'];
  assert.deepEqual(files(path.join(platform, 'build/app')).sort(), expected.sort());
});

test('entry script dependencies are packaged safely and fixed resources reject symlinks', { timeout: 60000 }, async t => {
  const temporary = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-webos-build-test-'));
  t.after(() => fs.rmSync(temporary, { recursive: true, force: true }));
  const fixturePlatform = path.join(temporary, 'platforms/webos');
  const fixtureTools = path.join(fixturePlatform, 'tools');
  const allowlist = require('../../tools/resources.json');
  function copy(root, name) {
    const target = path.join(temporary, path.relative(repo, root), name);
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.copyFileSync(path.join(root, name), target);
  }
  const inputReport = JSON.parse(fs.readFileSync(path.join(platform, 'build/package-report.json')));
  for (const name of new Set(allowlist.shared.concat(inputReport.entryScripts))) {
    copy(path.join(repo, 'web-ui'), name);
  }
  for (const name of allowlist.app) copy(path.join(platform, 'app'), name);
  for (const name of allowlist.data) copy(path.join(platform, 'data'), name);
  for (const name of ['tools/build.cjs', 'tools/resources.json', 'player/adapter.js']) copy(platform, name);
  copy(repo, 'LICENSE');
  copy(repo, 'tools/build-web-locales.cjs');
  for (const name of fs.readdirSync(path.join(repo, 'web-ui/locales'))) copy(path.join(repo, 'web-ui'), 'locales/' + name);
  fs.symlinkSync(path.join(platform, 'tools/node_modules'), path.join(fixtureTools, 'node_modules'), 'dir');
  const sentinel = path.join(temporary, 'private-sentinel.js');
  fs.writeFileSync(sentinel, 'window.privateSentinel = true;');
  for (const name of ['LICENSE', 'platforms/webos/player/adapter.js']) {
    const file = path.join(temporary, name);
    const original = fs.readFileSync(file);
    fs.unlinkSync(file);
    fs.symlinkSync(sentinel, file);
    const rejected = spawnSync(process.execPath, [path.join(fixtureTools, 'build.cjs')], { encoding: 'utf8', timeout: 20000 });
    assert.equal(rejected.status, 1, name + ' symlink must stop the build');
    assert.match(rejected.stderr, /Packaged resources must not use symlinks/);
    fs.unlinkSync(file);
    fs.writeFileSync(file, original);
  }
  const sourceScript = path.join(temporary, 'web-ui/api/f67-entry.js');
  fs.writeFileSync(sourceScript, 'window.FervoBuildFixture = {create: function () {return {synthetic: true};}};');
  fs.appendFileSync(path.join(temporary, 'web-ui/api.js'), ';window.f67RootEntry = true;');
  const index = path.join(temporary, 'web-ui/index.html');
  const anchor = '  <script src="startup.js"></script>';
  fs.writeFileSync(index, fs.readFileSync(index, 'utf8').replace(anchor,
    (inputReport.entryScripts.includes('api.js') ? '' : '  <script src="api.js"></script>\n') +
    '  <script src="./api/f67-entry.js?v=fixture#dependency"></script>\n' + anchor));
  const startup = path.join(temporary, 'web-ui/startup.js');
  fs.writeFileSync(startup, 'window.fixtureEntry = window.FervoBuildFixture.create();\n' + fs.readFileSync(startup, 'utf8'));
  fs.writeFileSync(path.join(temporary, 'web-ui/private.m3u'), '#EXTM3U\nhttp://synthetic.invalid/private');
  fs.writeFileSync(path.join(temporary, 'web-ui/assets/private.js'), 'window.privateSentinel = true;');
  const built = spawnSync(process.execPath, [path.join(fixtureTools, 'build.cjs')], { encoding: 'utf8', timeout: 30000 });
  assert.equal(built.status, 0, built.stderr + built.stdout);
  const report = JSON.parse(fs.readFileSync(path.join(fixturePlatform, 'build/package-report.json')));
  assert.ok(report.entryScripts.includes('api/f67-entry.js'));
  for (const name of ['api.js', 'api/client.js', 'api/f67-entry.js']) {
    assert.ok(report.resources.some(row => row.file === name && row.sourceSha256 === row.packagedSha256));
  }
  const app = path.join(fixturePlatform, 'build/app');
  assert.equal(fs.existsSync(path.join(app, 'private.m3u')), false);
  assert.equal(fs.existsSync(path.join(app, 'assets/private.js')), false);
  const browser = await chromium.launch({ headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? { executablePath: process.env.CHROMIUM_EXECUTABLE } : {}) });
  t.after(() => browser.close());
  const context = await browser.newContext({ offline: true });
  t.after(() => context.close());
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  await page.goto(pathToFileURL(path.join(app, 'index.html')).href + '?mode=tv');
  await page.waitForFunction(() => !document.getElementById('import-playlist').disabled);
  await page.locator('#playlist-url').waitFor({state: 'visible'});
  assert.equal(await page.evaluate(() => window.fixtureEntry.synthetic && window.f67RootEntry), true);
  assert.deepEqual(errors, []);
});

test('clean packaged UI starts offline at source setup without test fixtures', {timeout: 30000}, async t => {
  const browser = await chromium.launch({headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? {executablePath: process.env.CHROMIUM_EXECUTABLE} : {})});
  t.after(() => browser.close());
  const page = await browser.newPage({offline: true});
  const errors = []; page.on('pageerror', e => errors.push(e.message));
  await page.goto(pathToFileURL(path.join(platform, 'build/app/index.html')).href);
  await page.locator('#playlist-url').waitFor({state: 'visible'});
  await page.waitForFunction(() => !document.getElementById('import-playlist').disabled);
  assert.match(page.url(), /mode=tv/);
  assert.equal(await page.locator('#shell').isVisible(), false);
  assert.equal(await page.locator('#demo-mode').count(), 0);
  assert.deepEqual(errors, []);
});
