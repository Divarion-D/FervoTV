"""Exercise the complete driver against fake ADB; never touch a device or start a server."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import run_pair


class DriverRegression(unittest.TestCase):
    def run_driver(self, *, fallback=False, start_exit=0):
        calls = []
        stale_reads = []
        old_metrics = {"compose": {"first_frame_ms": [999]}, "web": {"app_pss_kib": [999]}}
        device_result = json.dumps(old_metrics).encode()

        def fake_run(command, **kwargs):
            nonlocal device_result
            command = list(map(str, command))
            calls.append(command)
            output, code = b"", 0
            text = " ".join(command)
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
            elif command[-1] == "ls":
                output = b"files shared_prefs databases app_webview\n"
            elif "-cf" in command:
                output = b"\x00" * 2048
            elif command[-1] == "files/perf-profile.json":
                output = b'{"channels":400}'
            elif "rm" in command and "files/perf-pair.json" in command:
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
                for name in ("app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk",
                             "app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk",
                             "media/multi.mp4"):
                    path = Path(name)
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_bytes(b"synthetic")
                argv = ["run_pair.py", "--serial", "fake-f75-review", "--adb", "fake-adb",
                        "--media-dir", "media", "--out", ".gradle/capture"]
                with patch("sys.argv", argv), patch.object(run_pair.subprocess, "run", side_effect=fake_run), \
                     patch.object(run_pair.subprocess, "Popen", return_value=FakeServer()), \
                     patch.object(run_pair.signal, "signal"), patch.object(run_pair.time, "sleep"), \
                     patch.object(run_pair.fcntl, "flock"):
                    with self.assertRaises((RuntimeError, subprocess.CalledProcessError)):
                        run_pair.main()
                capture = json.loads(Path(".gradle/capture/capture.json").read_text())
            finally:
                os.chdir(previous)
        return capture, calls, stale_reads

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


if __name__ == "__main__":
    unittest.main()
