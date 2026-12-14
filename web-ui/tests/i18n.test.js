'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const i18n = require('../i18n.js');
const resources = require('../locales.js');
const strings = resources.dictionaries;
const {bundle} = require('../../tools/build-web-locales.cjs');
const settings = require('../api/settings.js');
const web = path.resolve(__dirname, '..');

for (const [code, system] of [['de', 'de-DE'], ['pt-br', 'pt-BR']]) test('adding JSON locale ' + code + ' preserves its registry code, fallback and platform validation', async () => {
  const directory = fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'fervo-locales-'));
  try {
    fs.cpSync(path.join(web, 'locales'), path.join(directory, 'locales'), {recursive: true});
    fs.writeFileSync(path.join(directory, 'locales/languages.json'), JSON.stringify(resources.languages.concat({code, name: 'Test language'})));
    fs.writeFileSync(path.join(directory, 'locales', code + '.json'), JSON.stringify({home: 'Test home', playlist_added: 'Test {name}'}));
    const root = {navigator: {language: system}, document: {documentElement: {}, querySelectorAll: () => []}};
    root.window = root;
    vm.runInNewContext(bundle(directory), root);
    vm.runInNewContext(fs.readFileSync(path.join(web, 'i18n.js'), 'utf8'), root);
    const extra = root.FervoI18n;
    assert.equal(extra.t('home'), 'Test home');
    assert.equal(extra.t('playlist_added', {name: 'IPTV'}), 'Test IPTV');
    assert.equal(extra.t('settings'), 'Settings');
    assert.equal(extra.count('channels', 2), '2 channels');
    assert.equal(extra.t('missing_key'), 'missing_key');
    assert.equal(extra.languages().at(-1)[1], 'Test language');
    extra.use(code);
    assert.equal(extra.selection(), code);
    assert.equal(root.document.documentElement.lang, code);
    root.FervoWebOSData = {error: code => new Error(code)};
    vm.runInNewContext(fs.readFileSync(path.resolve(web, '../platforms/webos/data/api.js'), 'utf8'), root);
    let saved;
    const api = root.FervoWebOSData.create({transaction: () => Promise.resolve(), get: async () => saved,
      put: async (_, value) => { saved = structuredClone(value); }});
    assert.equal((await api.call('settings.set', {values: {language: code}})).values.language, code);
    assert.equal((await api.call('settings.get', {})).values.language, code);
  } finally { fs.rmSync(directory, {recursive: true, force: true}); }
});

function browserFixture(intl = Intl) {
  const nodes = {}, events = {}, store = new Map();
  const node = id => nodes[id] || (nodes[id] = {
    id, value: '', hidden: true, innerHTML: '', textContent: '', style: {}, attributes: {}, offsetWidth: 1,
    classList: {add() {}, remove() {}, toggle() {}}, contains() { return true; },
    querySelectorAll() { return []; }, querySelector() { return null; }, parentNode: {addEventListener() {}},
    getAttribute(key) { return this.attributes[key] || null; }, setAttribute(key, value) { this.attributes[key] = value; },
    removeAttribute(key) { delete this.attributes[key]; }, focus() {}, addEventListener() {}, appendChild() {}
  });
  const root = {Intl: intl, navigator: {language: 'ru-RU', userAgent: ''}, innerWidth: 800,
    location: {search: '?mode=mobile'}, history: {state: null, pushState() {}, replaceState() {}},
    localStorage: {getItem: key => store.get(key), setItem: (key, value) => store.set(key, value)},
    sessionStorage: {getItem() {}}, setTimeout() {}, clearTimeout() {}, setInterval() {},
    document: {createElement: () => node('new-option'), getElementById: node, activeElement: node('active'), documentElement: node('html'),
      querySelector: () => node('meta'), querySelectorAll: () => [], addEventListener: (name, fn) => { events['document-' + name] = fn; }},
    addEventListener: (name, fn) => { events[name] = fn; }};
  root.window = root;
  const context = vm.createContext(root);
  const load = file => vm.runInContext(fs.readFileSync(path.join(web, file), 'utf8'), context, {filename: file});
  load('locales.js'); load('i18n.js');
  return {root, node, events, load};
}

test('all shared UI keys have RU/EN resources with the same placeholders', () => {
  function placeholders(value) { return [...String(value).matchAll(/\{\w+\}/g)].map(m => m[0]).sort(); }
  assert.deepEqual(Object.keys(strings.en), Object.keys(strings.ru));
  assert.equal(fs.readFileSync(path.join(web, 'locales.js'), 'utf8'), bundle());
  for (const [key, english] of Object.entries(strings.en)) {
    const values = [english, strings.ru[key]];
    for (const value of values) assert.ok(value, key);
    if (typeof values[0] === 'string') assert.deepEqual(placeholders(values[0]), placeholders(values[1]), key);
    else for (const forms of values) for (const text of Object.values(forms)) assert.deepEqual(placeholders(text), ['{n}'], key);
  }
  for (const file of ['app.js', 'startup.js', 'api/sources.js', 'api/settings.js']) {
    for (const match of fs.readFileSync(path.join(web, file), 'utf8').matchAll(/\bt\(['"]([^'"]+)['"]\s*[,)]/g)) {
      assert.ok(strings.en[match[1]], `${file}: ${match[1]}`);
    }
  }
  for (const match of fs.readFileSync(path.join(web, 'index.html'), 'utf8').matchAll(/data-i18n(?:-label)?="([^"]+)"/g)) assert.ok(strings.en[match[1]], match[1]);
});

test('RU/EN plural categories include Russian 11–14 and large counts', () => {
  i18n.use('ru');
  for (const [n, word] of [[0, 'каналов'], [1, 'канал'], [2, 'канала'], [5, 'каналов'], [11, 'каналов'], [14, 'каналов'], [21, 'канал'], [22, 'канала'], [111, 'каналов']]) {
    assert.equal(i18n.count('channels', n), `${n} ${word}`);
  }
  assert.equal(i18n.count('seasons', 5), '5 сезонов');
  i18n.use('en');
  assert.equal(i18n.count('channels', 1), '1 channel');
  assert.equal(i18n.count('channels', 2), '2 channels');
});

test('system locale determines formatting and RTL, untranslated strings fall back to English', () => {
  const date = Date.UTC(2026, 11, 13, 16, 5);
  for (const locale of ['ru-RU', 'en-US', 'ar-EG']) {
    i18n.use('', locale);
    assert.equal(i18n.date(date, {dateStyle: 'long', timeZone: 'UTC'}), new Intl.DateTimeFormat(locale, {dateStyle: 'long', timeZone: 'UTC'}).format(date));
    assert.equal(i18n.number(123456.75), new Intl.NumberFormat(locale).format(123456.75));
    assert.equal(i18n.direction(), locale === 'ar-EG' ? 'rtl' : 'ltr');
  }
  assert.equal(i18n.t('home'), 'Home');
  i18n.use('ru');
  const ru = strings.ru.home;
  try { strings.ru.home = ''; assert.equal(i18n.t('home'), 'Home'); }
  finally { strings.ru.home = ru; }
  i18n.use('', 'invalid_tag');
  assert.equal(i18n.locale(), 'en');
  assert.throws(() => i18n.use('bad'), /INVALID_LANGUAGE/);
});

test('browser selection survives a new document and updates annotated text', () => {
  const store = new Map(), node = {textContent: '', getAttribute: () => 'home', setAttribute() {}};
  function document() {
    const root = {navigator: {language: 'ru-RU'}, localStorage: {getItem: k => store.get(k), setItem: (k, v) => store.set(k, v)},
      document: {documentElement: {}, querySelectorAll: selector => selector === '[data-i18n]' ? [node] : []}};
    vm.runInNewContext(fs.readFileSync(path.join(web, 'locales.js'), 'utf8'), root);
    vm.runInNewContext(fs.readFileSync(path.join(web, 'i18n.js'), 'utf8'), root);
    return root;
  }
  let root = document();
  assert.equal(node.textContent, 'Главная');
  root.FervoI18n.use('en');
  assert.equal(node.textContent, 'Home');
  root = document();
  assert.equal(root.FervoI18n.selection(), 'en');
  assert.equal(root.document.documentElement.lang, 'en');
  root.FervoI18n.use('', 'ar');
  assert.equal(root.document.documentElement.dir, 'rtl');
  assert.equal(node.textContent, 'Home');
});

test('platform settings keep the old selection, translate choices lazily and preserve language on unrelated writes', async () => {
  let saved = {language: 'ru', epgDays: 7}, notifications = 0, applied = 0;
  const api = settings.create({call: async (op, args) => {
    if (op === 'settings.set') Object.assign(saved, args.values);
    return {values: {...saved}, systemLanguage: 'en-US'};
  }});
  api.bind({dialogOption: () => '', esc: value => value, stateChanged() {}, changed() { applied++; }});
  i18n.onChange(() => notifications++);
  await api.read();
  assert.equal(i18n.t('settings'), 'Настройки');
  assert.equal(api.modal({type: 'settings-choice', key: 'language'}).label, 'Язык интерфейса');
  const document = {type: 'settings-document', document: 'changelog', text: 'Текст документа'};
  assert.equal(api.modal(document).label, 'Что нового');
  await api.write({language: 'en'});
  assert.equal(api.modal({type: 'settings-choice', key: 'language'}).label, 'Interface language');
  assert.equal(api.modal(document).label, 'What’s new');
  assert.ok(api.modal(document).body.includes('Текст документа'));
  const before = notifications;
  await api.write({epgDays: 5});
  assert.equal(notifications, before);
  assert.equal(saved.language, 'en');
  const previous = notifications; saved.theme = 'fjord';
  await api.read();
  assert.equal(notifications, previous, 'unchanged language emits no language event');
  assert.equal(applied, 2, 'both reads notify the bound UI, even with the same language');
  assert.equal(api.values.theme, 'fjord');
});

test('LG uses its persisted settings record and rejects unsupported languages atomically', async () => {
  const stored = new Map([['settings', {language: 'ru', theme: 'graphite'}]]);
  const root = {FervoI18n: i18n, FervoWebOSData: {error: code => Object.assign(new Error(code), {code})}};
  root.window = root;
  vm.runInNewContext(fs.readFileSync(path.resolve(web, '../platforms/webos/data/api.js'), 'utf8'), root);
  const store = {transaction: () => Promise.resolve(), get: async (_, key) => structuredClone(stored.get(key)),
    put: async (_, value, key) => { stored.set(key, structuredClone(value)); }};
  let api = root.FervoWebOSData.create(store);
  assert.equal((await api.call('settings.get', {})).values.language, 'ru');
  await api.call('settings.set', {values: {language: 'en'}});
  api = root.FervoWebOSData.create(store);
  assert.equal((await api.call('settings.get', {})).values.language, 'en');
  await assert.rejects(api.call('settings.set', {values: {language: 'ar', theme: 'plum'}}), /INVALID/);
  assert.equal((await api.call('settings.get', {})).values.theme, 'graphite');
});

test('out-of-range Xtream expiry cannot remove source controls after checking an account', async () => {
  const {root, load} = browserFixture();
  load('api/sources.js');
  const source = {sourceId: 'xtream', type: 'XTREAM', title: 'Provider', label: 'P', savedAt: 0};
  const api = root.FervoSources.create(async op => op === 'source.check' ?
    {expiresAtEpochSeconds: Number('9223372036854775807')} : {items: [source]}, async () => {}, () => {});
  let html, failure, finish;
  const rendered = new Promise(resolve => { finish = resolve; });
  api.bind({esc: String, attr: () => '', settingText: (title, details) => title + details,
    control: (id, action, text) => `<button id="${id}">${text}</button>`, updatePage() {
      try { html = api.rows(); } catch (error) { failure = error; }
      if (!api.isBusy()) finish();
    }});
  await api.read();
  api.action('source-check', source.sourceId);
  await rendered;
  assert.ifError(failure);
  assert.match(html, /Срок: —/);
  assert.match(html, /source-edit-xtream/);
  assert.match(html, /source-remove-xtream/);
  assert.equal(root.FervoI18n.date(Infinity), '—');
  assert.equal(root.FervoI18n.date(-8640000000000001), '—');
  assert.notEqual(root.FervoI18n.date(0), '—');
});

test('legacy Intl without PluralRules or getCanonicalLocales still supports RU/EN and RTL', () => {
  const {root} = browserFixture({NumberFormat: Intl.NumberFormat, DateTimeFormat: Intl.DateTimeFormat});
  const legacy = root.FervoI18n;
  for (const language of ['ru', 'en']) {
    legacy.use(language);
    assert.equal(legacy.t('home'), strings[language].home);
    for (const n of [0, 1, 2, 5, 11, 12, 14, 21, 22, 111, 1001, -1, -22, 1.5, 2.25]) {
      const forms = strings[language].count_channels;
      const expected = forms[new Intl.PluralRules(language).select(n)] || forms.other;
      assert.equal(legacy.count('channels', n), expected.replace('{n}', new Intl.NumberFormat(language).format(n)));
    }
  }
  legacy.use('', 'ar-EG');
  assert.equal(legacy.direction(), 'rtl');
  assert.equal(legacy.t('home'), 'Home');
  legacy.use('', 'invalid_tag');
  assert.equal(legacy.locale(), 'en');
});

test('legacy Hebrew and Yiddish system tags retain canonical locales and RTL with either Intl profile', () => {
  for (const intl of [Intl, {NumberFormat: Intl.NumberFormat, DateTimeFormat: Intl.DateTimeFormat}]) {
    const {root} = browserFixture(intl);
    for (const [tag, canonical] of [['iw-IL', 'he-IL'], ['iw', 'he'], ['IW-IL', 'he-IL'], ['ji', 'yi'], ['ji-UA', 'yi-UA']]) {
      root.FervoI18n.use('', tag);
      assert.equal(root.FervoI18n.locale(), canonical);
      assert.equal(root.document.documentElement.dir, 'rtl');
      assert.equal(root.FervoI18n.t('home'), 'Home');
      root.FervoI18n.use('en', tag);
      assert.equal(root.document.documentElement.dir, 'ltr');
    }
  }
});

for (const transport of ['port', 'legacy']) test('Android language refresh over ' + transport + ' synchronizes Home and settings', async () => {
  const {root, node, load, events} = browserFixture();
  root.location.search = '?host=android';
  let saved = 'ru';
  root.FervoSources = {create: () => ({read: () => Promise.resolve()})};
  root.FervoData = {catalogs: {}};
  root.FervoLive = {create: data => {data.live = {load: () => Promise.resolve(), invalidate() {}};}};
  root.FervoGuide = {create() {}};
  root.document.body = {appendChild() {}};
  load('api/contract.js'); load('api/client.js'); load('api/settings.js'); load('startup.js');
  const port = {postMessage(raw) {
    if (raw === 'fervo-design-ready-v1') return;
    const request = JSON.parse(raw);
    if (request.op === 'settings.set') saved = request.args.values.language;
    const value = request.op === 'source.state' ? {configured: false, pending: false} : {values: {language: saved}};
    queueMicrotask(() => port.onmessage({data: JSON.stringify({v: 1, id: request.id, value})}));
  }};
  if (transport === 'port') events.message({data: 'fervo-design-v1', ports: [port]});
  else {
    root.FervoNative = {postMessage(raw) {
      const envelope = JSON.parse(raw);
      assert.equal(envelope.document, 42);
      port.postMessage(envelope.data);
    }};
    port.onmessage = event => root.FervoNative.onmessage(event);
    root.fervoConnectNative(42);
  }
  await new Promise(setImmediate);
  assert.equal(root.FervoI18n.selection(), 'ru');
  saved = 'en';
  root.fervoRefreshLanguage();
  await new Promise(setImmediate);
  assert.equal(root.FervoI18n.selection(), 'en');
  await root.FervoData.settings.write({language: 'ru'});
  await new Promise(setImmediate);
  assert.equal(saved, 'ru');
  assert.equal(root.FervoI18n.selection(), 'ru');
});
