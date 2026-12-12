'use strict';

const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../../../web-ui');
const mime = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript',
  '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff',
  '.mp4': 'video/mp4', '.vtt': 'text/vtt' };
let browser;
before(async () => {
  browser = await chromium.launch({ headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? { executablePath: process.env.CHROMIUM_EXECUTABLE } : {}) });
});
after(async () => { if (browser) await browser.close(); });

async function site(t, mode, favorites = {}, options = {}) {
  const context = await browser.newContext({ viewport: mode === 'mobile' ?
    { width: 360, height: 800 } : { width: 1280, height: 720 }, hasTouch: true,
    ...(options.storageState ? { storageState: options.storageState } : {}),
    locale: 'ru-RU', timezoneId: 'Europe/Moscow', reducedMotion: 'reduce' });
  t.after(() => context.close());
  await context.route('**/*', async route => {
    const url = new URL(route.request().url());
    assert.equal(url.origin, 'http://fervo.test');
    const file = await fs.realpath(path.join(root, decodeURIComponent(url.pathname)));
    assert.ok(file.startsWith(root + path.sep));
    let body = await fs.readFile(file);
    if (options.emptyChannels && path.basename(file) === 'demo-data.js') {
      body = Buffer.concat([body, Buffer.from('\nwindow.FervoData.catalogs.channels = [];')]);
    }
    if (options.connected && path.basename(file) === 'app.js') {
      body = Buffer.concat([Buffer.from("if (sessionStorage.getItem('fervo.openDemo') !== '1') window.FervoData.connected = true; window.fervoClassic = function () { sessionStorage.removeItem('fervo.openDemo'); location.reload(); };\n"), body]);
    }
    await route.fulfill({ body, contentType: mime[path.extname(file)] || 'application/octet-stream' });
  });
  await context.addInitScript(({ favorites, navigation, blockStorage }) => {
    localStorage.setItem('fervo-tv.favorites', JSON.stringify(favorites));
    if (navigation !== undefined && localStorage.getItem('fervo-tv.navigation') === null) {
      localStorage.setItem('fervo-tv.navigation', navigation);
    }
    if (blockStorage) {
      Storage.prototype.getItem = Storage.prototype.setItem = () => { throw new DOMException('Unavailable', 'SecurityError'); };
    }
  }, { favorites, navigation: options.navigation, blockStorage: options.blockStorage });
  const page = await context.newPage();
  page.setDefaultTimeout(5000);
  const errors = [];
  page.on('pageerror', error => errors.push(error.name));
  t.after(() => assert.deepEqual(errors, [], 'no page errors'));
  await page.clock.setFixedTime(new Date('2026-12-12T09:00:00Z'));
  await page.goto('http://fervo.test/index.html?mode=' + mode);
  await page.locator('#nav-movies').waitFor();
  return page;
}

async function focused(page, id) {
  await page.waitForFunction(value => document.activeElement.id === value, id);
  const clipped = await page.locator('#' + id).evaluate(node => {
    const r = node.getBoundingClientRect();
    if (r.left < 0 || r.top < 0 || r.right > innerWidth || r.bottom > innerHeight) return 'viewport';
    for (let parent = node.parentElement; parent; parent = parent.parentElement) {
      const style = getComputedStyle(parent);
      const bounds = parent.getBoundingClientRect();
      const left = bounds.left + parent.clientLeft;
      const top = bounds.top + parent.clientTop;
      if ((style.overflowX !== 'visible' && (r.left < left || r.right > left + parent.clientWidth)) ||
          (style.overflowY !== 'visible' && (r.top < top || r.bottom > top + parent.clientHeight))) {
        return { parent: parent.id || parent.className, rect: r.toJSON(),
          clip: { left, top, right: left + parent.clientWidth, bottom: top + parent.clientHeight } };
      }
    }
    return null;
  });
  assert.equal(clipped, null, id + ' is inside viewport and all clipping ancestors: ' + JSON.stringify(clipped));
}

const scroll = page => page.locator('#main').evaluate(node => node.scrollTop);

test('new document restores menu → card and Back without the old JS context', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  const storageState = await page.context().storageState();
  await page.context().close();
  const restored = await site(t, 'mobile', {}, { storageState });
  await restored.locator('#detail-back').waitFor();
  assert.equal(await restored.locator('#detail-favorite').getAttribute('data-id'), 'neon');
  await restored.locator('#detail-back').tap();
  await restored.locator('.screen-catalog').waitFor();
  await focused(restored, 'card-movies-pesok');
  await restored.keyboard.press('Escape');
  await restored.locator('.screen-home').waitFor();
  assert.equal(await restored.evaluate(() => window.fervoBack()), false);
});

test('reload restores native history and browser Back', async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.reload();
  await focused(page, 'detail-play');
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  await focused(page, 'card-movies-pesok');
  await page.keyboard.press('Escape');
  await focused(page, 'home-watch');
});

test('reload after Back preserves browser Forward and history length', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  const length = await page.evaluate(() => history.length);
  await page.reload();
  await page.locator('.screen-catalog').waitFor();
  await page.goForward();
  await page.locator('#detail-back').waitFor();
  assert.equal(await page.locator('#detail-favorite').getAttribute('data-id'), 'neon');
  assert.equal(await page.evaluate(() => history.length), length);
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  await page.goForward();
  await page.locator('#detail-back').waitFor();
});

test('reload keeps the current tab route despite another tab changing localStorage', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  const other = await page.context().newPage();
  const errors = [];
  other.on('pageerror', error => errors.push(error.name));
  t.after(() => assert.deepEqual(errors, [], 'no second-tab errors'));
  await other.clock.setFixedTime(new Date('2026-12-12T09:00:00Z'));
  await other.goto('http://fervo.test/index.html?mode=mobile');
  await other.locator('#nav-settings').tap();
  await other.locator('.settings-grid').waitFor();
  await page.reload();
  await page.locator('#detail-back').waitFor();
  assert.equal(await page.locator('#detail-favorite').getAttribute('data-id'), 'neon');
  assert.equal(await other.locator('.settings-grid').isVisible(), true);
});

test('saving twenty routes bounds catalog lookups in a long session', async t => {
  const page = await site(t, 'mobile');
  const result = await page.evaluate(() => {
    for (let i = 0; i < 25; i++) {
      document.getElementById('nav-movies').click();
      document.getElementById('card-movies-neon').click();
    }
    const item = window.FervoData.item;
    let lookups = 0;
    window.FervoData.item = function () { lookups++; return item.apply(this, arguments); };
    document.getElementById('nav-settings').click();
    return { lookups, saved: JSON.parse(localStorage.getItem('fervo-tv.navigation')) };
  });
  assert.equal(result.saved.routes.length, 20);
  assert.ok(result.lookups <= 20, 'bounded lookups: ' + result.lookups);
  t.diagnostic('Catalog lookups for the final transition: ' + result.lookups);
});

test('switching playlist → demo → playlist keeps both mode routes isolated', async t => {
  const navigation = JSON.stringify({ v: 1, mode: 'demo', at: Date.parse('2026-12-12T09:00:00Z'),
    routes: [{ screen: 'home' }, { screen: 'movies' }, { screen: 'movie', id: 'neon' }] });
  const page = await site(t, 'mobile', {}, { navigation, connected: true });
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-sources').tap();
  const playlist = await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.playlist.navigation')));
  await page.locator('#open-demo').tap();
  await page.locator('#detail-back').waitFor();
  assert.equal(await page.locator('#detail-favorite').getAttribute('data-id'), 'neon');
  const saved = await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.navigation')));
  assert.equal(saved.mode, 'demo');
  assert.deepEqual(saved.routes.at(-1), { screen: 'movie', id: 'neon' });
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-sources').tap();
  const demo = await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.navigation')));
  await page.locator('#open-classic').tap();
  await page.locator('#open-demo').waitFor();
  assert.equal(await page.evaluate(() => window.FervoData.connected), true);
  assert.equal(await page.evaluate(() => history.state.navigation.mode), 'playlist');
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.playlist.navigation'))), playlist);
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.navigation'))), demo);
});

test('popstate rejects a history snapshot from another catalog mode', async t => {
  const page = await site(t, 'mobile');
  await page.evaluate(() => history.pushState({ fervo: 'foreign-mode', index: 1,
    navigation: { v: 1, mode: 'playlist', at: Date.now(), routes: [{ screen: 'settings' }] } }, ''));
  await page.locator('#nav-movies').tap();
  await page.goBack();
  await page.locator('.screen-home').waitFor();
  assert.equal(await page.evaluate(() => history.state.navigation.mode), 'demo');
});

test('Back after reloading a player skips its discarded layer entry', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.locator('#detail-play').tap();
  await page.locator('#player-toggle').waitFor();
  await page.reload();
  await page.locator('#detail-back').waitFor();
  assert.equal(await page.locator('#player').isHidden(), true);
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  await page.goForward();
  await page.locator('#detail-back').waitFor();
  assert.equal(await page.locator('#detail-favorite').getAttribute('data-id'), 'neon');
});

test('Back to an expired native entry shows Home and repairs that entry', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.clock.setFixedTime(new Date('2026-12-13T09:00:00.001Z'));
  await page.locator('#nav-settings').tap();
  await page.reload();
  await page.locator('.settings-grid').waitFor();
  await page.goBack();
  await page.locator('.screen-home').waitFor();
  assert.deepEqual(await page.evaluate(() => history.state.navigation.routes), [{ screen: 'home' }]);
});

test('pruned earliest duplicate does not block later screen Back', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  const boundary = await page.evaluate(() => {
    const state = history.state;
    for (let i = 1; i <= 80; i++) history.pushState({ ...state, index: state.index + i }, '');
    return { length: history.length, firstIndex: history.state.index - history.length + 1 };
  });
  assert.ok(boundary.firstIndex > 0, 'Chromium actually pruned the original root');
  await page.reload();
  await page.locator('#detail-back').waitFor();
  await page.evaluate(length => history.go(1 - length), boundary.length);
  await page.waitForFunction(index => history.state.index === index, boundary.firstIndex);
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-interface').tap();
  await page.locator('#settings-home').tap();
  await page.locator('.settings-grid').waitFor();
  t.diagnostic('Pruned history length: ' + boundary.length + '; earliest index: ' + boundary.firstIndex);
});

test('Forward skips the restored player duplicate before Settings', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.locator('#detail-play').tap();
  await page.locator('#player-toggle').waitFor();
  await page.reload();
  await page.locator('#detail-back').waitFor();
  await page.locator('#nav-settings').tap();
  await page.goBack();
  await page.locator('#detail-back').waitFor();
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  await page.goForward();
  await page.locator('#detail-back').waitFor();
  await page.goForward();
  await page.locator('.settings-grid').waitFor();
});

test('live search survives a day in Settings without reloading the document', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-search').tap();
  const query = 'Последний трамвай';
  await page.locator('#search-input').fill(query);
  await page.locator('#nav-settings').tap();
  await page.clock.setFixedTime(new Date('2026-12-13T09:00:00.001Z'));
  await page.goBack();
  await page.locator('#search-input').waitFor();
  assert.equal(await page.locator('#search-input').inputValue(), query);
  assert.equal(await page.evaluate(value => JSON.stringify(history.state).includes(value), query), false);
});

test('editing restored channel search keeps its entry on browser Forward', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-search').tap();
  await page.locator('#search-input').fill('Грань света');
  await page.locator('#result-channels-gran').tap();
  await page.locator('#player-toggle').waitFor();
  await page.reload();
  await page.locator('#search-input').waitFor();
  await page.locator('#search-input').fill('Кадр 24');
  await page.goBack();
  await page.locator('.screen-home').waitFor();
  await page.goForward();
  await page.locator('#search-input').waitFor();
  await page.goForward();
  await page.waitForFunction(() => document.getElementById('search-input')?.value === 'Кадр 24');
  await page.locator('#result-channels-kadr').waitFor();
  assert.equal(await page.evaluate(() => JSON.stringify(history.state).includes('Кадр 24')), false);
});

test('Back crosses an expired-history reset without reversing direction', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  const original = await page.evaluate(() => history.state.fervo);
  await page.clock.setFixedTime(new Date('2026-12-13T09:00:00.001Z'));
  await page.reload();
  await page.locator('.screen-home').waitFor();
  await page.goBack();
  await page.waitForFunction(value => history.state.fervo === value && history.state.index === 1, original);
  await page.reload();
  await page.locator('.screen-home').waitFor();
  await page.goForward();
  await page.waitForFunction(value => history.state.fervo !== value, original);
  await page.goBack();
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))));
  assert.deepEqual(await page.evaluate(() => ({ fervo: history.state.fervo, index: history.state.index })),
    { fervo: original, index: 1 });
  await page.goBack();
  await page.waitForFunction(value => history.state.fervo === value && history.state.index === 0, original);
});

test('Back skips the current edited frame shared by restored entries', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-search').tap();
  await page.locator('#search-input').fill('Грань света');
  await page.locator('#result-channels-gran').tap();
  await page.locator('#player-toggle').waitFor();
  await page.reload();
  await page.locator('#search-input').waitFor();
  await page.goBack();
  await page.locator('.screen-home').waitFor();
  await page.goForward();
  await page.locator('#search-input').waitFor();
  await page.goForward();
  await page.locator('#search-input').fill('Кадр 24');
  await page.locator('#result-channels-kadr').waitFor();
  await page.goBack();
  await page.locator('.screen-home').waitFor();
});

test('Back after reloading the Home player keeps later navigation usable', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#home-watch').tap();
  await page.locator('#player-toggle').waitFor();
  await page.reload();
  await page.locator('.screen-home').waitFor();
  await page.goBack();
  await page.waitForFunction(() => history.state.index === 0);
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.locator('#detail-back').tap();
  await page.locator('.screen-catalog').waitFor();
});

test('visited search retains its live query, focus and scroll across older entries after reload', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  await page.reload();
  await page.locator('.screen-catalog').waitFor();
  await page.locator('#nav-search').tap();
  const query = 'и';
  await page.locator('#search-input').fill(query);
  const target = page.locator('#results .result-open').last();
  await target.evaluate(node => {
    node.scrollIntoView({ block: 'center' });
    node.focus({ preventScroll: true });
  });
  const focusId = await target.getAttribute('id');
  const beforeScroll = await scroll(page);
  assert.ok(beforeScroll > 0);
  await page.goBack();
  await page.locator('.screen-catalog').waitFor();
  await page.goBack();
  await page.locator('.screen-home').waitFor();
  await page.goForward();
  await page.locator('.screen-catalog').waitFor();
  await page.goForward();
  await page.locator('#search-input').waitFor();
  assert.equal(await page.locator('#search-input').inputValue(), query);
  await focused(page, focusId);
  assert.equal(await scroll(page), beforeScroll);
  assert.equal(await page.evaluate(value => JSON.stringify(history.state).includes(value), query), false);
});

test('corrupt, expired, unknown and missing-content routes reset safely', async t => {
  const valid = { v: 1, mode: 'demo', at: Date.parse('2026-12-12T09:00:00Z'), routes: [{ screen: 'home' }, { screen: 'movies' }] };
  for (const navigation of ['{', 'null', '[]', JSON.stringify({ ...valid, v: 0 }),
    JSON.stringify({ ...valid, at: valid.at - 86400001 }),
    JSON.stringify({ ...valid, at: valid.at + 1 }),
    JSON.stringify({ ...valid, routes: [{ screen: 'unknown' }] }),
    JSON.stringify({ ...valid, routes: [{ screen: 'movie', id: 'removed' }] }),
    JSON.stringify({ ...valid, routes: [{ screen: 'settings', settingsTab: 'unknown' }] }),
    JSON.stringify({ ...valid, routes: Array(21).fill({ screen: 'home' }) })]) {
    const page = await site(t, 'mobile', {}, { navigation });
    await page.locator('.screen-home').waitFor();
    assert.equal(await page.evaluate(() => window.fervoBack()), false);
    const saved = await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.navigation')));
    assert.deepEqual(saved.routes, [{ screen: 'home' }]);
    await page.context().close();
  }
});

test('unavailable storage preserves current navigation and Back', async t => {
  const page = await site(t, 'mobile', {}, { blockStorage: true });
  await page.locator('#nav-movies').tap();
  await page.locator('#card-movies-neon').tap();
  await page.locator('#detail-back').tap();
  await page.locator('.screen-catalog').waitFor();
});

test('guide route resets safely after its channel catalog becomes empty', async t => {
  const navigation = JSON.stringify({ v: 1, mode: 'demo', at: Date.parse('2026-12-12T09:00:00Z'),
    routes: [{ screen: 'home' }, { screen: 'guide' }] });
  const page = await site(t, 'mobile', {}, { navigation, emptyChannels: true });
  await page.locator('.screen-home').waitFor();
  assert.equal(await page.evaluate(() => window.fervoBack()), false);
});

test('saved routes exclude search, playlist credentials and modal layers', async t => {
  const page = await site(t, 'mobile');
  const secret = 'https://private-user:private-password@provider.test/list?token=private-token';
  await page.locator('#nav-search').tap();
  await page.locator('#search-input').fill(secret);
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-sources').tap();
  await page.locator('#setting-source-m3u').tap();
  await page.locator('input[data-field="url"]').fill(secret);
  await page.locator('#nav-movies').tap();
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-interface').tap();
  await page.locator('#setting-theme').tap();
  const saved = await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.navigation')));
  assert.deepEqual(await page.evaluate(() => history.state.navigation), saved);
  assert.ok(saved.routes.length <= 20);
  assert.equal(JSON.stringify(saved).includes('private-'), false);
  assert.deepEqual(saved.routes.at(-1), { screen: 'settings', settingsTab: 'interface' });
  assert.ok(saved.routes.every(route => Object.keys(route).every(key => ['screen', 'id', 'settingsTab'].includes(key))));
});

test('focus visibility rejects clipping inside vertical and horizontal scrollers', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  for (const [id, axis] of [['card-movies-pisma', 'vertical'], ['genre-filter-3', 'horizontal']]) {
    const target = page.locator('#' + id);
    await target.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
    assert.ok(await target.evaluate((node, direction) => {
      node.focus({ preventScroll: true });
      const container = node.closest('[data-scroll]');
      const bounds = container.getBoundingClientRect();
      const before = node.getBoundingClientRect();
      if (direction === 'vertical') container.scrollTop += before.bottom - bounds.bottom - 10;
      else container.scrollLeft += before.right - bounds.right - 10;
      const r = node.getBoundingClientRect();
      return r.left >= 0 && r.top >= 0 && r.right <= innerWidth && r.bottom <= innerHeight &&
        (direction === 'vertical' ? r.bottom > bounds.bottom : r.right > bounds.right);
    }, axis), 'target is inside viewport but clipped by its scroller');
    await assert.rejects(() => focused(page, id), { code: 'ERR_ASSERTION' });
    await target.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
    await focused(page, id);
  }
});

test('touch: menu → scrolled movie card → Back restores focus and scroll', async t => {
  const page = await site(t, 'mobile');
  await page.locator('#nav-movies').tap();
  const card = page.locator('#card-movies-pisma');
  await card.evaluate(node => node.scrollIntoView({ block: 'center', inline: 'center' }));
  const beforeScroll = await scroll(page);
  assert.ok(beforeScroll > 0, 'exercise a scrolled catalog');
  await card.tap();
  await page.locator('#detail-back').tap();
  await focused(page, 'card-movies-pisma');
  assert.equal(await scroll(page), beforeScroll);
});

test('D-pad: rail → movies → card → Escape, host Back and browser history', async t => {
  const page = await site(t, 'tv');
  await focused(page, 'home-watch');
  for (const key of ['ArrowLeft', 'ArrowDown', 'ArrowDown', 'ArrowDown']) await page.keyboard.press(key);
  await focused(page, 'nav-movies');
  await page.keyboard.press('Enter');
  await focused(page, 'card-movies-pesok');
  await page.keyboard.press('ArrowRight');
  await focused(page, 'card-movies-neon');
  const beforeScroll = await scroll(page);
  for (const back of ['Escape', 'host', 'browser', 461, 10009]) {
    await page.keyboard.press('Enter');
    await focused(page, 'detail-play');
    if (back === 'host') assert.equal(await page.evaluate(() => window.fervoBack()), true);
    else if (back === 'browser') await page.goBack();
    else if (typeof back === 'number') await page.evaluate(keyCode => {
      document.dispatchEvent(new KeyboardEvent('keydown', { keyCode, bubbles: true, cancelable: true }));
    }, back);
    else await page.keyboard.press(back);
    await focused(page, 'card-movies-neon');
    assert.equal(await scroll(page), beforeScroll);
  }
  await page.keyboard.press('ArrowLeft');
  await page.keyboard.press('ArrowLeft');
  await focused(page, 'nav-movies');
  await page.keyboard.press('Escape');
  assert.ok(await page.locator('.screen-catalog').isVisible(), 'Back closes rail before leaving page');
  await focused(page, 'card-movies-pesok');
});

test('dialog: D-pad stays in overlay, Back restores initiating control', async t => {
  const page = await site(t, 'tv');
  await page.locator('#nav-settings').tap();
  await page.locator('#settings-tab-interface').tap();
  await page.locator('#setting-theme').tap();
  await focused(page, 'theme-graphite');
  await page.keyboard.press('ArrowDown');
  await focused(page, 'theme-fjord');
  await page.keyboard.press('Escape');
  await focused(page, 'setting-theme');
  assert.equal(await page.locator('#overlay').isHidden(), true);
});

test('mobile: remove favorite directly in list keeps remaining film focused', async t => {
  const page = await site(t, 'mobile', { 'movies:pesok': true, 'movies:neon': true });
  await page.locator('#nav-favorites').tap();
  const remove = page.locator('#result-favorite-movies-neon');
  await remove.tap();
  await page.locator('#result-movies-neon').waitFor({ state: 'detached' });
  await focused(page, 'result-movies-pesok');
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.favorites'))),
    { 'movies:pesok': true });
});

for (const mode of ['mobile', 'tv']) {
  test(mode + ': remove selected favorite and final entry, keep usable focus', async t => {
    const page = await site(t, mode, { 'movies:pesok': true, 'movies:neon': true });
    await page.locator('#nav-favorites').tap();
    const remove = page.locator('#result-favorite-movies-neon');
    if (mode === 'mobile') {
      await page.locator('#result-movies-neon').tap();
      await page.locator('#detail-favorite').tap();
      await page.locator('#detail-back').tap();
    }
    else { await remove.focus(); await page.keyboard.press('Enter'); }
    await page.locator('#result-movies-neon').waitFor({ state: 'detached' });
    await focused(page, 'result-movies-pesok');
    if (mode === 'mobile') {
      const bounds = await page.locator('#result-movies-pesok').boundingBox();
      await page.touchscreen.tap(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
      await page.waitForFunction(() => document.getElementById('detail-favorite')?.getAttribute('data-id') === 'pesok');
      await page.locator('#detail-back').tap();
      await focused(page, 'result-movies-pesok');
    }
    const last = page.locator('#result-favorite-movies-pesok');
    if (mode === 'mobile') await last.tap();
    else { await last.focus(); await page.keyboard.press('Enter'); }
    await page.locator('#result-movies-pesok').waitFor({ state: 'detached' });
    await focused(page, 'nav-favorites');
    assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('fervo-tv.favorites'))), {});
  });

  test(mode + ': Back after removing the initiating favorite has a visible fallback', async t => {
    const favorites = {};
    for (const id of ['gran', 'kadr', 'radius', 'ritm', 'meri', 'orbita', 'polunoch', 'tikho']) favorites['channels:' + id] = true;
    for (const id of ['pesok', 'neon', 'bereg', 'pisma']) favorites['movies:' + id] = true;
    const page = await site(t, mode, favorites);
    await page.locator('#nav-favorites').tap();
    await page.locator('#result-movies-pisma').tap();
    await page.locator('#detail-favorite').tap();
    await page.waitForFunction(() => document.getElementById('detail-favorite').getAttribute('aria-pressed') === 'false');
    await page.locator('#detail-back').tap();
    await page.locator('.screen-results').waitFor();
    await focused(page, 'result-channels-gran');
    assert.equal(await page.locator('#result-movies-pisma').count(), 0);
  });
}
