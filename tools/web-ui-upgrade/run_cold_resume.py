#!/usr/bin/env python3
"""One WebView seek -> real process stop -> resume, in the fresh F74 synthetic package."""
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

from check_profile import PACKAGE, check_cold_resume


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("adb", "aapt", "serial", "web-apk", "test-apk", "output"):
        parser.add_argument("--" + name, required=True)
    parser.add_argument("--mode", required=True, choices=("phone", "phone-forced-tv"))
    args = parser.parse_args()
    if not args.serial or args.serial.startswith("-") or any(c.isspace() for c in args.serial):
        parser.error("serial must name one explicit device")
    for path, package in ((args.web_apk, PACKAGE), (args.test_apk, PACKAGE + ".test")):
        metadata = subprocess.run([args.aapt, "dump", "badging", path], check=True,
                                  capture_output=True, text=True, timeout=15).stdout
        if not re.search(r"^package: name='" + re.escape(package) + "' ", metadata, re.MULTILINE):
            parser.error("Refusing a non-isolated APK: " + path)
    output = Path(args.output)
    output.mkdir(parents=True, exist_ok=False)
    adb = [args.adb, "-s", args.serial]

    def run(*command, timeout=40):
        result = subprocess.run(adb + list(command), capture_output=True, text=True, timeout=timeout)
        if result.returncode:
            raise RuntimeError(result.stdout + result.stderr)
        return result.stdout

    def stop(signum, frame):
        raise RuntimeError("Interrupted: " + str(signum))

    for sig in (signal.SIGTERM, signal.SIGINT, signal.SIGHUP):
        signal.signal(sig, stop)
    lock_path = "/tmp/fervotv-p0p3-device-" + hashlib.sha256(args.serial.encode()).hexdigest() + ".lock"
    owned, reverse = False, False
    result = {"status": "NOT_CHECKED", "mode": args.mode}
    started = time.monotonic()
    with os.fdopen(os.open(lock_path, os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600), "a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            if run("get-state").strip() != "device":
                raise RuntimeError("Selected device not ready")
            for package in (PACKAGE, PACKAGE + ".test"):
                if run("shell", "pm", "list", "packages", package).strip():
                    raise RuntimeError("Refusing an existing synthetic package")
            result["device"] = {key: run("shell", "getprop", prop).strip() for key, prop in (
                ("model", "ro.product.model"), ("sdk", "ro.build.version.sdk"), ("firmware", "ro.build.display.id"))}
            result["apks"] = {key: hashlib.sha256(Path(path).read_bytes()).hexdigest()
                              for key, path in (("web", args.web_apk), ("test", args.test_apk))}
            owned = True
            for path in (args.web_apk, args.test_apk):
                if "Success" not in run("install", "-r", "-t", path, timeout=70):
                    raise RuntimeError("APK install failed")
            run("reverse", "--no-rebind", "tcp:8765", "tcp:8765")
            reverse = True
            for method in ("seedAndSeek", "resumeAfterProcessStop"):
                run("shell", "input", "keyevent", "KEYCODE_WAKEUP")
                log = run("shell", "am", "instrument", "-w", "-r", "-e", "class",
                          "app.iptvplayer.WebColdResumeUiTest#" + method, "-e", "expectedMode", args.mode,
                          PACKAGE + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=110)
                (output / (method + ".log")).write_text(log)
                if "OK (1 test)" not in log or "FAILURES!!!" in log or "INSTRUMENTATION_FAILED" in log:
                    raise RuntimeError("Instrumentation failed: " + method)
                run("shell", "am", "force-stop", PACKAGE)
            snapshots = {}
            for phase in ("before", "after"):
                raw = run("shell", "run-as", PACKAGE, "cat", "files/f79-cold-" + phase + ".json")
                (output / (phase + ".json")).write_text(raw)
                snapshots[phase] = json.loads(raw)
            result.update(check_cold_resume(snapshots["before"], snapshots["after"]))
        except (OSError, RuntimeError, subprocess.SubprocessError, ValueError) as error:
            result.update(status="FAIL", reason=str(error))
        finally:
            cleanup = []
            if owned:
                for package in (PACKAGE + ".test", PACKAGE):
                    try:
                        run("shell", "am", "force-stop", package, timeout=10)
                        cleanup.append({"package": package, "result": run("uninstall", package, timeout=15).strip()})
                    except (RuntimeError, subprocess.SubprocessError) as error:
                        cleanup.append({"package": package, "error": str(error)})
            if reverse:
                try:
                    run("reverse", "--remove", "tcp:8765", timeout=10)
                except (RuntimeError, subprocess.SubprocessError) as error:
                    cleanup.append({"error": str(error), "resource": "reverse"})
            result["cleanup"] = cleanup
            if any(row.get("result") != "Success" for row in cleanup):
                result["status"] = "FAIL"
            result["seconds"] = round(time.monotonic() - started, 3)
            (output / "result.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result))
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
