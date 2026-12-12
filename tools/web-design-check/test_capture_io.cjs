#!/usr/bin/env node
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn } = require('node:child_process');

const [original, output] = process.argv.slice(2);
assert(original && output, 'Usage: test_capture_io.cjs ORIGINAL NEW_OUTPUT_DIRECTORY [--paths-only]');
const capture = path.join(__dirname, 'capture.cjs');
const temporary = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-capture-io-'));

function run(args) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, args);
    let stdout = '', stderr = '';
    const timer = setTimeout(() => child.kill('SIGTERM'), 120000);
    child.stdout.on('data', data => { stdout += data; });
    child.stderr.on('data', data => { stderr += data; });
    child.on('error', error => { clearTimeout(timer); reject(error); });
    child.on('close', (code, signal) => {
      clearTimeout(timer);
      if (signal) reject(new Error('Capture must finish within its time budget'));
      else resolve({ code, stdout, stderr });
    });
  });
}

function readReport(out) {
  const report = JSON.parse(fs.readFileSync(path.join(out, 'visual.json'), 'utf8'));
  assert.deepEqual(report.cases.map(c => c.viewport), ['360x800', '844x390', '1280x720', '1920x1080']);
  return report;
}

async function main() {
  try {
    const shared = path.resolve(output, 'concurrent') + path.sep + '.';
    const attempts = await Promise.all([run([capture, original, original, shared]),
      run([capture, original, original, shared])]);
    assert.deepEqual(attempts.map(r => r.code).sort(), [0, 2]);
    assert.equal(attempts.find(r => r.code === 2).stderr.trim(), 'OUTPUT_EXISTS');
    const positive = readReport(shared);
    assert.equal(positive.status, 'equal');
    assert.equal(positive.selfComparison, true);
    for (const c of positive.cases) {
      assert.equal(c.reference.states.length, 5);
      assert.equal(c.target.states.length, 5);
      assert.deepEqual(c.reference.errors, []);
      assert.deepEqual(c.target.errors, []);
      assert.deepEqual(c.differences, []);
    }

    const empty = path.resolve(output, 'existing-empty');
    fs.mkdirSync(empty);
    const refused = await run([capture, original, original, empty]);
    assert.equal(refused.code, 2);
    assert.equal(refused.stderr.trim(), 'OUTPUT_EXISTS');
    assert.deepEqual(fs.readdirSync(empty), []);

    const parentFile = path.resolve(output, 'parent-file');
    fs.writeFileSync(parentFile, 'occupied');
    const blocked = await run([capture, original, original, path.join(parentFile, 'nested', 'result')]);
    assert.equal(blocked.code, 2);
    assert.equal(blocked.stderr.trim(), 'OUTPUT_CREATE_FAILED');
    assert.equal(fs.readFileSync(parentFile, 'utf8'), 'occupied');
    const summary = { status: 'passed', packageParity: 'not_checked', browser: positive.browser,
      concurrent: { outputSuffix: path.sep + '.', exitCodes: attempts.map(r => r.code).sort(), reportStatus: positive.status,
        cases: positive.cases.map(c => ({ viewport: c.viewport, states: c.reference.states.length, differences: c.differences })) },
      existingEmptyOutput: { exitCode: refused.code, error: refused.stderr.trim(), untouched: true },
      blockedParent: { exitCode: blocked.code, error: blocked.stderr.trim(), filePreserved: true }
    };
    if (process.argv.includes('--paths-only')) {
      console.log(JSON.stringify(summary, null, 2));
      return;
    }

    const preload = path.join(temporary, 'write-fault.cjs');
    fs.writeFileSync(preload, `const fs = require('node:fs/promises');
      const path = require('node:path');
      const write = fs.writeFile;
      fs.writeFile = async (file, ...args) => {
        if (String(file).endsWith(path.sep + 'packaged' + path.sep + 'home.png')) {
          throw Object.assign(new Error('Synthetic I/O failure'), { code: 'EIO' });
        }
        return write(file, ...args);
      };`);
    const ioOut = path.resolve(output, 'write-failure');
    const failed = await run(['--require', preload, capture, original, original, ioOut]);
    assert.equal(failed.code, 2);
    const io = readReport(ioOut);
    assert.equal(io.status, 'not_checked');
    assert.equal(io.selfComparison, true);
    for (const c of io.cases) {
      assert.deepEqual(c.reference.errors, []);
      assert(c.target.errors.some(error => error.code === 'ARTIFACT_WRITE_FAILED' && error.state === 'home'));
    }
    summary.writeFailure = { exitCode: failed.code, reportStatus: io.status,
      cases: io.cases.map(c => ({ viewport: c.viewport, targetErrors: c.target.errors })) };
    console.log(JSON.stringify(summary, null, 2));
  } finally {
    fs.rmSync(temporary, { recursive: true, force: true });
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
