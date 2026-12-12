#!/usr/bin/env node
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const original = process.argv[2];
assert(original, 'Usage: test_capture_modes.cjs ORIGINAL');
const temporary = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-modes-'));
const test = path.join(__dirname, 'test_capture_io.cjs');
try {
  const full = spawnSync(process.execPath, [test, original, '--create-parent-only', '--paths-only'],
    { cwd: temporary, encoding: 'utf8', timeout: 120000 });
  assert.equal(full.status, 0, full.stderr);
  const report = JSON.parse(full.stdout);
  assert.equal(report.status, 'passed');
  assert.equal(report.concurrent.cases.length, 4);
  assert.equal(Object.hasOwn(report, 'writeFailure'), false);
  assert.equal(report.boundedChildMode.onlyParentFileCreated, true);

  const bounded = spawnSync(process.execPath, [test, original, '--paths-only', '--create-parent-only'],
    { cwd: temporary, encoding: 'utf8', timeout: 10000 });
  assert.equal(bounded.status, 0);
  assert.equal(bounded.stdout, '');
  assert.deepEqual(fs.readdirSync(path.join(temporary, '--paths-only')), ['parent-file']);
  console.log(JSON.stringify({ status: 'passed', packageParity: 'not_checked',
    directoryModeCollision: { fullChecksExecuted: true, summaryPrinted: true },
    boundedDirectoryCollision: { exitCode: bounded.status, onlyParentFileCreated: true }, checks: report }, null, 2));
} finally {
  fs.rmSync(temporary, { recursive: true, force: true });
}
