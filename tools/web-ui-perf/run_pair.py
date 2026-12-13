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
# The 300s supervisor includes up to 30s waiting for its host lock and 10s exit margin.
INPUT_DRIVER_SECONDS = 260
# Profile cleanup 55s + screen setting restore/check 10s + overhead 5s.
INPUT_CLEANUP_SECONDS = 70


def sha(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def expected_activity(route, actual):
    expected = "app.iptvplayer." + ("MainActivity" if route == "compose" else "web.DesignActivity")
    if actual != expected:
        raise RuntimeError(f"{route} launch expected {expected}; got {actual}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--adb", required=True)
    parser.add_argument("--media-dir", type=Path)
    parser.add_argument("--input-only", action="store_true", help="One production-clock portrait input pair; no media/cold/EPG/PSS")
    parser.add_argument("--out", type=Path, required=True, help="New private directory under .gradle/ or tools/web-ui-perf/build/")
    args = parser.parse_args()
    if not args.input_only and args.media_dir is None:
        parser.error("--media-dir is required unless --input-only")
    if not re.fullmatch(r"[A-Za-z0-9._:-]+", args.serial):
        parser.error("invalid explicit serial")
    out = args.out.resolve()
    if not any(out.is_relative_to(Path(root).resolve()) for root in (".gradle", "tools/web-ui-perf/build")):
        parser.error("raw backup/logs must remain under .gradle/ or tools/web-ui-perf/build/")
    out.mkdir(parents=True, exist_ok=False)
    adb = [args.adb, "-s", args.serial]
    log = (out / "commands.log").open("w")
    owned_reverse = False
    backup = None
    server = None
    device_owned = False
    screen_setting = None
    capture = dict(schema=1, context={}, routes={"compose": {}, "web": {}}, thresholds={}, limitations=[])
    started = time.monotonic()
    cleanup_deadline = started + INPUT_DRIVER_SECONDS if args.input_only else None
    deadline = cleanup_deadline - INPUT_CLEANUP_SECONDS if args.input_only else None
    if args.input_only:
        capture["timing_budget"] = dict(supervisor_seconds=300, host_lock_reserve_seconds=30,
            driver_seconds=INPUT_DRIVER_SECONDS, work_seconds=INPUT_DRIVER_SECONDS - INPUT_CLEANUP_SECONDS,
            cleanup_reserve_seconds=INPUT_CLEANUP_SECONDS, exit_margin_seconds=10)
    stage = "preflight"
    cleaning = False

    def run(command, data=None):
        timeout = 90
        if args.input_only:
            until = cleanup_deadline if cleaning else deadline
            cap = (30 if data is not None else 5) if cleaning else 250
            timeout = min(cap, until - time.monotonic())
            if timeout <= 0:
                raise TimeoutError("input-only cleanup deadline" if cleaning else "input-only work deadline")
        result = subprocess.run(command, input=data, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout)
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
        test = "NativeInputPerfTest" if args.input_only else "PerfPairTest"
        result = shell("am", "instrument", "-w", "-r", "-e", "class", f"app.iptvplayer.{test}#{method}",
                       "-e", "expectedMode", "phone-forced-tv", PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner").decode()
        (out / (method + "-instrumentation.txt")).write_text(result)
        if "OK (1 test)" not in result or "FAILURES" in result or "INSTRUMENTATION_FAILED" in result:
            raise RuntimeError(f"{method}: instrumentation did not pass; see private log")

    def stopped(signum, frame):
        raise RuntimeError(f"interrupted by signal {signum}")

    lock = open("/tmp/fervotv-p0p3-device-" + hashlib.sha256(args.serial.encode()).hexdigest() + ".lock", "a")
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        for sig in (signal.SIGTERM, signal.SIGINT):
            signal.signal(sig, stopped)
        if run(adb + ["get-state"]).strip() != b"device":
            raise RuntimeError("explicit serial is not in device state")
        processes = shell("ps", "-A").decode().splitlines()
        if any(line.split()[-1].startswith(PACKAGE) for line in processes if line.split()):
            raise RuntimeError("isolated package already in use")
        if args.input_only:
            stage = "screen-preparation"
            saved = shell("settings", "get", "global", "stay_on_while_plugged_in").decode().strip()
            if not re.fullmatch(r"\d+|null", saved):
                raise RuntimeError("Invalid original stay-on setting")
            screen_setting = saved
            capture["screen"] = dict(stay_on_before=saved)
            shell("svc", "power", "stayon", "true")
            capture["screen"]["stay_on_during"] = shell("settings", "get", "global", "stay_on_while_plugged_in").decode().strip()
            shell("input", "keyevent", "KEYCODE_WAKEUP")
            shell("wm", "dismiss-keyguard")
            capture["screen"].update(wake_requested=True, keyguard_dismiss_requested=True)
        apks = [Path("app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk"),
                Path("app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk")]
        capture["context"] = dict(model=shell("getprop", "ro.product.model").decode().strip(),
            api=shell("getprop", "ro.build.version.sdk").decode().strip(),
            webview=re.search(r"Current WebView package \(name, version\): (.+)", shell("dumpsys", "webviewupdate").decode())[1],
            device_type="physical_phone", mode="phone-forced-tv", apk_sha256=sha(apks[0]),
            test_apk_sha256=sha(apks[1]), profile="400 channels / 57600 programmes / preview off / uiTest debuggable",
            source="synthetic cached catalogue; no media server" if args.input_only else "loopback multi.mp4 sha256=" + sha(args.media_dir / "multi.mp4"),
            collector_sha256=sha(__file__), instrumentation_sha256=sha(Path(__file__).parent / "androidTest" /
                ("NativeInputPerfTest.kt" if args.input_only else "PerfPairTest.kt")),
            build_profile_sha256=sha(Path(__file__).parent / "profile.gradle"),
            head=run(["git", "rev-parse", "HEAD"]).decode().strip())
        stage = "install"
        for apk in apks:
            run(adb + ["install", "-r", "-t", str(apk)])
        stage = "snapshot"
        names = shell("run-as", PACKAGE, "ls").decode().split()
        folders = [name for name in ("files", "shared_prefs", "databases", "app_webview") if name in names]
        backup = run(adb + ["exec-out", "run-as", PACKAGE, "tar", "-cf", "-", *folders])
        if len(backup) < 1024:
            raise RuntimeError("invalid isolated profile backup")
        (out / "profile-backup.tar").write_bytes(backup)
        device_owned = True
        stage = "profile-isolation"
        shell("run-as", PACKAGE, "rm", "-rf", "app_webview")
        if args.input_only:
            stage = "portraitComposeWeb"
            shell("run-as", PACKAGE, "rm", "-f", "files/perf-native-input.json")
            try:
                instrument("portraitComposeWeb")
            finally:
                cleaning = True
                payload = run(adb + ["exec-out", "run-as", PACKAGE, "sh", "-c",
                                    "if [ -f files/perf-native-input.json ]; then cat files/perf-native-input.json; fi"])
                if payload:
                    capture["input"] = json.loads(payload)
                    capture["routes"] = capture["input"].get("routes", {})
            if capture.get("input", {}).get("status") != "COMPLETE":
                raise RuntimeError("Missing complete fresh native input JSON")
            for route in ("compose", "web"):
                expected_activity(route, capture["routes"].get(route, {}).get("activity"))
            stage = "complete"
            return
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
        capture["exit_code"] = 1
        raise
    finally:
        cleaning = True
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
            try:
                processes = shell("ps", "-A").decode().splitlines()
                remaining = [line.split()[-1] for line in processes if line.split() and line.split()[-1].startswith(PACKAGE)]
                if remaining:
                    errors.append("Owned packages still running: " + ", ".join(remaining))
                capture["remaining_package_processes"] = remaining
            except Exception as error:
                errors.append(str(error))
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
        screen_restored = screen_setting is None
        if screen_setting is not None:
            try:
                action = ["delete", "global", "stay_on_while_plugged_in"] if screen_setting == "null" else [
                    "put", "global", "stay_on_while_plugged_in", screen_setting]
                shell("settings", *action)
                actual = shell("settings", "get", "global", "stay_on_while_plugged_in").decode().strip()
                screen_restored = actual == screen_setting
                if not screen_restored:
                    raise RuntimeError("Stay-on setting differs after restore")
            except Exception as error:
                errors.append("SCREEN RESTORE FAILED: " + str(error))
        capture["cleanup"] = dict(errors=errors, restored_profile=device_owned and not errors,
                                  server_stopped=server is None or server.poll() is not None)
        if args.input_only:
            capture["cleanup"]["screen_setting_restored"] = screen_restored
        capture["stop_stage"] = stage
        capture["elapsed_seconds"] = time.monotonic() - started
        capture["exit_code"] = 1 if errors else capture.get("exit_code", 0)
        (out / "capture.json").write_text(json.dumps(capture, ensure_ascii=False, indent=2) + "\n")
        log.close(); lock.close()
        if errors:
            raise RuntimeError("; ".join(errors))
    print(str(out / "capture.json"))


if __name__ == "__main__":
    main()
