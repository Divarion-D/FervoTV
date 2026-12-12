#!/usr/bin/env node
'use strict';

const fs = require('node:fs/promises');
const path = require('node:path');
const { createHash } = require('node:crypto');
const { chromium } = require('playwright');

const sizes = [[360, 800], [844, 390], [1280, 720], [1920, 1080]];
const hash = value => createHash('sha256').update(value).digest('hex');
const fixedTime = '2026-12-12T09:00:00.000Z';
const mime = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript',
  '.svg': 'image/svg+xml', '.jpg': 'image/jpeg', '.woff': 'font/woff', '.mp4': 'video/mp4' };

async function capture(browser, root, out, width, height) {
  root = await fs.realpath(root);
  const context = await browser.newContext({ viewport: { width, height }, deviceScaleFactor: 1,
    locale: 'ru-RU', timezoneId: 'Europe/Moscow', colorScheme: 'dark', reducedMotion: 'reduce' });
  const errors = [];
  // Both roots use the same isolated origin, without a server or external requests.
  await context.route('**/*', async route => {
    try {
      const url = new URL(route.request().url());
      if (url.origin !== 'http://fervo.test') throw new Error('External request: ' + url.href);
      const file = await fs.realpath(path.join(root, decodeURIComponent(url.pathname)));
      if (!file.startsWith(root + path.sep)) throw new Error('Resource outside site: ' + url.pathname);
      await route.fulfill({ body: await fs.readFile(file), contentType: mime[path.extname(file)] || 'application/octet-stream' });
    } catch (error) {
      errors.push(error.message);
      await route.abort();
    }
  });
  try {
    const page = await context.newPage();
    page.setDefaultTimeout(10000);
    page.on('pageerror', error => errors.push(error.message));
    page.on('console', message => { if (message.type() === 'error') errors.push(message.text()); });
    await page.clock.setFixedTime(new Date(fixedTime));
    await page.goto('http://fervo.test/index.html');
    await page.locator('#nav-settings').waitFor();
    const states = [];
    async function save(name, expectedFocus) {
      await page.evaluate(async () => {
        await document.fonts.ready;
        await Promise.all(Array.from(document.images, image => image.decode().catch(() => {})));
        await Promise.all(document.getAnimations().filter(a => a.effect.getTiming().iterations !== Infinity)
          .map(a => a.finished.catch(() => {})));
      });
      const png = await page.screenshot({ animations: 'disabled' });
      const snapshot = await page.evaluate(() => {
        const visible = node => {
          const r = node.getBoundingClientRect();
          const s = getComputedStyle(node);
          return r.width > 0 && r.height > 0 && r.bottom > 0 && r.top < innerHeight &&
            r.right > 0 && r.left < innerWidth && s.visibility === 'visible' && s.display !== 'none';
        };
        const active = document.activeElement;
        const style = getComputedStyle(active);
        const r = active.getBoundingClientRect();
        const elements = Array.from(document.querySelectorAll('body *')).filter(visible);
        return {
          dom: document.documentElement.outerHTML,
          styles: elements.map(node => {
            const s = getComputedStyle(node);
            return [node.id || node.tagName + '.' + node.className,
              // Chromium can enumerate custom properties in a different order between contexts.
              Array.from(s).sort().map(key => [key, s.getPropertyValue(key)]), node.getBoundingClientRect().toJSON()];
          }),
          focus: { id: active.id, outline: style.outline, offset: style.outlineOffset,
            visible: visible(active) && r.left >= 0 && r.top >= 0 && r.right <= innerWidth && r.bottom <= innerHeight &&
              parseFloat(style.outlineWidth) >= 2 && style.outlineStyle !== 'none', rect: r.toJSON() },
          readability: {
            headings: Array.from(document.querySelectorAll('h1, h2')).filter(visible).map(n => n.textContent),
            fonts: Array.from(document.fonts, f => ({ family: f.family, weight: f.weight, status: f.status })),
            horizontalOverflow: document.documentElement.scrollWidth > innerWidth,
            brokenImages: Array.from(document.images).filter(n => !n.complete || !n.naturalWidth).map(n => n.getAttribute('src')),
            textSizes: [...new Set(elements.filter(n => n.textContent.trim() && n.children.length === 0)
              .map(n => getComputedStyle(n).fontSize))].sort()
          }
        };
      });
      if (expectedFocus && (snapshot.focus.id !== expectedFocus || !snapshot.focus.visible)) {
        errors.push(`${name}: expected visible focus on ${expectedFocus}, got ${snapshot.focus.id}`);
      }
      if (snapshot.readability.horizontalOverflow || snapshot.readability.brokenImages.length ||
          snapshot.readability.fonts.length !== 2 || snapshot.readability.fonts.some(f => f.status !== 'loaded')) {
        errors.push(name + ': overflow, broken images or fonts');
      }
      await fs.mkdir(out, { recursive: true });
      await fs.writeFile(path.join(out, name + '.png'), png);
      states.push({ name, domSha256: hash(snapshot.dom), stylesSha256: hash(JSON.stringify(snapshot.styles)),
        pngSha256: hash(png), focus: snapshot.focus, readability: snapshot.readability });
    }
    async function enter(id) {
      await page.locator('#' + id).focus();
      await page.keyboard.press('Enter');
    }
    await save('home');
    await enter('nav-settings');
    await page.locator('.settings-grid').waitFor();
    await save('settings');
    await enter('settings-tab-interface');
    await page.locator('#setting-theme').waitFor();
    await save('interface');
    await enter('setting-theme');
    await page.locator('#theme-graphite').waitFor();
    await save('theme', 'theme-graphite');
    await page.keyboard.press('Escape');
    await page.locator('#overlay').waitFor({ state: 'hidden' });
    await save('back', 'setting-theme');
    return { states, errors };
  } finally {
    await context.close();
  }
}

async function main() {
  const [original, packaged, output] = process.argv.slice(2);
  if (!original || !packaged || !output) throw new Error('Usage: capture.cjs ORIGINAL PACKAGED OUTPUT');
  const browser = await chromium.launch({ headless: true,
    ...(process.env.CHROMIUM_EXECUTABLE ? { executablePath: process.env.CHROMIUM_EXECUTABLE } : {}) });
  const report = { fixedTime, browser: browser.version(), original: path.resolve(original),
    packaged: path.resolve(packaged), cases: [] };
  try {
    const targetExists = await fs.stat(packaged).then(s => s.isDirectory(), () => false);
    report.selfComparison = targetExists && await fs.realpath(original) === await fs.realpath(packaged);
    for (const [width, height] of sizes) {
      const name = width + 'x' + height;
      const reference = await capture(browser, original, path.join(output, name, 'original'), width, height);
      const target = targetExists ? await capture(browser, packaged, path.join(output, name, 'packaged'), width, height) : null;
      const differences = [];
      if (target) {
        reference.states.forEach((state, index) => {
          for (const field of ['domSha256', 'stylesSha256', 'pngSha256', 'focus', 'readability']) {
            if (JSON.stringify(state[field]) !== JSON.stringify(target.states[index][field])) differences.push(state.name + ':' + field);
          }
        });
      }
      report.cases.push({ viewport: name, mode: width < 1000 ? 'mobile' : 'tv', reference, target, differences });
    }
    report.status = !targetExists ? 'not_checked' : report.cases.some(c => c.differences.length ||
      c.reference.errors.length || c.target.errors.length) ? 'different' : 'equal';
    await fs.mkdir(output, { recursive: true });
    await fs.writeFile(path.join(output, 'visual.json'), JSON.stringify(report, null, 2) + '\n');
    console.log(JSON.stringify({ status: report.status, selfComparison: report.selfComparison,
      cases: report.cases.map(c => ({ viewport: c.viewport, referenceErrors: c.reference.errors,
        targetErrors: c.target?.errors, differences: c.differences })) }, null, 2));
    process.exitCode = { equal: 0, different: 1, not_checked: 2 }[report.status];
  } finally {
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 2; });
