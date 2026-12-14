"""Exercise the complete driver against fake ADB; never touch a device or start a server."""
import io
import json
import os
from pathlib import Path
import subprocess
import tarfile
import tempfile
import unittest
from unittest.mock import patch

import run_pair


class DriverRegression(unittest.TestCase):
    def run_driver(self, *, fallback=False, start_exit=0, input_only=False, input_success=False, input_partial=False,
                   compose_diagnostic=False, clock=None, instrument_timeout=False, restore_timeout=False, stay_on="0", wake_failure=False,
                   restore_mismatch=False):
        profile = io.BytesIO()
        with tarfile.open(fileobj=profile, mode="w") as archive:
            item = tarfile.TarInfo("shared_prefs/original.xml")
            item.size = len(b"original profile")
            archive.addfile(item, io.BytesIO(b"original profile"))
        calls = []
        stale_reads = []
        timed = clock is not None
        clock = clock if timed else {"now": 0.0}
        cleanup_calls = []
        instrument_started = False
        screen_setting = stay_on
        old_metrics = {"compose": {"first_frame_ms": [999]}, "web": {"app_pss_kib": [999]}}
        device_result = json.dumps(old_metrics).encode()

        def fake_run(command, **kwargs):
            nonlocal device_result, instrument_started, screen_setting
            command = list(map(str, command))
            calls.append(command)
            output, code = b"", 0
            text = " ".join(command)
            if timed and any("#" + method in text for method in ("portraitComposeWeb", "diagnoseComposeAccessibility")):
                instrument_started = True
                clock["now"] += kwargs["timeout"] - (0 if instrument_timeout else .1)
                if instrument_timeout:
                    raise subprocess.TimeoutExpired(command, kwargs["timeout"])
            elif timed and instrument_started:
                cleanup_calls.append((command, kwargs["timeout"]))
                clock["now"] += kwargs["timeout"] - .1
                if restore_timeout and "exec-in" in command:
                    clock["now"] += .1
                    raise subprocess.TimeoutExpired(command, kwargs["timeout"])
            if command[:2] == ["git", "rev-parse"]:
                output = b"base\n"
            elif command[-1] == "get-state":
                output = b"device\n"
            elif "ro.product.model" in command:
                output = b"fake phone\n"
            elif "ro.build.version.sdk" in command:
                output = b"33\n"
            elif command[-1] == "webviewupdate":
                output = b"Current WebView package (name, version): (fake, 158)\n"
            elif "settings" in command and "stay_on_while_plugged_in" in command:
                if "get" in command:
                    output = (screen_setting + "\n").encode()
                elif "delete" in command:
                    screen_setting = "null"
                else:
                    screen_setting = command[-1]
            elif "stayon" in command:
                screen_setting = "7"
            elif "KEYCODE_WAKEUP" in command and wake_failure:
                code = 1
            elif command[-1] == "ls":
                output = b"files shared_prefs databases app_webview\n"
            elif "-cf" in command:
                output = profile.getvalue()
                if restore_mismatch and instrument_started:
                    output = output.replace(b"original profile", b"modified profile")
            elif command[-1] == "files/perf-profile.json":
                output = b'{"channels":400}'
            elif "rm" in command and "files/perf-pair.json" in command:
                device_result = None
            elif "rm" in command and any(f"files/{name}" in command for name in ("perf-native-input.json", "perf-compose-readiness.json")):
                device_result = None
            elif "am start -W" in text:
                web = command[-1] == "false"
                activity = "web.DesignActivity" if web and not fallback else "MainActivity"
                output = ("Status: ok\nLaunchState: COLD\nActivity: " + run_pair.PACKAGE +
                          "/app.iptvplayer." + activity + "\nTotalTime: 123\n").encode()
            elif "#prepare" in text:
                output = b"OK (1 test)\n"
            elif "#pair" in text:
                output, code = b"INSTRUMENTATION_FAILED: failed to start\n", start_exit
            elif "#portraitComposeWeb" in text or "#diagnoseComposeAccessibility" in text:
                instrument_started = True
                if input_success:
                    device_result = json.dumps({"status": "COMPLETE", "routes": {
                        "compose": {"activity": "app.iptvplayer.MainActivity"},
                        "web": {"activity": "app.iptvplayer." + ("MainActivity" if fallback else "web.DesignActivity")}
                    }}).encode()
                    if compose_diagnostic:
                        device_result = json.dumps({"status": "COMPLETE", "diagnostic_only": True, "pairs": 0,
                            "routes": {"compose": {"activity": "app.iptvplayer.MainActivity", "actions": []}}}).encode()
                    output = b"OK (1 test)\n"
                else:
                    if input_partial:
                        device_result = b'{"status":"PARTIAL","stop_stage":"compose.dpad.1","routes":{"compose":{"actions":[{"status":"timeout"}]}}}'
                        if compose_diagnostic:
                            device_result = b'{"status":"PARTIAL","diagnostic_only":true,"pairs":0,"stop_stage":"compose.readiness","routes":{"compose":{"actions":[],"last_readiness":{"accessibility":{"root_received":true,"visited_nodes":1}}}}}'
                    output, code = b"INSTRUMENTATION_FAILED: failed to start\n", start_exit
            elif "perf-native-input.json" in text or "perf-compose-readiness.json" in text:
                if device_result is not None:
                    stale_reads.append(command)
                    output = device_result
            elif "perf-pair.json" in text:
                if device_result is not None:
                    stale_reads.append(command)
                    output = device_result
            return subprocess.CompletedProcess(command, code, output, b"")

        class FakeServer:
            returncode = None
            def poll(self): return self.returncode
            def terminate(self): self.returncode = 0
            def kill(self): self.returncode = -9
            def wait(self, **kwargs): return self.returncode

        with tempfile.TemporaryDirectory() as directory:
            previous = Path.cwd()
            try:
                os.chdir(directory)
                for name in ("platforms/android/build/outputs/apk/uiTest/app-tv-uiTest.apk",
                             "platforms/android/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk",
                             "media/multi.mp4"):
                    path = Path(name)
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_bytes(b"synthetic")
                argv = ["run_pair.py", "--serial", "fake-f75-review", "--adb", "fake-adb",
                        "--media-dir", "media", "--out", ".gradle/capture"]
                if input_only or compose_diagnostic:
                    argv = ["run_pair.py", "--serial", "fake-f81", "--adb", "fake-adb",
                            "--compose-diagnostic" if compose_diagnostic else "--input-only", "--out", "tools/web-ui-perf/build/capture"]
                server = FakeServer()
                with patch("sys.argv", argv), patch.object(run_pair.subprocess, "run", side_effect=fake_run), \
                     patch.object(run_pair.subprocess, "Popen", return_value=server) as popen, \
                     patch.object(run_pair.signal, "signal"), patch.object(run_pair.time, "sleep"), \
                     patch.object(run_pair.time, "monotonic", side_effect=lambda: clock["now"]), \
                     patch.object(run_pair.fcntl, "flock"):
                    if (input_only or compose_diagnostic) and input_success and not fallback and not instrument_timeout and not restore_timeout and not wake_failure and not restore_mismatch:
                        run_pair.main()
                    else:
                        with self.assertRaises((RuntimeError, subprocess.CalledProcessError, subprocess.TimeoutExpired)):
                            run_pair.main()
                    if input_only or compose_diagnostic:
                        popen.assert_not_called()
                capture = json.loads(Path(argv[-1], "capture.json").read_text())
                clock["backup_retained"] = Path(argv[-1], "profile-backup.tar").is_file()
                if capture.get("profile_archive_restored"):
                    self.assertFalse(Path(argv[-1], "profile-immediate-reread.tar").exists())
                self.assertEqual(profile.getvalue(), Path(argv[-1], "profile-backup.tar").read_bytes() if clock["backup_retained"] else profile.getvalue())
                if restore_mismatch:
                    reread = Path(argv[-1], "profile-immediate-reread.tar")
                    self.assertEqual(profile.getvalue().replace(b"original profile", b"modified profile"), reread.read_bytes())
                    self.assertEqual(0o600, reread.stat().st_mode & 0o777)
                    self.assertEqual(0o700, reread.parent.stat().st_mode & 0o777)
                clock["cleanup_calls"] = cleanup_calls
                self.assertEqual(stay_on, screen_setting)
            finally:
                os.chdir(previous)
        return capture, calls, stale_reads

    def test_mismatch_retains_first_reread_and_error_without_restore_retry(self):
        capture, calls, _ = self.run_driver(compose_diagnostic=True, input_success=True, restore_mismatch=True)
        self.assertEqual(1, capture["exit_code"])
        self.assertFalse(capture["profile_archive_restored"])
        self.assertFalse(capture["cleanup"]["restored_profile"])
        self.assertIn("PROFILE RESTORE FAILED", capture["cleanup"]["errors"][0])
        self.assertEqual("MISMATCH", capture["profile_verification"]["status"])
        self.assertEqual(1, capture["profile_verification"]["differences"]["hash"])
        self.assertEqual(1, sum("exec-in" in c for c in calls))
        self.assertEqual(2, sum("-cf" in c for c in calls))
        self.assertNotIn("original.xml", json.dumps(capture))
        self.assertNotIn("original profile", json.dumps(capture))

    def test_truncated_reread_is_saved_before_parsing_and_never_passes(self):
        stream = io.BytesIO()
        payload = b"private-profile-content" * 100
        with tarfile.open(fileobj=stream, mode="w") as archive:
            item = tarfile.TarInfo("private-profile-name")
            item.size = len(payload)
            archive.addfile(item, io.BytesIO(payload))
        backup = stream.getvalue()
        for restored in (backup[:100], backup[:513]):
            with self.subTest(length=len(restored)), tempfile.TemporaryDirectory() as folder:
                out = Path(folder)
                run_pair.private_bytes(out / "profile-backup.tar", backup)
                original_parse = run_pair.profile_contents
                def check_saved(value):
                    self.assertEqual(restored, (out / "profile-immediate-reread.tar").read_bytes())
                    self.assertEqual(0o600, (out / "profile-immediate-reread.tar").stat().st_mode & 0o777)
                    self.assertEqual(backup, (out / "profile-backup.tar").read_bytes())
                    return original_parse(value)
                capture = {}
                with patch.object(run_pair, "profile_contents", side_effect=check_saved), self.assertRaises(tarfile.ReadError):
                    run_pair.verify_restored_profile(backup, restored, out, capture)
                self.assertEqual(restored, (out / "profile-immediate-reread.tar").read_bytes())
                self.assertFalse(capture["profile_archive_restored"])
                self.assertEqual("UNVERIFIED", capture["profile_verification"]["status"])
                self.assertTrue(capture["profile_verification"]["immediate_reread_retained"])
                self.assertNotIn("private-profile", json.dumps(capture))

    def test_profile_comparison_ignores_order_and_directory_mtime_only(self):
        def archive(*, reverse=False, directory_mtime=1, payload=b"secret", mode=0o600, link="target"):
            stream = io.BytesIO()
            directory = tarfile.TarInfo("private-dir"); directory.type = tarfile.DIRTYPE; directory.mtime = directory_mtime
            file = tarfile.TarInfo("private-dir/private-name"); file.size = len(payload); file.mode = mode
            symlink = tarfile.TarInfo("private-link"); symlink.type = tarfile.SYMTYPE; symlink.linkname = link
            with tarfile.open(fileobj=stream, mode="w") as tar:
                for item in ([symlink, file, directory] if reverse else [directory, file, symlink]):
                    tar.addfile(item, io.BytesIO(payload) if item.isfile() else None)
            return stream.getvalue()
        before = archive()
        self.assertEqual(run_pair.profile_contents(before), run_pair.profile_contents(archive(reverse=True, directory_mtime=99)))
        for kwargs, field in ((dict(payload=b"changed"), "hash"), (dict(mode=0o644), "mode"), (dict(link="other-secret"), "link")):
            with self.subTest(field=field), tempfile.TemporaryDirectory() as folder:
                out = Path(folder)
                (out / "profile-backup.tar").write_bytes(before)
                after = archive(**kwargs)
                original_diff = run_pair.profile_difference
                def check_saved(first, second):
                    self.assertEqual(after, (out / "profile-immediate-reread.tar").read_bytes())
                    self.assertEqual(before, (out / "profile-backup.tar").read_bytes())
                    return original_diff(first, second)
                capture = {}
                with patch.object(run_pair, "profile_difference", side_effect=check_saved), self.assertRaises(RuntimeError):
                    run_pair.verify_restored_profile(before, after, out, capture)
                self.assertEqual(1, capture["profile_verification"]["differences"][field])
                self.assertNotIn("private", json.dumps(capture))
        first = {"secret-missing": (b"0", 0o600, "", "hash"), "secret-type": (b"0", 0o600, "", None)}
        second = {"secret-added": (b"0", 0o600, "", "hash"), "secret-type": (b"5", 0o600, "", None)}
        self.assertEqual(dict(missing=1, added=1, type=1, mode=0, link=0, hash=0), run_pair.profile_difference(first, second))

    def test_compose_diagnostic_is_single_fresh_readiness_only_and_restores(self):
        for success, timeout in ((True, False), (False, False), (False, True)):
            with self.subTest(success=success, timeout=timeout):
                clock = {"now": 30.0}
                capture, calls, reads = self.run_driver(compose_diagnostic=True, input_success=success,
                    input_partial=not success, instrument_timeout=timeout, clock=clock)
                self.assertEqual(1, sum("instrument" in c for c in calls))
                self.assertTrue(any("#diagnoseComposeAccessibility" in a for c in calls for a in c))
                self.assertFalse(any("reverse" in c or "start" in c or "DPAD_DOWN" in c or
                    any("#portraitComposeWeb" in a or "#pair" in a or "#prepare" in a for a in c) for c in calls))
                delete = next(i for i, c in enumerate(calls) if "rm" in c and "files/perf-compose-readiness.json" in c)
                start = next(i for i, c in enumerate(calls) if "instrument" in c)
                self.assertLess(delete, start)
                self.assertEqual({"compose"}, set(capture["routes"]))
                self.assertEqual(int(not success), capture["exit_code"])
                if not timeout:
                    self.assertEqual([], capture["routes"]["compose"]["actions"])
                    self.assertEqual(success, capture["input"]["status"] == "COMPLETE")
                    if not success:
                        self.assertEqual("compose.readiness", capture["input"]["stop_stage"])
                        self.assertTrue(capture["routes"]["compose"]["last_readiness"]["accessibility"]["root_received"])
                else:
                    self.assertEqual([], reads)
                    self.assertNotIn("input", capture)
                self.assertTrue(capture["cleanup"]["restored_profile"])
                self.assertTrue(capture["profile_archive_restored"])
                self.assertTrue(capture["cleanup"]["screen_setting_restored"])
                self.assertEqual([], capture["remaining_package_processes"])
                self.assertLess(clock["now"], 290)

    def test_instrumentation_start_failure_cannot_read_old_metrics(self):
        for start_exit in (0, 1):
            with self.subTest(start_exit=start_exit):
                capture, calls, stale_reads = self.run_driver(start_exit=start_exit)
                self.assertEqual([], stale_reads)
                for route in ("compose", "web"):
                    self.assertNotIn("first_frame_ms", capture["routes"][route])
                    self.assertNotIn("app_pss_kib", capture["routes"][route])
                delete = next(i for i, command in enumerate(calls)
                              if "rm" in command and "files/perf-pair.json" in command)
                start = next(i for i, command in enumerate(calls) if any("#pair" in arg for arg in command))
                self.assertLess(delete, start)
                self.assertTrue(capture["cleanup"]["restored_profile"])

    def test_web_fallback_cannot_be_recorded_as_web_launch(self):
        capture, calls, _ = self.run_driver(fallback=True)
        self.assertIn("expected", capture["error"])
        self.assertNotIn("cold_start_ms", capture["routes"]["web"])
        self.assertFalse(any("#pair" in arg for command in calls for arg in command))
        self.assertEqual([123], capture["routes"]["compose"]["cold_start_ms"])
        self.assertTrue(capture["cleanup"]["restored_profile"])

    def test_input_only_start_failure_is_fresh_and_restores_profile(self):
        for start_exit in (0, 1):
            with self.subTest(start_exit=start_exit):
                capture, calls, reads = self.run_driver(input_only=True, start_exit=start_exit)
                self.assertEqual([], reads)
                self.assertNotIn("input", capture)
                self.assertEqual(1, capture["exit_code"])
                self.assertEqual("portraitComposeWeb", capture["stop_stage"])
                self.assertTrue(capture["cleanup"]["restored_profile"])
                self.assertEqual([], capture["remaining_package_processes"])
                delete = next(i for i, c in enumerate(calls) if "rm" in c and "files/perf-native-input.json" in c)
                start = next(i for i, c in enumerate(calls) if any("#portraitComposeWeb" in a for a in c))
                self.assertLess(delete, start)
                self.assertFalse(any("reverse" in c or "start" in c or any("#pair" in a or "#prepare" in a for a in c) for c in calls))
                self.assertTrue(any("exec-in" in c and "-xf" in c for c in calls))
                for values in capture["routes"].values():
                    self.assertTrue(set(values).isdisjoint({"first_frame_ms", "epg_frame_ms", "app_pss_kib", "cold_start_ms"}))

    def test_input_only_expected_activity_and_single_method(self):
        for fallback in (False, True):
            with self.subTest(fallback=fallback):
                capture, calls, _ = self.run_driver(input_only=True, input_success=True, fallback=fallback)
                self.assertEqual(1, sum("instrument" in c for c in calls))
                self.assertTrue(capture["cleanup"]["restored_profile"])
                self.assertEqual(int(fallback), capture["exit_code"])
                if fallback:
                    self.assertIn("expected app.iptvplayer.web.DesignActivity", capture["error"])

    def test_input_only_retains_new_partial_json_on_failure(self):
        capture, calls, _ = self.run_driver(input_only=True, input_partial=True, start_exit=1)
        self.assertEqual("compose.dpad.1", capture["input"]["stop_stage"])
        self.assertEqual("timeout", capture["routes"]["compose"]["actions"][0]["status"])
        self.assertEqual(1, sum("instrument" in c for c in calls))
        self.assertTrue(capture["cleanup"]["restored_profile"])

    def test_late_instrumentation_keeps_full_restore_inside_supervisor_deadline(self):
        for timed_out in (False, True):
            with self.subTest(timed_out=timed_out):
                # The outer supervisor has already spent its maximum 30s on the host lock.
                clock = {"now": 30.0}
                capture, calls, _ = self.run_driver(input_only=True, input_success=True,
                    clock=clock, instrument_timeout=timed_out)
                self.assertEqual(int(timed_out), capture["exit_code"])
                self.assertTrue(capture["cleanup"]["restored_profile"])
                self.assertEqual([], capture["cleanup"]["errors"])
                self.assertEqual(8, len(clock["cleanup_calls"]))
                for command, timeout in clock["cleanup_calls"]:
                    self.assertLessEqual(timeout, 30 if "exec-in" in command else 5)
                self.assertLess(clock["now"], 290)  # 10s remain before supervisor TERM.
                self.assertEqual(1, sum("instrument" in c for c in calls))

    def test_restore_timeout_preserves_backup_and_capture_before_supervisor_term(self):
        clock = {"now": 30.0}
        capture, calls, _ = self.run_driver(input_only=True, input_success=True, clock=clock, restore_timeout=True)
        self.assertEqual(1, capture["exit_code"])
        self.assertFalse(capture["cleanup"]["restored_profile"])
        self.assertTrue(any("PROFILE RESTORE FAILED" in error for error in capture["cleanup"]["errors"]))
        self.assertTrue(clock["backup_retained"])
        self.assertLess(clock["now"], 290)
        self.assertEqual(1, sum("instrument" in c for c in calls))

    def test_screen_wake_and_original_setting_restore_on_success_and_failure(self):
        for saved in ("0", "3", "null"):
            for failed in (False, True):
                with self.subTest(saved=saved, wake_failure=failed):
                    capture, calls, _ = self.run_driver(input_only=True, input_success=True,
                        stay_on=saved, wake_failure=failed)
                    self.assertTrue(capture["cleanup"]["screen_setting_restored"])
                    self.assertEqual(saved, capture["screen"]["stay_on_before"])
                    self.assertEqual("7", capture["screen"]["stay_on_during"])
                    if failed:
                        self.assertEqual("screen-preparation", capture["stop_stage"])
                        self.assertFalse(any("instrument" in c or "install" in c for c in calls))
                    else:
                        dismiss = next(i for i,c in enumerate(calls) if "dismiss-keyguard" in c)
                        start = next(i for i,c in enumerate(calls) if "instrument" in c)
                        self.assertLess(dismiss, start)
                    self.assertTrue(any("delete" in c if saved == "null" else "put" in c for c in calls if "settings" in c))


if __name__ == "__main__":
    unittest.main()
