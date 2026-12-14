'use strict';

const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { createHash } = require('node:crypto');
const { execFileSync } = require('node:child_process');
const assert = require('node:assert/strict');
const acorn = require('acorn');
const css = require('css-tree');
const platform = path.resolve(__dirname, '..');
const repo = path.resolve(platform, '../..');
const output = path.join(platform, 'build');
const stage = path.join(output, 'app');
const shared = path.join(repo, 'web-ui');
const locales = require('../../../tools/build-web-locales.cjs');
const allowlist = require('./resources.json');
const hash = body => createHash('sha256').update(body).digest('hex');

function files(dir, prefix = '') {
  return fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name)).flatMap(entry => {
    assert.ok(!entry.isSymbolicLink(), 'No symlinks in packaged resources');
    const name = prefix + entry.name;
    return entry.isDirectory() ? files(path.join(dir, entry.name), name + '/') : [name];
  });
}
function resource(root, name) {
  const file = path.join(root, name);
  assert.ok(!path.isAbsolute(name) && file.startsWith(root + path.sep), 'Resource outside app root: ' + name);
  assert.equal(fs.realpathSync(file), file, 'Packaged resources must not use symlinks: ' + name);
  return fs.readFileSync(file);
}
function write(name, body) {
  fs.mkdirSync(path.dirname(path.join(stage, name)), { recursive: true });
  fs.writeFileSync(path.join(stage, name), body);
}
function compatibility(dir) {
  const result = { baseline: 'webOS TV 3.x / Chromium 38 (PoC, hardware unverified)',
    javascript: [], css: [], runtime: 'not verified on Chromium 38 or physical webOS' };
  for (const name of files(dir)) {
    const body = fs.readFileSync(path.join(dir, name));
    if (/\.js$/.test(name)) {
      acorn.parse(body.toString(), { ecmaVersion: 5, sourceType: 'script' });
      result.javascript.push({ file: name, bytes: body.length, es5: 'PASS' });
    }
    if (/\.css$/.test(name)) {
      const ast = css.parse(body.toString(), { positions: true, onParseError: error => { throw error; } });
      const fallbacks = [];
      css.walk(ast, { visit: 'Block', enter(block) {
        const literals = new Set();
        block.children.forEach(node => {
          if (node.type !== 'Declaration' || node.property.startsWith('--')) return;
          const value = css.generate(node.value);
          if (/\b(?:var|clamp)\(/.test(value)) {
            fallbacks.push({ property: node.property, line: node.loc.start.line,
              literalBefore: literals.has(node.property) });
          } else literals.add(node.property);
        });
      } });
      result.css.push({ file: name, bytes: body.length, syntax: 'PASS', fallbacks,
        note: 'Static fallback inventory; no claim of layout/runtime acceptance on Chromium 38' });
    }
  }
  return result;
}

fs.rmSync(output, { recursive: true, force: true });
fs.mkdirSync(stage, { recursive: true });
const resources = [];
const entryScripts = [];
const entry = resource(shared, 'index.html').toString().replace(/<!--[\s\S]*?-->/g, '');
// shortcut: entry script src attributes are quoted; use an HTML parser if complex markup is introduced.
for (const tag of entry.matchAll(/<script\b[^>]*>/gi)) {
  if (!/\ssrc\s*=/i.test(tag[0])) continue;
  const match = /\ssrc\s*=\s*(["'])(.*?)\1/i.exec(tag[0]);
  assert.ok(match, 'Entry script src must be quoted');
  const name = match[2].split(/[?#]/)[0];
  assert.ok(/^(?:\.\/)?[\w./-]+\.js$/.test(name), 'Entry scripts must be local JavaScript: ' + name);
  entryScripts.push(path.normalize(name));
}
const sharedFiles = [...new Set(allowlist.shared.concat(entryScripts))];
for (const name of sharedFiles) {
  const original = resource(shared, name);
  let body = name === 'locales.js' ? Buffer.from(locales.bundle(shared)) : original;
  if (name === 'index.html') {
    const anchor = '  <script src="startup.js"></script>';
    assert.equal(original.toString().split(anchor).length, 2, 'Shared entry insertion point changed');
    body = Buffer.from(original.toString().replace(anchor,
      '  <script src="webos/adapter.js"></script>\n  <script src="webos/bootstrap.js"></script>\n' +
      allowlist.data.map(name => '  <script src="webos/data/' + name + '"></script>\n').join('') + anchor));
  }
  write(name, body);
  resources.push({ file: name, sourceSha256: hash(original), packagedSha256: hash(body),
    change: name === 'index.html' ? 'insert webOS hooks before unchanged startup' : name === 'locales.js' ? 'generated from locale JSON' : 'byte-identical' });
}
for (const name of allowlist.app) {
  write(name === 'bootstrap.js' ? 'webos/bootstrap.js' : name, resource(path.join(platform, 'app'), name));
}
write('webos/adapter.js', resource(platform, 'player/adapter.js'));
for (const name of allowlist.data) write('webos/data/' + name, resource(path.join(platform, 'data'), name));
write('LICENSE', resource(repo, 'LICENSE'));
const expected = sharedFiles.concat(allowlist.app.map(name => name === 'bootstrap.js' ?
  'webos/bootstrap.js' : name), allowlist.data.map(name => 'webos/data/' + name), ['webos/adapter.js', 'LICENSE']);
assert.deepEqual(files(stage).sort(), expected.sort(), 'Only explicitly allowlisted runtime resources may be packaged');
const stagedCompatibility = compatibility(stage);
// APPDATA keeps CLI metadata local without changing the developer's home or devices.
const cli = path.join(__dirname, 'node_modules/.bin/ares-package');
const env = { ...process.env, APPDATA: path.join(output, 'cli-data') };
fs.mkdirSync(env.APPDATA, { recursive: true });
execFileSync(cli, ['--no-minify', stage, '-o', output], { env, stdio: 'inherit' });
const ipks = fs.readdirSync(output).filter(name => name.endsWith('.ipk'));
assert.equal(ipks.length, 1);
const ipk = path.join(output, ipks[0]);
const info = JSON.parse(fs.readFileSync(path.join(stage, 'appinfo.json')));
const extracted = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-webos-ipk-'));
let finalCompatibility;
try {
  const members = execFileSync('ar', ['t', ipk], { encoding: 'utf8' }).trim().split('\n');
  assert.ok(members.includes('data.tar.gz'));
  const data = execFileSync('ar', ['p', ipk, 'data.tar.gz'], { maxBuffer: 64 * 1024 * 1024 });
  const entries = execFileSync('tar', ['-tzf', '-'], { input: data, encoding: 'utf8' }).trim().split('\n');
  assert.ok(entries.every(name => !path.isAbsolute(name) && !name.split('/').includes('..')));
  execFileSync('tar', ['-xzf', '-', '-C', extracted], { input: data });
  const app = path.join(extracted, 'usr/palm/applications', info.id);
  assert.deepEqual(files(app), files(stage), 'IPK must contain exactly the staged app resources');
  for (const name of files(stage)) {
    assert.equal(hash(fs.readFileSync(path.join(app, name))), hash(fs.readFileSync(path.join(stage, name))), name);
  }
  finalCompatibility = compatibility(app);
  assert.deepEqual(finalCompatibility, stagedCompatibility);
} finally { fs.rmSync(extracted, { recursive: true, force: true }); }
const report = { app: info.id, version: info.version, cli: require('@webos-tools/cli/package.json').version,
  ipk: ipks[0], ipkSha256: hash(fs.readFileSync(ipk)), bytes: fs.statSync(ipk).size,
  contentVerification: 'PASS: every extracted app file matches staging, no missing/extra files',
  allowlistVerification: 'PASS: resources match tools/resources.json plus local entry scripts',
  entryScripts,
  resources, compatibility: finalCompatibility };
fs.writeFileSync(path.join(output, 'package-report.json'), JSON.stringify(report, null, 2) + '\n');
console.log('IPK verified:', ipk, report.bytes, 'bytes');
