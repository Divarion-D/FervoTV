#!/usr/bin/env python3
# Linux supervisor: subreaping also catches children that detach from Gradle/ffmpeg.
import argparse
import ctypes
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import subprocess
import sys
import tempfile
import time

parser = argparse.ArgumentParser(
    description="Bound one check; never retry. Logs: .gradle/scoped-check/."
)
parser.add_argument(
    "--kind", choices=["host", "build", "media", "server", "device"], default="host"
)
parser.add_argument(
    "--deadline", type=int, required=True, help="seconds, including lock wait"
)
parser.add_argument(
    "--filter",
    required=True,
    help="test pattern, device Class#method, or all for broad human commands",
)
parser.add_argument(
    "--reverse", type=int, help="optional exclusive synthetic fixture TCP port"
)
parser.add_argument("--mode", choices=["phone", "tv", "phone-forced-tv"])
parser.add_argument("--profile", choices=["default", "f79"], default="default")
parser.add_argument("command", nargs=argparse.REMAINDER)
args = parser.parse_args()
command = args.command[1:] if args.command[:1] == ["--"] else args.command
limit = 300 if args.kind == "device" else 720
if not 1 <= args.deadline <= limit or not args.filter.strip():
    parser.error(f"provide a filter and deadline between 1 and {limit} seconds")
if args.kind == "device":
    if command or not re.fullmatch(r"app\.iptvplayer\.\w+#\w+", args.filter):
        parser.error(
            "device runs exactly one app.iptvplayer.Class#method using prebuilt APKs"
        )
    serial = os.environ.get("ANDROID_SERIAL", "")
    if not serial or serial.startswith("-") or any(c.isspace() for c in serial):
        parser.error("ANDROID_SERIAL must name one explicit device")
else:
    if not command or args.reverse is not None or args.mode is not None or args.profile != "default":
        parser.error("provide -- command; reverse/mode are device-only")
if args.reverse is not None and not 1 <= args.reverse <= 65535:
    parser.error("reverse port must be 1..65535")

# PR_SET_CHILD_SUBREAPER: orphaned/detached descendants are adopted by this runner.
if ctypes.CDLL(None, use_errno=True).prctl(36, 1, 0, 0, 0) != 0:
    raise OSError(ctypes.get_errno(), "cannot become child subreaper")
started = time.monotonic()
end = started + args.deadline
Path(".gradle/scoped-check").mkdir(parents=True, exist_ok=True)
evidence = Path(tempfile.mkdtemp(prefix="run-", dir=".gradle/scoped-check")).resolve()
log = (evidence / "output.log").open("w+")
locks = []
owned_groups = set()
command_number = 0
reverse_owned = False
device_owned = False
pkg = "io.github.divarion_d.fervotv.uitest" + (".f79" if args.profile == "f79" else "")
adb = [
    os.environ.get(
        "ADB",
        str(
            Path(os.environ.get("ANDROID_HOME", str(Path.home() / "Android/Sdk")))
            / "platform-tools/adb"
        ),
    )
]
if args.kind == "device":
    adb += ["-s", serial]


class Stopped(Exception):
    def __init__(self, code):
        self.code = code


def interrupted(signum, frame):
    raise Stopped(128 + signum)


for sig in (signal.SIGTERM, signal.SIGINT, signal.SIGHUP):
    signal.signal(sig, interrupted)


def lock(path):
    # Never unlink: every worktree must keep locking the same inode.
    fd = os.open(path, os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
    locks.append(fd)
    until = min(end, time.monotonic() + 30)
    while True:
        try:
            fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            return
        except BlockingIOError:
            if time.monotonic() >= until:
                raise Stopped(124)
            time.sleep(0.05)


def run(argv, capture=False):
    global command_number
    command_number += 1
    if time.monotonic() >= end:
        raise Stopped(124)
    print("+ " + " ".join(argv), file=log, flush=True)
    with (evidence / f"command-{command_number}.log").open("w+") as output:
        proc = subprocess.Popen(
            argv,
            stdin=subprocess.DEVNULL,
            stdout=output if capture else log,
            stderr=log,
            start_new_session=True,
        )
        owned_groups.add(proc.pid)
        while proc.poll() is None:
            if time.monotonic() >= end:
                raise Stopped(124)
            time.sleep(0.05)
        if proc.returncode:
            raise Stopped(
                proc.returncode if proc.returncode > 0 else 128 - proc.returncode
            )
        if capture:
            output.seek(0)
            value = output.read()
            log.write(value)
            log.flush()
            return value


def children(pid):
    found = set()
    try:
        direct = Path(f"/proc/{pid}/task/{pid}/children").read_text().split()
    except FileNotFoundError:
        return found
    for child in direct:
        child = int(child)
        found.add(child)
        found.update(children(child))
    return found


def reap():
    while True:
        try:
            pid, _ = os.waitpid(-1, os.WNOHANG)
            if not pid:
                return
        except ChildProcessError:
            return


def cleanup():
    # Only descendants of this subreaper, including new orphans; never name-match.
    until = time.monotonic() + 20
    termed = set()
    while True:
        reap()
        owned = children(os.getpid())
        if not owned:
            return
        groups = set()
        for pid in owned:
            try:
                groups.add(os.getpgid(pid))
            except ProcessLookupError:
                pass
        for group in groups & owned_groups:
            try:
                os.killpg(
                    group,
                    signal.SIGKILL if time.monotonic() >= until else signal.SIGTERM,
                )
            except ProcessLookupError:
                pass
        for pid in owned:
            sig = signal.SIGKILL if time.monotonic() >= until else signal.SIGTERM
            if sig == signal.SIGTERM and pid in termed:
                continue
            try:
                os.kill(pid, sig)
                termed.add(pid)
            except ProcessLookupError:
                pass
        time.sleep(0.05)


code = 0
cleanup_errors = []
try:
    if args.kind != "device":
        # The bounded HTTP server must not monopolize the Gradle/test lock.
        lock(
            "/tmp/fervotv-p0p3-media-server.lock"
            if args.kind == "server"
            else "/tmp/fervotv-p0p3-host.lock"
        )
        run(command)
    else:
        key = hashlib.sha256(serial.encode()).hexdigest()
        lock("/tmp/fervotv-p0p3-device-" + key + ".lock")
        if run(adb + ["get-state"], capture=True).strip() != "device":
            raise RuntimeError("selected serial is not in device state")
        running = run(adb + ["shell", "ps", "-A"], capture=True)
        if any(
            line.split()
            and (
                line.split()[-1] in (pkg, pkg + ".test")
                or line.split()[-1].startswith(pkg + ":")
            )
            for line in running.splitlines()
        ):
            raise RuntimeError(
                "isolated test package already running; refusing to stop another session"
            )
        apks = (
            ("platforms/android/build/outputs/apk/uiTest/app-tv-uiTest.apk", pkg),
            ("platforms/android/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk", pkg + ".test"),
        )
        sdk = Path(os.environ.get("ANDROID_HOME", str(Path(adb[0]).resolve().parent.parent)))
        aapt = sdk / "build-tools" / "35.0.0" / "aapt"
        for apk, expected_package in apks:
            if not Path(apk).is_file():
                raise RuntimeError(
                    "missing prebuilt APK; run make test-ui-build separately: " + apk
                )
            metadata = run([str(aapt), "dump", "badging", apk], capture=True)
            if not re.search(r"^package: name='" + re.escape(expected_package) + r"' ", metadata, re.MULTILINE):
                raise RuntimeError("unexpected APK package; refusing install: " + apk)
        for apk, _ in apks:
            run(adb + ["install", "-r", "-t", apk])
        if args.reverse:
            run(
                adb
                + [
                    "reverse",
                    "--no-rebind",
                    f"tcp:{args.reverse}",
                    f"tcp:{args.reverse}",
                ]
            )
            reverse_owned = True
        instrument = adb + [
            "shell",
            "am",
            "instrument",
            "-w",
            "-r",
            "-e",
            "class",
            args.filter,
        ]
        if args.mode:
            instrument += ["-e", "expectedMode", args.mode]
        device_owned = True
        result = run(
            instrument + [pkg + ".test/androidx.test.runner.AndroidJUnitRunner"],
            capture=True,
        )
        if (
            not re.search(r"OK \(1 test\)", result)
            or "FAILURES" in result
            or "INSTRUMENTATION_FAILED" in result
        ):
            raise RuntimeError(
                "instrumentation did not report exactly one passing test"
            )
except Stopped as stop:
    code = stop.code
except Exception as error:
    print(str(error), file=log, flush=True)
    code = 1
finally:
    for sig in (signal.SIGTERM, signal.SIGINT, signal.SIGHUP):
        signal.signal(sig, signal.SIG_IGN)
    cleanup()
    if device_owned:
        # Keep the serial lock until remote instrumentation and our reverse are gone.
        end = time.monotonic() + 20
        actions = [
            ["shell", "am", "force-stop", pkg + ".test"],
            ["shell", "am", "force-stop", pkg],
        ]
        if reverse_owned:
            actions.append(["reverse", "--remove", f"tcp:{args.reverse}"])
        for action in actions:
            try:
                run(adb + action)
            except Exception as error:
                cleanup_errors.append(str(error))
        cleanup()
    remaining = sorted(children(os.getpid()))
    for fd in locks:
        os.close(fd)
    if remaining or cleanup_errors:
        code = code or 1
    head = subprocess.run(
        ["git", "rev-parse", "HEAD"],
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        text=True,
        timeout=2,
    ).stdout.strip()
    metadata = dict(
        head=head or None,
        command=command,
        filter=args.filter,
        kind=args.kind,
        device_package=pkg if args.kind == "device" else None,
        deadline=args.deadline,
        exit_code=code,
        elapsed_seconds=round(time.monotonic() - started, 3),
        live_descendants=remaining,
        cleanup_errors=cleanup_errors,
    )
    (evidence / "result.json").write_text(json.dumps(metadata, indent=2) + "\n")
    log.seek(0)
    print(log.read(), end="")
    print(json.dumps(metadata))
    print("evidence=" + str(evidence))
sys.exit(code)
