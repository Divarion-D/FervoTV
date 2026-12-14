"""Short Linux process checks; no Java, ADB or media encoders."""
import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import time
import unittest

RUNNER = Path(__file__).resolve().parents[1] / 'run-scoped-check.py'


class ScopedCheckTest(unittest.TestCase):
    def test_f79_profile_is_device_only_and_rejects_arbitrary_packages(self):
        for kind, profile in [('host', 'f79'), ('device', 'io.github.divarion_d.fervotv')]:
            with self.subTest(kind=kind, profile=profile):
                result = subprocess.run([sys.executable, str(RUNNER), '--kind', kind,
                                         '--deadline', '5', '--filter', 'fake', '--profile', profile,
                                         '--', sys.executable, '-c', 'pass'], cwd=self.cwd,
                                        capture_output=True, text=True, timeout=5)
                self.assertEqual(2, result.returncode, result.stdout + result.stderr)
                self.assertFalse((self.cwd / '.gradle').exists())

    def test_device_refuses_release_apk_before_installing_or_stopping_any_package(self):
        adb = self.cwd / 'adb'
        adb.write_text('#!/usr/bin/env python3\nimport sys\nfrom pathlib import Path\n'
                       f'with Path({str(self.cwd / "calls")!r}).open("a") as f: f.write(" ".join(sys.argv[1:])+"\\n")\n'
                       'if sys.argv[-1]=="get-state": print("device")\n')
        adb.chmod(0o700)
        aapt = self.cwd / 'sdk/build-tools/35.0.0/aapt'
        aapt.parent.mkdir(parents=True)
        aapt.write_text('#!/usr/bin/env python3\nprint("package: name=\'io.github.divarion_d.fervotv\' versionCode=\'6\'")\n')
        aapt.chmod(0o700)
        for path in ('uiTest/app-tv-uiTest.apk', 'androidTest/uiTest/app-tv-uiTest-androidTest.apk'):
            apk = self.cwd / 'platforms/android/build/outputs/apk' / path
            apk.parent.mkdir(parents=True, exist_ok=True)
            apk.write_bytes(b'wrong-profile-fixture')
        env = dict(os.environ, ADB=str(adb), ANDROID_HOME=str(self.cwd / 'sdk'), ANDROID_SERIAL='fake-f79-guard')
        result = subprocess.run([sys.executable, str(RUNNER), '--kind', 'device', '--deadline', '5',
                                 '--profile', 'f79', '--filter', 'app.iptvplayer.WebLiveUiTest#fake'],
                                cwd=self.cwd, env=env, capture_output=True, text=True, timeout=10)
        self.assertEqual(1, result.returncode, result.stdout + result.stderr)
        self.assertIn('unexpected APK package; refusing install', result.stdout)
        calls = (self.cwd / 'calls').read_text()
        self.assertNotIn('install', calls)
        self.assertNotIn('force-stop', calls)

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.cwd = Path(self.temp.name)
        self.runners = []

    def tearDown(self):
        for proc in self.runners:
            if proc.poll() is None:
                proc.terminate()
                proc.communicate(timeout=25)
        self.temp.cleanup()

    def start(self, source, deadline=5, cwd=None, kind='host'):
        proc = subprocess.Popen(
            [str(RUNNER), '--kind', kind, '--deadline', str(deadline), '--filter', 'fake',
             '--', sys.executable, '-c', source], cwd=cwd or self.cwd,
            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
        self.runners.append(proc)
        return proc

    def finish(self, proc, expected):
        output, _ = proc.communicate(timeout=30)
        self.assertEqual(expected, proc.returncode, output)
        records = [json.loads(line) for line in output.splitlines() if line.startswith('{"head":')]
        self.assertEqual(1, len(records), output)
        self.assertEqual([], records[0]['live_descendants'], output)
        self.assertEqual([], records[0]['cleanup_errors'], output)
        print('fake-result=' + json.dumps(records[0]), flush=True)
        return records[0]

    def ready(self, path):
        end = time.monotonic() + 5
        while not path.exists() and time.monotonic() < end:
            time.sleep(.02)
        self.assertTrue(path.exists(), str(path))

    def assert_gone(self, path):
        pid = int(path.read_text())
        self.assertFalse(Path(f'/proc/{pid}').exists(), f'owned descendant {pid} remains')

    def child_source(self, finish, detached=False, stubborn=False):
        child = ('import os,signal,time; '
                 + ('os.setsid(); ' if detached else '')
                 + ('signal.signal(signal.SIGTERM, signal.SIG_IGN); ' if stubborn else '')
                 + "open('child','w').write(str(os.getpid())); time.sleep(60)")
        return (f'import subprocess,sys,time; subprocess.Popen([sys.executable,"-c",{child!r}]); '
                "\nfrom pathlib import Path\nwhile not Path('child').exists(): time.sleep(.01)\n"
                + finish)

    def test_success_cleans_detached_child_and_preserves_foreign_process(self):
        foreign = subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(60)'])
        try:
            self.finish(self.start(self.child_source('sys.exit(0)', detached=True)), 0)
            self.assert_gone(self.cwd / 'child')
            self.assertIsNone(foreign.poll())
        finally:
            foreign.terminate()
            foreign.wait(timeout=5)

    def test_failure_and_137_are_returned_without_retry(self):
        for code in (7, 137):
            with self.subTest(code=code):
                marker = self.cwd / 'child'
                marker.unlink(missing_ok=True)
                self.finish(self.start(self.child_source(f'sys.exit({code})')), code)
                self.assert_gone(marker)

    def test_deadline_kills_term_resistant_child_after_grace(self):
        result = self.finish(self.start(self.child_source('time.sleep(60)', stubborn=True), deadline=1), 124)
        self.assertGreaterEqual(result['elapsed_seconds'], 21)
        self.assertLess(result['elapsed_seconds'], 25)
        self.assert_gone(self.cwd / 'child')

    def test_term_cleans_parent_and_child(self):
        proc = self.start(self.child_source('time.sleep(60)'))
        self.ready(self.cwd / 'child')
        proc.send_signal(signal.SIGTERM)
        self.finish(proc, 143)
        self.assert_gone(self.cwd / 'child')

    def test_host_lock_is_shared_between_worktrees_and_wait_is_bounded(self):
        first = self.start("import time; open('ready','w').close(); time.sleep(60)")
        self.ready(self.cwd / 'ready')
        other = self.cwd / 'other-worktree'
        other.mkdir()
        second = self.start("open('should-not-run','w').close()", deadline=1, cwd=other)
        self.finish(second, 124)
        self.assertFalse((other / 'should-not-run').exists())
        first.terminate()
        self.finish(first, 143)
        self.finish(self.start("print('lock released')", cwd=other), 0)

    def test_server_lock_allows_host_checks_but_excludes_another_server(self):
        server = self.start(self.child_source('time.sleep(60)'), kind='server')
        self.ready(self.cwd / 'child')
        self.finish(self.start("print('host remains available')"), 0)
        other = self.cwd / 'other-server'
        other.mkdir()
        self.finish(self.start("open('should-not-run','w').close()", deadline=1,
                               cwd=other, kind='server'), 124)
        self.assertFalse((other / 'should-not-run').exists())
        server.terminate()
        self.finish(server, 143)
        self.assert_gone(self.cwd / 'child')
        self.finish(self.start("print('server lock released')", cwd=other, kind='server'), 0)
        (self.cwd / 'child').unlink()
        self.finish(self.start(self.child_source('time.sleep(60)'), deadline=1, kind='server'), 124)
        self.assert_gone(self.cwd / 'child')

    def test_default_and_filtered_make_commands_select_expected_tests(self):
        for target in ('test-fast', 'test-ui-host', 'test-ui'):
            for pattern in ('', 'app.iptvplayer.Fake.testMethod'):
                with self.subTest(target=target, pattern=pattern):
                    result = subprocess.run(
                        ['make', '-n', target, 'TEST_FILTER=' + pattern, 'TEST_ARGS='],
                        cwd=RUNNER.parent.parent, text=True, capture_output=True, timeout=5)
                    self.assertEqual(0, result.returncode, result.stderr)
                    if pattern:
                        self.assertIn('--filter "' + pattern + '"', result.stdout)
                        self.assertIn('--tests "' + pattern + '"', result.stdout)
                    else:
                        self.assertIn('--filter "all"', result.stdout)
                        self.assertNotIn('--tests', result.stdout)

    def test_command_can_clean_build_without_losing_evidence(self):
        self.finish(self.start("from pathlib import Path; import shutil; "
                               "Path('build').mkdir(); shutil.rmtree('build')"), 0)
        records = list((self.cwd / '.gradle/scoped-check').glob('*/result.json'))
        self.assertEqual(1, len(records))
        self.assertTrue(records[0].with_name('output.log').is_file())

    def test_invalid_deadline_and_missing_filter_do_not_spawn(self):
        for options in (['--deadline', '721', '--filter', 'fake'],
                        ['--deadline', '1', '--filter', ''],
                        ['--kind', 'device', '--deadline', '301', '--filter', 'app.iptvplayer.Fake#test']):
            proc = subprocess.run([str(RUNNER), *options, '--', 'false'],
                                  cwd=self.cwd, capture_output=True, timeout=5)
            self.assertEqual(2, proc.returncode)
        self.assertFalse((self.cwd / 'build').exists())


if __name__ == '__main__':
    unittest.main(verbosity=2)
