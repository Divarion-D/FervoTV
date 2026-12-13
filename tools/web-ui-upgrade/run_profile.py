#!/usr/bin/env python3
"""Run ONE synthetic Compose APK -> Web APK -> Compose scenario on an explicit device."""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import subprocess
import time

from check_profile import PACKAGE, PHASES, check


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("adb", "aapt", "serial", "compose-apk", "web-apk", "test-apk", "output"):
        parser.add_argument("--" + name, required=True)
    args = parser.parse_args()
    output = Path(args.output)
    output.mkdir(parents=True, exist_ok=False)
    adb = [args.adb, "-s", args.serial]
    if args.serial.startswith("-") or any(c.isspace() for c in args.serial):
        parser.error("serial must name one explicit device")
    for path, package in ((args.compose_apk, PACKAGE), (args.web_apk, PACKAGE), (args.test_apk, PACKAGE + ".test")):
        metadata = subprocess.run([args.aapt, "dump", "badging", path], check=True,
                                  capture_output=True, text=True, timeout=15).stdout
        if not re.search(r"^package: name='" + re.escape(package) + "' ", metadata, re.MULTILINE):
            parser.error("APK must target the isolated package: " + path)

    def interrupted(signum, frame):
        raise RuntimeError("Interrupted: " + str(signum))

    for signum in (signal.SIGTERM, signal.SIGINT, signal.SIGHUP):
        signal.signal(signum, interrupted)

    def run(*command):
        result = subprocess.run(adb + list(command), capture_output=True, text=True, timeout=70)
        if result.returncode:
            raise RuntimeError(result.stdout + result.stderr)
        return result.stdout

    def install(path):
        result = run("install", "-r", "-t", path)
        if "Success" not in result:
            raise RuntimeError(result)

    def instrument(method):
        run("shell", "input", "keyevent", "KEYCODE_WAKEUP")
        log = run("shell", "am", "instrument", "-w", "-r", "-e", "class",
                  "app.iptvplayer.ProfileUpgradeUiTest#" + method,
                  PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner")
        (output / (method + ".log")).write_text(log)
        if "OK (1 test)" not in log or "FAILURES!!!" in log or "INSTRUMENTATION_FAILED" in log:
            raise RuntimeError("Instrumentation did not pass: " + method)

    lock_path = "/tmp/fervotv-p0p3-device-" + hashlib.sha256(args.serial.encode()).hexdigest() + ".lock"
    owned = False
    started = time.monotonic()
    result = {"status": "NOT_CHECKED"}
    # Same lock as the repository's bounded runner. Refuse an existing installation, never clear it.
    with os.fdopen(os.open(lock_path, os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600), "a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        try:
            if run("shell", "pm", "list", "packages", PACKAGE).strip():
                raise RuntimeError("Synthetic package already exists; choose an unused test device")
            result["device"] = {key: run("shell", "getprop", prop).strip() for key, prop in (
                ("model", "ro.product.model"), ("android", "ro.build.version.release"), ("sdk", "ro.build.version.sdk"))}
            result["apks"] = {key: hashlib.sha256(Path(path).read_bytes()).hexdigest() for key, path in (
                ("compose", args.compose_apk), ("web", args.web_apk), ("test", args.test_apk))}
            result["baseRevision"] = subprocess.run(["git", "rev-parse", "HEAD"], check=True,
                                                    capture_output=True, text=True, timeout=5).stdout.strip()
            result["harness"] = {path.name: hashlib.sha256(path.read_bytes()).hexdigest()
                                 for path in Path(__file__).parent.iterdir() if path.suffix in (".py", ".kt", ".gradle")}
            owned = True
            install(args.compose_apk)
            install(args.test_apk)
            instrument("seedCompose")
            install(args.web_apk)
            instrument("editWebAndReturn")
            run("shell", "am", "force-stop", PACKAGE)
            instrument("restartCompose")
            snapshots = {}
            for phase in PHASES:
                raw = run("shell", "run-as", PACKAGE, "cat", "files/upgrade74-" + phase + ".json")
                snapshots[phase] = json.loads(raw)
                (output / (phase + ".json")).write_text(raw)
            result.update(check(snapshots))
        except (OSError, RuntimeError, subprocess.SubprocessError, ValueError) as error:
            result.update(status="FAIL", reason=str(error))
        finally:
            if owned:
                cleanup = []
                for package in (PACKAGE + ".test", PACKAGE):
                    try:
                        run("shell", "am", "force-stop", package)
                        cleanup.append({"package": package, "result": run("uninstall", package).strip()})
                    except (RuntimeError, subprocess.SubprocessError) as error:
                        cleanup.append({"package": package, "error": str(error)})
                result["cleanup"] = cleanup
                if any(row.get("result") != "Success" for row in cleanup):
                    result["status"] = "FAIL"
            result["seconds"] = round(time.monotonic() - started, 3)
            (output / "result.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result, indent=2))
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
