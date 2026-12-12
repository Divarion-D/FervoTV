#!/usr/bin/env node
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn } = require('node:child_process');
const { isUtf8 } = require('node:buffer');

const [original, outputArgument] = process.argv.slice(2);
let output = outputArgument;
assert(original && output, 'Usage: test_capture_io.cjs ORIGINAL NEW_OUTPUT_DIRECTORY [--paths-only|--create-parent-only]');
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
  // The JS realpathSync implementation collapses .. before following symbolic links.
  const report = JSON.parse(fs.readFileSync(path.join(fs.realpathSync.native(out), 'visual.json'), 'utf8'));
  assert.deepEqual(report.cases.map(c => c.viewport), ['360x800', '844x390', '1280x720', '1920x1080']);
  return report;
}

async function main() {
  try {
    fs.mkdirSync(output, { recursive: true });
    const physical = fs.realpathSync.native(output, { encoding: 'buffer' });
    assert(isUtf8(physical), 'Test output path must be valid UTF-8');
    output = physical.toString('utf8');
    const parentFile = path.resolve(output, 'parent-file');
    fs.writeFileSync(parentFile, 'occupied', { flag: 'wx' });
    if (process.argv.includes('--create-parent-only')) return;

    const childOutput = path.join(temporary, 'child-output');
    const childCreated = await run([__filename, original, childOutput, '--create-parent-only']);
    assert.equal(childCreated.code, 0);
    assert.equal(fs.readFileSync(path.join(childOutput, 'parent-file'), 'utf8'), 'occupied');
    assert.deepEqual(fs.readdirSync(childOutput), ['parent-file']);

    const reused = path.join(temporary, 'reused-output');
    fs.mkdirSync(reused);
    const protectedFile = path.join(reused, 'parent-file');
    fs.writeFileSync(protectedFile, 'USER_DATA_SENTINEL', { flag: 'wx' });
    const replay = await run([__filename, original, reused, '--create-parent-only']);
    assert.equal(replay.code, 1);
    assert.equal(fs.readFileSync(protectedFile, 'utf8'), 'USER_DATA_SENTINEL');

    const invalidDirectory = Buffer.concat([Buffer.from(temporary + path.sep), Buffer.from([0xff])]);
    fs.mkdirSync(invalidDirectory);
    const invalidResult = Buffer.concat([invalidDirectory, Buffer.from(path.sep + 'result')]);
    const utf8Neighbor = path.join(temporary, '\ufffd', 'result');
    fs.mkdirSync(utf8Neighbor, { recursive: true });
    const neighborReport = path.join(utf8Neighbor, 'visual.json');
    fs.writeFileSync(neighborReport, 'USER_REPORT_SENTINEL', { flag: 'wx' });
    const byteLink = path.join(temporary, 'byte-link');
    fs.symlinkSync(invalidDirectory, byteLink, 'dir');
    const invalid = await run([capture, original, original, byteLink + path.sep + 'result']);
    assert.equal(invalid.code, 2);
    assert.equal(invalid.stderr.trim(), 'OUTPUT_CREATE_FAILED');
    assert.equal(fs.readFileSync(neighborReport, 'utf8'), 'USER_REPORT_SENTINEL');
    assert.deepEqual(fs.readdirSync(invalidResult), []);
    fs.rmdirSync(invalidResult);
    fs.rmdirSync(invalidDirectory);

    const sub = path.resolve(output, 'sub');
    fs.mkdirSync(sub);
    const link = path.join(temporary, 'link');
    fs.symlinkSync(sub, link, 'dir');
    const existing = path.resolve(output, 'existing-target');
    fs.mkdirSync(existing);
    const marker = path.join(existing, 'sentinel');
    fs.writeFileSync(marker, 'KEEP', { flag: 'wx' });
    const collision = await run([capture, original, original, link + path.sep + '..' + path.sep + 'existing-target']);
    assert.equal(collision.code, 2);
    assert.equal(collision.stderr.trim(), 'OUTPUT_EXISTS');
    assert.equal(fs.existsSync(path.join(temporary, 'existing-target')), false);
    assert.equal(fs.readFileSync(marker, 'utf8'), 'KEEP');

    const shared = link + path.sep + '..' + path.sep + 'concurrent' + path.sep + '.';
    const attempts = await Promise.all([run([capture, original, original, shared]),
      run([capture, original, original, shared])]);
    assert.deepEqual(attempts.map(r => r.code).sort(), [0, 2]);
    assert.equal(attempts.find(r => r.code === 2).stderr.trim(), 'OUTPUT_EXISTS');
    const positive = readReport(shared);
    assert.equal(positive.status, 'equal');
    assert.equal(positive.selfComparison, true);
    assert.equal(fs.realpathSync.native(shared), path.resolve(output, 'concurrent'));
    assert.equal(fs.existsSync(path.join(temporary, 'concurrent')), false);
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

    const blocked = await run([capture, original, original, path.join(parentFile, 'nested', 'result')]);
    assert.equal(blocked.code, 2);
    assert.equal(blocked.stderr.trim(), 'OUTPUT_CREATE_FAILED');
    assert.equal(fs.readFileSync(parentFile, 'utf8'), 'occupied');
    const summary = { status: 'passed', packageParity: 'not_checked', browser: positive.browser,
      concurrent: { outputSuffix: path.sep + '.', exitCodes: attempts.map(r => r.code).sort(), reportStatus: positive.status,
        cases: positive.cases.map(c => ({ viewport: c.viewport, states: c.reference.states.length, differences: c.differences })) },
      existingEmptyOutput: { exitCode: refused.code, error: refused.stderr.trim(), untouched: true },
      blockedParent: { exitCode: blocked.code, error: blocked.stderr.trim(), filePreserved: true },
      reusedHarnessOutput: { exitCode: replay.code, filePreserved: true },
      boundedChildMode: { freshExitCode: childCreated.code, existingExitCode: replay.code, onlyParentFileCreated: true },
      invalidUtf8Output: { exitCode: invalid.code, error: invalid.stderr.trim(), neighborReportPreserved: true,
        reservedDirectoryEmpty: true },
      symbolicParent: { existingExitCode: collision.code, error: collision.stderr.trim(),
        existingFilePreserved: true, newOutputInPhysicalParent: true, noLexicalOutputCreated: true }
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
