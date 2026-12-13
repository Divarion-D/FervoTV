const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const vm = require('node:vm');
const {spawnSync} = require('node:child_process');
const script = path.join(__dirname, 'test_capture_modes.cjs');

test('invalid UTF-8 original cannot select its replacement-character neighbour', t => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-modes-utf8-'));
  t.after(() => fs.rmSync(root, {recursive: true, force: true}));
  const invalid = Buffer.concat([Buffer.from(root + '/'), Buffer.from([255])]);
  fs.mkdirSync(invalid);
  fs.mkdirSync(path.join(root, '\ufffd'));
  const link = path.join(root, 'original');
  fs.symlinkSync(invalid, link);
  const result = spawnSync(process.execPath, [script, link], {encoding: 'utf8', timeout: 5000});
  assert.equal(result.status, 1);
  assert.match(result.stderr, /Original path must be valid UTF-8/);
});

test('failed child retains original evidence without copying or deleting it', t => {
  let temporary, diagnostic = '';
  const localFs = {...fs, mkdtempSync(prefix) {
    temporary = fs.mkdtempSync(prefix);
    fs.writeFileSync(path.join(temporary, 'home.png'), 'synthetic image');
    return temporary;
  }, cpSync() { assert.fail('failure evidence must not depend on available disk space'); }};
  t.after(() => { if (temporary) fs.rmSync(temporary, {recursive: true, force: true}); });
  assert.throws(() => vm.runInNewContext(fs.readFileSync(script, 'utf8'), {
    require(name) {
      if (name === 'node:fs') return localFs;
      if (name === 'node:child_process') return {spawnSync: () => ({status: 1, stderr: 'synthetic failure'})};
      return require(name);
    }, process: {argv: ['node', script, __dirname]}, __dirname,
    console: {error(value) { diagnostic += value; }, log() {}}
  }));
  assert.match(diagnostic, /Failure evidence:/);
  assert.ok(diagnostic.includes(temporary));
  assert.equal(fs.readFileSync(path.join(temporary, 'home.png'), 'utf8'), 'synthetic image');
});
