#!/usr/bin/env node
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const originalArgument = process.argv[2];
assert(originalArgument, 'Usage: test_capture_modes.cjs ORIGINAL');
const original = fs.realpathSync.native(originalArgument);
const temporary = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-modes-'));
let defaultTemporary;
const test = path.join(__dirname, 'test_capture_io.cjs');

function childDiagnostics(result) {
  return JSON.stringify({ status: result.status, signal: result.signal, error: result.error?.message,
    stdout: result.stdout, stderr: result.stderr });
}

try {
  const full = spawnSync(process.execPath, [test, original, '--create-parent-only', '--paths-only'],
    { cwd: temporary, encoding: 'utf8', timeout: 120000 });
  assert.equal(full.status, 0, childDiagnostics(full));
  const report = JSON.parse(full.stdout);
  assert.equal(report.status, 'passed');
  assert.equal(report.concurrent.cases.length, 4);
  assert.equal(Object.hasOwn(report, 'writeFailure'), false);
  assert.equal(report.boundedChildMode.onlyParentFileCreated, true);

  const bounded = spawnSync(process.execPath, [test, original, '--paths-only', '--create-parent-only'],
    { cwd: temporary, encoding: 'utf8', timeout: 10000 });
  assert.equal(bounded.status, 0, childDiagnostics(bounded));
  assert.equal(bounded.stdout, '');
  assert.deepEqual(fs.readdirSync(path.join(temporary, '--paths-only')), ['parent-file']);

  defaultTemporary = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-modes-default-'));
  const defaultRun = spawnSync(process.execPath, [test, original, '--paths-only'],
    { cwd: defaultTemporary, encoding: 'utf8', timeout: 240000 });
  assert.equal(defaultRun.status, 0, childDiagnostics(defaultRun));
  const defaultReport = JSON.parse(defaultRun.stdout);
  assert.equal(defaultReport.status, 'passed');
  assert(defaultReport.writeFailure, 'Directory named --paths-only must not skip writeFailure');
  assert.equal(defaultReport.writeFailure.exitCode, 2);
  assert.equal(defaultReport.writeFailure.reportStatus, 'not_checked');
  assert.equal(defaultReport.writeFailure.cases.length, 4);
  for (const c of defaultReport.writeFailure.cases) {
    assert(c.targetErrors.some(error => error.code === 'ARTIFACT_WRITE_FAILED' && error.state === 'home'));
  }
  console.log(JSON.stringify({ status: 'passed', packageParity: 'not_checked',
    relativeOriginalResolved: !path.isAbsolute(originalArgument),
    directoryModeCollision: { fullChecksExecuted: true, summaryPrinted: true },
    boundedDirectoryCollision: { exitCode: bounded.status, onlyParentFileCreated: true }, checks: report,
    defaultDirectoryCollision: { writeFailureChecked: true, checks: defaultReport } }, null, 2));
} catch (error) {
  const failure = fs.mkdtempSync(path.join(os.tmpdir(), 'fervo-modes-failure-'));
  fs.writeFileSync(path.join(failure, 'error.log'), error.stack || String(error));
  console.error('Failure evidence: ' + failure);
  fs.cpSync(temporary, path.join(failure, 'paths-only'), { recursive: true });
  if (defaultTemporary) fs.cpSync(defaultTemporary, path.join(failure, 'default'), { recursive: true });
  throw error;
} finally {
  fs.rmSync(temporary, { recursive: true, force: true });
  if (defaultTemporary) fs.rmSync(defaultTemporary, { recursive: true, force: true });
}
