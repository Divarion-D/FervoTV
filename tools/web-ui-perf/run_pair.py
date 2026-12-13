#!/usr/bin/env python3
"""One bounded phone pair, using only the isolated .uitest package and synthetic media.

Run inside tools/run-scoped-check.py --kind host --deadline 300. Build APKs first.
"""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import subprocess
import sys
import time


PACKAGE = "io.github.divarion_d.fervotv.uitest"


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", required=True)
    parser.add_argument("--media-dir", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True, help="New private directory under .gradle/")
    args = parser.parse_args()
    if not re.fullmatch(r"[A-Za-z0-9._:-]+", args.serial):
        parser.error("invalid explicit serial")
    out = args.out.resolve()
    if not out.is_relative_to(Path(".gradle").resolve()):
        parser.error("raw backup/logs must remain under .gradle/")
    out.mkdir(parents=True, exist_ok=False)
    adb = [args.adb, "-s", args.serial]
    log = (out / "commands.log").open("w")
    owned_reverse = False
    backup = None
    server = None
    device_owned = False
    capture = dict(schema=1, context={}, routes={"compose": {}, "web": {}}, thresholds={}, limitations=[])

    def run(command, data=None):
        result = subprocess.run(command, input=data, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=90)
        log.write("+ " + " ".join(map(str, command)) + "\n")
        # Binary backups stay private and are never copied to the report.
        if data is None and b"\x00" not in result.stdout[:512]:
            log.write(result.stdout.decode(errors="replace") + "\n")
        log.write(result.stderr.decode(errors="replace") + "\n"); log.flush()
        result.check_returncode()
        return result.stdout

    def shell(*command, data=None):
        return run(adb + ["shell", *command], data)

    def instrument(method):
        result = shell("am", "instrument", "-w", "-r", "-e", "class", f"app.iptvplayer.PerfPairTest#{method}",
                       "-e", "expectedMode", "phone-forced-tv", PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner").decode()
        (out / (method + "-instrumentation.txt")).write_text(result)
        if "OK (1 test)" not in result or "FAILURES" in result or "INSTRUMENTATION_FAILED" in result:
            raise RuntimeError(f"{method}: instrumentation did not pass; see private log")

    def stopped(signum, frame):
        raise RuntimeError(f"interrupted by signal {signum}")

    lock = open("/tmp/fervotv-p0p3-device-" + hashlib.sha256(args.serial.encode()).hexdigest() + ".lock", "a")
    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    try:
        for sig in (signal.SIGTERM, signal.SIGINT):
            signal.signal(sig, stopped)
        if run(adb + ["get-state"]).strip() != b"device":
            raise RuntimeError("explicit serial is not in device state")
        processes = shell("ps", "-A").decode().splitlines()
        if any(line.split()[-1].startswith(PACKAGE) for line in processes if line.split()):
            raise RuntimeError("isolated package already in use")
        apks = [Path("app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk"),
                Path("app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk")]
        capture["context"] = dict(model=shell("getprop", "ro.product.model").decode().strip(),
            api=shell("getprop", "ro.build.version.sdk").decode().strip(),
            webview=re.search(r"Current WebView package \(name, version\): (.+)", shell("dumpsys", "webviewupdate").decode())[1],
            device_type="physical_phone", mode="phone-forced-tv", apk_sha256=sha(apks[0]),
            test_apk_sha256=sha(apks[1]), profile="400 channels / 57600 programmes / preview off / uiTest debuggable",
            source="loopback multi.mp4 sha256=" + sha(args.media_dir / "multi.mp4"),
            collector_sha256=sha(__file__), instrumentation_sha256=sha(Path(__file__).parent / "androidTest/PerfPairTest.kt"),
            build_profile_sha256=sha(Path(__file__).parent / "profile.gradle"),
            head=run(["git", "rev-parse", "HEAD"]).decode().strip())
        for apk in apks:
            run(adb + ["install", "-r", "-t", str(apk)])
        names = shell("run-as", PACKAGE, "ls").decode().split()
        folders = [name for name in ("files", "shared_prefs", "databases", "app_webview") if name in names]
        backup = run(adb + ["exec-out", "run-as", PACKAGE, "tar", "-cf", "-", *folders])
        if len(backup) < 1024:
            raise RuntimeError("invalid isolated profile backup")
        (out / "profile-backup.tar").write_bytes(backup)
        device_owned = True
        shell("run-as", PACKAGE, "rm", "-rf", "app_webview")
        server = subprocess.Popen([sys.executable, "tools/media-test-server.py", "--bind", "127.0.0.1",
                                   "--directory", str(args.media_dir)], stdout=log, stderr=log)
        # Wait for our own server to bind; an occupied port must fail rather than reuse another fixture.
        time.sleep(.5)
        if server.poll() is not None:
            raise RuntimeError("synthetic media server failed to start")
        run(adb + ["reverse", "--no-rebind", "tcp:8765", "tcp:8765"])
        owned_reverse = True
        shell("input", "keyevent", "KEYCODE_WAKEUP")
        instrument("prepare")
        capture["profile"] = json.loads(run(adb + ["exec-out", "run-as", PACKAGE, "cat", "files/perf-profile.json"]))
        for route in ("compose", "web"):
            shell("am", "force-stop", PACKAGE)
            if any(line.split()[-1] == PACKAGE for line in shell("ps", "-A").decode().splitlines() if line.split()):
                raise RuntimeError("cold start requires a stopped app process")
            result = shell("am", "start", "-W", "-n", PACKAGE + "/app.iptvplayer.MainActivity",
                           "--ez", "compose", "true" if route == "compose" else "false").decode()
            (out / (route + "-cold.txt")).write_text(result)
            value = re.search(r"^TotalTime: (\d+)$", result, re.M)
            if not value or "Status: ok" not in result or "LaunchState: COLD" not in result:
                raise RuntimeError("am start did not report a cold launch")
            expected = PACKAGE + "/app.iptvplayer." + ("MainActivity" if route == "compose" else "web.DesignActivity")
            activity = re.search(r"^Activity:\s+(.+)$", result, re.M)
            if not activity or activity[1].strip() != expected:
                raise RuntimeError(f"{route} launch expected {expected}")
            capture["routes"][route]["cold_start_ms"] = [int(value[1])]
            capture["routes"][route]["cold_launch"] = result
            shell("am", "force-stop", PACKAGE)
        shell("run-as", PACKAGE, "rm", "-f", "files/perf-pair.json")
        try:
            instrument("pair")
        finally:
            payload = run(adb + ["exec-out", "run-as", PACKAGE, "sh", "-c",
                                "if [ -f files/perf-pair.json ]; then cat files/perf-pair.json; fi"])
            if payload:
                measured = json.loads(payload)
                for route in ("compose", "web"):
                    capture["routes"][route].update(measured.get(route, {}))
        capture["limitations"] = ["One pair, fixed Compose then web order; no statistical/product acceptance.",
            "Cold TotalTime measures Android launch draw, not populated DOM/EPG readiness.",
            "Input is key dispatch to next Window frame; not proof of final pixels/focus.",
            "EPG uses real Window FrameMetrics during six finger swipes, not browser rAF.",
            "PSS is app process only: isolated WebView renderer/GPU/decoder totals are not measured."]
    except Exception as error:
        capture["error"] = str(error)
        raise
    finally:
        errors = []
        for sig in (signal.SIGTERM, signal.SIGINT):
            signal.signal(sig, signal.SIG_IGN)
        if device_owned:
            stopped_all = True
            for package in (PACKAGE + ".test", PACKAGE):
                try:
                    shell("am", "force-stop", package)
                except Exception as error:
                    errors.append(str(error))
                    stopped_all = False
            if backup is not None and stopped_all:
                try:
                    shell("run-as", PACKAGE, "rm", "-rf", "files", "shared_prefs", "databases", "app_webview")
                    run(adb + ["exec-in", "run-as", PACKAGE, "tar", "-xf", "-"], backup)
                except Exception as error:
                    errors.append("PROFILE RESTORE FAILED: " + str(error))
        if owned_reverse:
            try:
                run(adb + ["reverse", "--remove", "tcp:8765"])
            except Exception as error:
                errors.append(str(error))
        if server is not None:
            server.terminate()
            try:
                server.wait(timeout=5)
            except subprocess.TimeoutExpired:
                server.kill(); server.wait()
        capture["cleanup"] = dict(errors=errors, restored_profile=device_owned and not errors,
                                  server_stopped=server is None or server.poll() is not None)
        (out / "capture.json").write_text(json.dumps(capture, ensure_ascii=False, indent=2) + "\n")
        log.close(); lock.close()
        if errors:
            raise RuntimeError("; ".join(errors))
    print(str(out / "capture.json"))


if __name__ == "__main__":
    main()
