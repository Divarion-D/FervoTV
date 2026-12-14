#!/usr/bin/env python3
"""Check the five synthetic snapshots from run_profile.py; exit 1 on loss or stale reads."""
import argparse
from copy import deepcopy
import json
from pathlib import Path

PACKAGE = "io.github.divarion_d.fervotv.uitest.upgrade74"
ROOT = "https://example.invalid/upgrade74"
PHASES = ("before", "upgraded", "web-edited", "compose", "restarted")
DOMAINS = {"sources", "settings", "favorites", "positions", "order", "catalog", "library",
           "episodes", "otherPreferences", "sentinel"}


def expected_edit(profile):
    expected = deepcopy(profile)
    primary = expected["sources"]["primaryId"]
    entry = next(row for row in expected["sources"]["entries"] if row["id"] == primary)
    entry.update(name="After source", label="WEB")
    expected["favorites"]["live"] = [{"ckey": ROOT + "/b.ts", "favorite": 0}]
    expected["settings"]["playerVolume"] = 40
    positions = {ROOT + "/movie.mp4": 55_000, ROOT + "/episode.mp4": 25_000}
    for row in expected["positions"]:
        row["position"] = positions[row["vkey"]]
    return expected


def check(snapshots):
    errors = []
    before = snapshots["before"]
    identity, profile = before["identity"], before["profile"]
    if (identity["applicationId"] != PACKAGE or identity["uid"] <= 0 or
            not identity["certificateSha256"] or not identity["dataDir"].endswith("/" + PACKAGE) or
            identity["database"] != identity["dataDir"] + "/databases/fervo.db"):
        errors.append("baseline: invalid isolated package identity")
    if (set(profile) != DOMAINS or len(profile["sources"]["entries"]) != 2 or
            len(profile["catalog"]) != 3 or len(profile["library"]) != 2 or
            len(profile["episodes"]) != 1 or len(profile["order"]) != 2 or
            len(profile["positions"]) != 2 or profile["settings"]["playerVolume"] != 65 or
            profile["favorites"]["live"] != [{"ckey": ROOT + "/a.ts", "favorite": 0}] or
            profile["favorites"]["vod"] != [{"vkey": ROOT + "/movie.mp4", "favorite": 0}] or
            profile["sentinel"] != "FERVOTV-74"):
        errors.append("baseline: incomplete synthetic profile")
    if {row["vkey"]: row["position"] for row in profile["positions"]} != {
            ROOT + "/movie.mp4": 30_000, ROOT + "/episode.mp4": 15_000}:
        errors.append("baseline: missing movie/episode resume points")
    expected = expected_edit(profile)
    for phase in PHASES:
        actual = snapshots[phase]
        if actual["identity"] != identity:
            errors.append(phase + ": applicationId/certificate/UID/storage identity changed")
        if actual["webEnabled"] is not (phase != "before"):
            errors.append(phase + ": wrong APK web flag")
        if actual["versionCode"] != (6 if phase == "before" else 7):
            errors.append(phase + ": wrong installed APK version")
        wanted = profile if phase in ("before", "upgraded") else expected
        if set(actual["profile"]) != DOMAINS:
            errors.append(phase + ": profile domains changed")
        for domain in DOMAINS | set(actual["profile"]):
            if domain not in actual["profile"] or actual["profile"].get(domain) != wanted.get(domain):
                errors.append(phase + ": " + domain + " differs")
    return {"status": "FAIL" if errors else "PASS", "phases": list(PHASES), "errors": errors}


def check_cold_resume(before, after):
    errors = []
    if (before.get("mode") not in ("phone", "phone-forced-tv") or
            type(before.get("pid")) is not int or before["pid"] <= 0 or
            type(after.get("pid")) is not int or after["pid"] <= 0 or after["pid"] == before["pid"]):
        errors.append("expected two different phone test processes")
    if (not isinstance(before.get("sourceId"), str) or not before["sourceId"] or
            before.get("volume") != 40 or before.get("movieFavorite") is not True or
            type(before.get("positionMs")) is not int or not 24_000 <= before["positionMs"] <= 30_000):
        errors.append("incomplete synthetic baseline")
    for key in ("mode", "sourceId", "volume", "movieFavorite", "positionMs"):
        if key not in before or after.get(key) != before[key]:
            errors.append("cold restart changed " + key)
    if (after.get("status") != "PASS" or not isinstance(after.get("resumedPositionMs"), int) or
            not isinstance(before.get("positionMs"), int) or after["resumedPositionMs"] < before["positionMs"]):
        errors.append("VOD did not resume from the saved position")
    return {"status": "FAIL" if errors else "PASS", "errors": errors}


def self_test():
    profile = {key: {} for key in DOMAINS}
    profile.update(sources={"primaryId": "one", "entries": [{"id": "one", "name": "Before source"}, {"id": "two"}]},
                   favorites={"live": [{"ckey": ROOT + "/a.ts", "favorite": 0}],
                              "vod": [{"vkey": ROOT + "/movie.mp4", "favorite": 0}]},
                   settings={"playerVolume": 65}, sentinel="FERVOTV-74", catalog=[1, 2, 3], library=[1, 2],
                   episodes=[1], order=[1, 2], positions=[{"vkey": ROOT + "/movie.mp4", "position": 30_000},
                                                        {"vkey": ROOT + "/episode.mp4", "position": 15_000}])
    identity = {"applicationId": PACKAGE, "uid": 12345, "certificateSha256": ["test"],
                "dataDir": "/data/user/0/" + PACKAGE, "database": "/data/user/0/" + PACKAGE + "/databases/fervo.db"}
    snapshots = {phase: {"identity": deepcopy(identity), "webEnabled": phase != "before", "versionCode": 6 if phase == "before" else 7,
                        "profile": deepcopy(profile) if phase in ("before", "upgraded") else expected_edit(profile)}
                 for phase in PHASES}
    assert check(snapshots)["status"] == "PASS"
    count = 1
    for phase in PHASES[1:]:
        for domain in DOMAINS:
            broken = deepcopy(snapshots)
            broken[phase]["profile"].pop(domain)
            assert check(broken)["status"] == "FAIL", (phase, domain)
            count += 1
        for field in identity:
            broken = deepcopy(snapshots)
            broken[phase]["identity"][field] = None
            assert check(broken)["status"] == "FAIL", (phase, field)
            count += 1
        broken = deepcopy(snapshots)
        broken[phase]["versionCode"] = 6
        assert check(broken)["status"] == "FAIL", phase
        count += 1
        broken = deepcopy(snapshots)
        broken[phase]["profile"] = deepcopy(profile)
        if phase != "upgraded":
            assert check(broken)["status"] == "FAIL", phase
            count += 1
    before = {"mode": "phone", "pid": 101, "sourceId": "synthetic", "volume": 40,
              "movieFavorite": True, "positionMs": 25_000}
    after = dict(before, pid=202, resumedPositionMs=25_500, status="PASS")
    assert check_cold_resume(before, after)["status"] == "PASS"
    count += 1
    for patch in ({"pid": 101}, {"movieFavorite": False}, {"resumedPositionMs": 0}, {"sourceId": "other"}, {"status": "FAIL"}):
        assert check_cold_resume(before, dict(after, **patch))["status"] == "FAIL", patch
        count += 1
    for patch in ({"positionMs": "25000"}, {"sourceId": True}):
        assert check_cold_resume(dict(before, **patch), dict(after, **patch))["status"] == "FAIL", patch
        count += 1
    print(json.dumps({"status": "PASS", "self_checks": count}))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", nargs="?", type=Path, help="directory with <phase>.json snapshots")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    if args.directory is None:
        parser.error("provide a snapshot directory or --self-test")
    try:
        result = check({phase: json.loads((args.directory / (phase + ".json")).read_text()) for phase in PHASES})
    except (OSError, ValueError, KeyError, TypeError, StopIteration) as error:
        result = {"status": "NOT_CHECKED", "reason": str(error)}
    print(json.dumps(result, indent=2))
    return 0 if result["status"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
