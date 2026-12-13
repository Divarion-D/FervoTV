#!/usr/bin/env python3
"""Summarize one paired Compose/web capture. Missing evidence never passes a gate."""
import argparse
import json
import math
from pathlib import Path
import statistics


METRICS = ("cold_start_ms", "first_frame_ms", "input_frame_ms", "epg_frame_ms", "app_pss_kib")
CONTEXT = ("model", "api", "webview", "device_type", "mode", "apk_sha256", "profile", "source")


def stats(samples):
    if not isinstance(samples, list) or any(
        isinstance(v, bool) or not isinstance(v, (int, float)) or not math.isfinite(v) or v <= 0
        for v in samples
    ):
        raise ValueError("samples must be a list of positive finite numbers")
    if not samples:
        return None
    return dict(n=len(samples), median=statistics.median(samples), min=min(samples), max=max(samples),
                stdev=statistics.stdev(samples) if len(samples) > 1 else None)


def compare(capture):
    if not isinstance(capture, dict) or capture.get("schema") != 1:
        raise ValueError("schema must be 1")
    context = capture["context"]
    if not isinstance(context, dict) or any(not context.get(key) for key in CONTEXT):
        raise ValueError("incomplete device/build/profile/source context")
    routes = capture["routes"]
    if not isinstance(routes, dict) or set(routes) != {"compose", "web"} or any(not isinstance(v, dict) for v in routes.values()):
        raise ValueError("capture must contain exactly compose and web")
    thresholds = capture.get("thresholds", {})
    if not isinstance(thresholds, dict):
        raise ValueError("thresholds must be an object")
    rows = {}
    for metric in METRICS:
        base, web = (stats(routes[route].get(metric, [])) for route in ("compose", "web"))
        threshold = thresholds.get(metric)
        if threshold is not None and (isinstance(threshold, bool) or not isinstance(threshold, (int, float))
                                      or not math.isfinite(threshold) or threshold <= 0):
            raise ValueError("threshold must be null or a positive finite maximum")
        status = "NOT_MEASURED" if base is None or web is None else "OPEN_THRESHOLD"
        if base and web and threshold is not None:
            # shortcut: three samples only permit a diagnostic gate; hardware/product acceptance is separate.
            status = "INSUFFICIENT_REPEATS" if min(base["n"], web["n"]) < 3 else (
                "WITHIN_LIMIT" if max(base["max"], web["max"]) <= threshold else "OVER_LIMIT")
        rows[metric] = dict(compose=base, web=web, max_allowed=threshold, status=status,
                            web_delta_percent=(web["median"] / base["median"] - 1) * 100 if base and web else None)
    return dict(schema=1, context=context, synthetic=capture.get("synthetic", False),
                acceptance="NOT_ACCEPTED", metrics=rows,
                limitations=capture.get("limitations", []))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("capture", type=Path)
    args = parser.parse_args()
    try:
        result = compare(json.loads(args.capture.read_text()))
    except (OSError, ValueError, KeyError, TypeError) as error:
        parser.exit(2, f"Not compared: {error}\n")
    print(json.dumps(result, ensure_ascii=False, indent=2, allow_nan=False))


if __name__ == "__main__":
    main()
