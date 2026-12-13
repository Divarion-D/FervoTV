'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const i18n = require('../i18n.js');
const strings = require('../locales.js');
const settings = require('../api/settings.js');
const web = path.resolve(__dirname, '..');

test('all shared UI keys have RU/EN resources with the same placeholders', () => {
  function placeholders(value) { return [...String(value).matchAll(/\{\w+\}/g)].map(m => m[0]).sort(); }
  for (const [key, values] of Object.entries(strings)) {
    assert.equal(values.length, 2, key);
    for (const value of values) assert.ok(value, key);
    if (typeof values[0] === 'string') assert.deepEqual(placeholders(values[0]), placeholders(values[1]), key);
    else for (const forms of values) for (const text of Object.values(forms)) assert.deepEqual(placeholders(text), ['{n}'], key);
  }
  for (const file of ['app.js', 'startup.js', 'api/sources.js', 'api/settings.js']) {
    for (const match of fs.readFileSync(path.join(web, file), 'utf8').matchAll(/\bt\(['"]([^'"]+)['"]/g)) {
      assert.ok(strings[match[1]], `${file}: ${match[1]}`);
    }
  }
  for (const match of fs.readFileSync(path.join(web, 'index.html'), 'utf8').matchAll(/data-i18n(?:-label)?="([^"]+)"/g)) assert.ok(strings[match[1]], match[1]);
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
  const ru = strings.home[1];
  try { strings.home[1] = ''; assert.equal(i18n.t('home'), 'Home'); }
  finally { strings.home[1] = ru; }
  i18n.use('', 'invalid_tag');
  assert.equal(i18n.locale(), 'en');
  assert.throws(() => i18n.use('bad'), /INVALID_LANGUAGE/);
});

test('browser selection survives a new document and updates annotated text', () => {
  const store = new Map(), node = {textContent: '', getAttribute: () => 'add_playlist', setAttribute() {}};
  function document() {
    const root = {navigator: {language: 'ru-RU'}, localStorage: {getItem: k => store.get(k), setItem: (k, v) => store.set(k, v)},
      document: {documentElement: {}, querySelectorAll: selector => selector === '[data-i18n]' ? [node] : []}};
    vm.runInNewContext(fs.readFileSync(path.join(web, 'locales.js'), 'utf8'), root);
    vm.runInNewContext(fs.readFileSync(path.join(web, 'i18n.js'), 'utf8'), root);
    return root;
  }
  let root = document();
  assert.equal(node.textContent, 'Добавить плейлист');
  root.FervoI18n.use('en');
  assert.equal(node.textContent, 'Add playlist');
  root = document();
  assert.equal(root.FervoI18n.selection(), 'en');
  assert.equal(root.document.documentElement.lang, 'en');
  root.FervoI18n.use('', 'ar');
  assert.equal(root.document.documentElement.dir, 'rtl');
  assert.equal(node.textContent, 'Add playlist');
});

test('platform settings keep the old selection, translate choices lazily and preserve language on unrelated writes', async () => {
  let saved = {language: 'ru', epgDays: 7}, notifications = 0;
  const api = settings.create({call: async (op, args) => {
    if (op === 'settings.set') Object.assign(saved, args.values);
    return {values: {...saved}, systemLanguage: 'en-US'};
  }});
  api.bind({dialogOption: () => '', esc: value => value, stateChanged() {}});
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
});

test('LG uses its persisted settings record and rejects unsupported languages atomically', async () => {
  const stored = new Map([['settings', {language: 'ru', theme: 'graphite'}]]);
  const root = {FervoWebOSData: {error: code => Object.assign(new Error(code), {code})}};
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
