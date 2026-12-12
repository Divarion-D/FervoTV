"""Run against the isolated, installed debug pilot and the loopback fixture server."""
import argparse
import io
import json
import os
import re
import subprocess
import time
from urllib.request import urlopen

from PIL import Image, ImageChops, ImageStat
from websockets.sync.client import connect

PACKAGE = "io.github.divarion_d.fervotv.uipilot.debug"
ACTIVITY = PACKAGE + "/app.iptvplayer.pilot.PilotActivity"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--touch", action="store_true", help="Use actual taps for selection; otherwise use D-pad.")
    args = parser.parse_args()
    base = [os.environ.get("ADB", "adb"), "-s", args.serial]

    def adb(*command):
        return subprocess.check_output(base + list(command), timeout=15)

    def shell(*command):
        return adb("shell", *command).decode().strip()

    launch = []
    bounds = None
    def start():
        nonlocal bounds
        shell("input", "keyevent", "KEYCODE_WAKEUP")
        started = shell("am", "start", "-W", "-n", ACTIVITY)
        launch.append([line for line in started.splitlines() if line.startswith(("TotalTime:", "WaitTime:"))])
        pid = shell("pidof", PACKAGE)
        assert pid.isdecimal(), pid
        def activity_bounds():
            for line in shell("dumpsys", "input").splitlines():
                if ACTIVITY + "'" in line and f"ownerPid={pid}," in line:
                    found = re.search(r" frame=\[(\d+),(\d+)\]\[(\d+),(\d+)\]", line)
                    if found:
                        return tuple(map(int, found.groups()))
            return None
        bounds = until(activity_bounds)
        return adb("forward", "tcp:0", "localabstract:webview_devtools_remote_" + pid).decode().strip()

    def until(check, timeout=18):
        end = time.monotonic() + timeout
        last = None
        while time.monotonic() < end:
            last = check()
            if last:
                return last
            time.sleep(.15)
        raise AssertionError(f"condition timed out; last={last}")

    def page(port):
        def target():
            try:
                with urlopen(f"http://127.0.0.1:{port}/json/list", timeout=1) as r:
                    return next((p["webSocketDebuggerUrl"] for p in json.load(r)
                                 if p.get("url") == "https://appassets.androidplatform.net/index.html"), None)
            except OSError:
                return None
        nonlocal bounds
        ws = connect(until(target), proxy=None, open_timeout=5)
        width, height = evaluate(ws, "[innerWidth*devicePixelRatio,innerHeight*devicePixelRatio]")
        x, y = bounds[:2]
        bounds = x, y, x + round(width), y + round(height)
        return ws

    def evaluate(ws, expression):
        ws.send(json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {
            "expression": expression, "returnByValue": True, "awaitPromise": True}}))
        while True:
            result = json.loads(ws.recv(timeout=16))
            if result.get("id") == 1:
                assert "exceptionDetails" not in result["result"], result["result"]
                return result["result"]["result"].get("value")

    def snapshot(ws):
        return evaluate(ws, """(async () => ({s:await Pilot.call('player.state'),
            focus:document.activeElement.id, full:document.getElementById('catalog').hidden,
            scroll:document.getElementById('catalog').scrollTop}))()""")

    def expect(ws, ref, full, ms=0):
        def match():
            snap = snapshot(ws)
            state = snap["s"]
            assert state["error"] is None, snap
            return snap if (state["ref"] == ref and snap["full"] == full
                            and state["positionMs"] >= ms and not state["buffering"]) else None
        return until(match)

    def click(ws, button, *remote_keys):
        if not args.touch:
            for key in remote_keys:
                shell("input", "keyevent", str(key))
            return
        for _ in range(10):
            geometry = evaluate(ws, f"""(() => {{
                const r=document.getElementById({json.dumps(button)}).getBoundingClientRect();
                const list=document.getElementById('catalog').getBoundingClientRect();
                return [r.left+r.width/2,r.top+r.height/2,devicePixelRatio,list.top,innerHeight];
            }})()""")
            x, y, dpr, list_top, height = geometry
            if (button in ("seek", "pause", "switch", "back") or list_top+4 < y < height-50):
                shell("input", "tap", str(bounds[0] + round(x*dpr)), str(bounds[1] + round(y*dpr)))
                return
            top = bounds[1] + round((list_top + 15)*dpr)
            bottom = bounds[1] + round((list_top + (height-list_top)*.70)*dpr)
            start_y, end_y = (bottom, top) if y >= height-50 else (top, bottom)
            shell("input", "swipe", str(bounds[2]//2), str(start_y), str(bounds[2]//2), str(end_y), "300")
            time.sleep(.2)
        raise AssertionError(f"button {button} outside viewport; bounds={bounds}, geometry={geometry}")

    def activate_row(ws, ref):
        if not args.touch:
            route = evaluate(ws, """Array.from(document.querySelectorAll('#rows button'), b=>b.id)""")
            focus = evaluate(ws, "document.activeElement.id")
            distance = route.index(ref) - route.index(focus)
            for _ in range(abs(distance)):
                shell("input", "keyevent", "20" if distance > 0 else "19")
            until(lambda: evaluate(ws, "document.activeElement.id") == ref)
        before = time.monotonic()
        click(ws, ref, 23)
        return before

    def catalogue(ws):
        until(lambda: evaluate(ws, "document.querySelectorAll('#rows button').length>0"))
        rows = evaluate(ws, "Pilot.call('catalog.list')")
        return {r['title']:r['ref'] for r in rows}

    def video_delta(fullscreen=False):
        def frame():
            with Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))) as img:
                img = img.crop(bounds)
                w, h = img.size
                # Both the centered fullscreen image and the preview use a 16:9 video.
                y = .5 if fullscreen else .2
                vh = min(w * 9 / 16, h if fullscreen else h * .4)
                vw = vh * 16 / 9
                return img.crop((int(w/2-vw*.46), int(h*y-vh*.42), int(w/2+vw*.46), int(h*y+vh*.30))).convert("RGB")
        first = frame()
        time.sleep(.55)
        second = frame()
        assert min(ImageStat.Stat(second).stddev) > 20, "test pattern absent from video region"
        diff = sum(ImageStat.Stat(ImageChops.difference(first, second)).mean) / 3
        assert diff > .5, f"video region static, difference={diff:.3f}"
        return round(diff, 2)

    evidence = {"input": "touch" if args.touch else "D-pad", "launch": launch}
    shell("am", "force-stop", PACKAGE)
    port = None
    try:
        port = start()
        with page(port) as ws:
            refs = catalogue(ws)
            hls = refs["Test HLS"]
            ts_ref = refs["Test MPEG-TS AVC AAC"]
            vod_ref = refs["Test multi audio subtitles"]
            evidence["catalogRows"] = len(refs)
            assert evaluate(ws, "Pilot.call('hello').then(x=>x.engine)") == "media3"
            assert evaluate(ws, "Pilot.call('other').catch(e=>e.message)") == "UNSUPPORTED"
            assert evaluate(ws, "Pilot.call('player.open',{ref:'unknown'}).catch(e=>e.message)") == "INVALID"
            evaluate(ws, """document.addEventListener('click', e=>{
                if(e.target.dataset.kind) window.offsetOnClick=document.getElementById('catalog').scrollTop;
            }, true)""")
            started = activate_row(ws, hls)
            preview = expect(ws, hls, False, 400)
            evidence["previewPixels"] = video_delta()
            evidence["openToSecondSampleUpperMs"] = round((time.monotonic()-started)*1000)
            info = shell("dumpsys", "meminfo", "-s", PACKAGE)
            pss = re.search(r"TOTAL PSS:\s*([0-9,]+)", info)
            if pss:
                evidence["appPssKiB"] = int(pss.group(1).replace(",", ""))
            activate_row(ws, hls)
            full = expect(ws, hls, True, preview["s"]["positionMs"])
            evidence["fullPixels"] = video_delta(fullscreen=True)
            shell("input", "keyevent", "4")
            restored = expect(ws, hls, False, full["s"]["positionMs"])
            assert restored["focus"] == hls and preview["scroll"] == restored["scroll"], restored
            assert preview["s"]["generation"] == full["s"]["generation"] == restored["s"]["generation"]
            evidence["handoffMs"] = [s["s"]["positionMs"] for s in (preview, full, restored)]
            evidence["generation"] = restored["s"]["generation"]
            activate_row(ws, ts_ref)
            ts = expect(ws, ts_ref, False, 400)
            assert ts["s"]["generation"] == full["s"]["generation"] + 1
            evidence["tsPixels"] = video_delta()
            activate_row(ws, ts_ref)
            expect(ws, ts_ref, True)
            click(ws, "switch", 23)
            changed = expect(ws, hls, True, 400)
            assert changed["s"]["generation"] == ts["s"]["generation"] + 1
            shell("input", "keyevent", "4")
            restored = expect(ws, ts_ref, False)
            assert restored["focus"] == ts_ref
            activate_row(ws, vod_ref)
            vod = expect(ws, vod_ref, True, 400)
            if vod["s"]["positionMs"] > 20000:
                evaluate(ws, "Pilot.call('player.seek',{positionMs:1000})")
                vod = expect(ws, vod_ref, True, 900)
            click(ws, "seek", 23)
            later = expect(ws, vod_ref, True, vod["s"]["positionMs"] + 4500)
            click(ws, "pause", 22, 23)
            until(lambda: snapshot(ws)["s"]["paused"])
            click(ws, "pause", 23)
            until(lambda: not snapshot(ws)["s"]["paused"])
            shell("input", "keyevent", "4")
            until(lambda: evaluate(ws, "document.activeElement.id") == vod_ref)
            evidence["restoredScrollPx"] = evaluate(ws, "document.getElementById('catalog').scrollTop")
            expected_offset = evaluate(ws, "window.offsetOnClick")
            assert abs(evidence["restoredScrollPx"]-expected_offset) <= 1, (evidence, expected_offset)
            def log_positions(pattern):
                pid = shell("pidof", PACKAGE)
                log = adb("logcat", "--pid=" + pid, "-d", "-s", "FervoWebPilot:I").decode()
                return [int(value) for value in re.findall(pattern, log)]
            saved = log_positions(rf"saved ref={vod_ref} pos=(\d+)")[-1]
            assert abs(saved - later["s"]["positionMs"]) < 4000
        adb("forward", "--remove", "tcp:" + port)
        port = None
        shell("am", "force-stop", PACKAGE)
        port = start()
        with page(port) as ws:
            assert catalogue(ws) == refs
            activate_row(ws, vod_ref)
            resumed = expect(ws, vod_ref, True, saved - 1500)
            assert abs(resumed["s"]["positionMs"] - saved) < 4000, (saved, resumed)
            reopened = log_positions(rf"open ref={vod_ref} generation=\d+ start=(\d+)")[-1]
            assert reopened == saved, (saved, reopened)
            evidence["vodSavedStartPlayingMs"] = [saved, reopened, resumed["s"]["positionMs"]]
            shell("input", "keyevent", "4")
            until(lambda: evaluate(ws, "document.activeElement.id") == vod_ref)
        print(json.dumps(evidence, ensure_ascii=False))
    finally:
        if port:
            adb("forward", "--remove", "tcp:" + port)
        shell("am", "force-stop", PACKAGE)


if __name__ == "__main__":
    main()
