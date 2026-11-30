#!/usr/bin/env python3
"""Generate ONE bounded input, never media or a whole matrix.

small/medium/large produce mixed M3U (100/1000/100000 live,
150/1500/150000 movies); epg produces gzip XMLTV >=300 MB *uncompressed*
(EPG-003, docs/spec/12-epg.md). Both sizes are printed as JSON.
Copy just this file into .uitest files/catalog-performance/input with run-as.
Run matching CatalogPerformanceUiTest method, small then medium then large;
epg is separate and requires small PASS. Remove host input after collecting evidence.
"""
import argparse
import gzip
import json
import signal
from pathlib import Path
import shutil
import time
from datetime import datetime, timezone, timedelta

STAGES = {'small': (100, 150), 'medium': (1000, 1500), 'large': (100000, 150000)}


def m3u(channels, movies):
    yield b'#EXTM3U\n'
    for kind, count in (('live', channels), ('movie', movies)):
        for i in range(count):
            yield (f'#EXTINF:-1 type="{kind}" tvg-id="ch{i}" group-title="Group {i % 40}",'
                   f'{kind} {i} needle{i % 20}\nhttp://127.0.0.1/{kind}/{i}.ts\n').encode()


def xmltv(target, now):
    """One bounded record in memory, matched 400 channels, within the retention window."""
    header = b'<?xml version="1.0" encoding="UTF-8"?><tv>\n'
    yield header
    size = len(header)
    for i in range(400):
        row = f'<channel id="ch{i}"><display-name>live {i}</display-name></channel>\n'.encode()
        yield row
        size += len(row)
    i = 0
    while size < target - len(b'</tv>\n'):
        start = now + timedelta(minutes=30 * (i // 400))
        stop = start + timedelta(minutes=30)
        row = (f'<programme channel="ch{i % 400}" start="{start:%Y%m%d%H%M%S} +0000" '
               f'stop="{stop:%Y%m%d%H%M%S} +0000"><title>Show {i}</title><desc>'
               + ('Synthetic guide description. ' * 128) + '</desc></programme>\n').encode()
        yield row
        size += len(row)
        i += 1
    yield b'</tv>\n'


def generate(stage, output, max_bytes=320_000_000, seconds=120, xml_bytes=300_000_000):
    if stage not in (*STAGES, 'epg') or min(max_bytes, seconds, xml_bytes) <= 0:
        raise ValueError('invalid stage or budget')
    if stage == 'epg' and xml_bytes + 8192 > max_bytes:
        raise ValueError('XML target exceeds budget')
    output = Path(output)
    # Exclusive creation: never overwrite inputs or user files.
    if shutil.disk_usage(output.parent).free < max_bytes + 64 * 1024 * 1024:
        raise RuntimeError('BLOCKED: insufficient free storage')
    deadline = time.monotonic() + seconds
    raw_bytes = 0
    with output.open('xb') as raw:
        try:
            stream = gzip.GzipFile(filename='', mode='wb', fileobj=raw, mtime=0) if stage == 'epg' else raw
            try:
                rows = xmltv(xml_bytes, datetime.now(timezone.utc).replace(microsecond=0)) if stage == 'epg' else m3u(*STAGES[stage])
                for row in rows:
                    if time.monotonic() >= deadline or raw_bytes + len(row) > max_bytes:
                        raise RuntimeError('BLOCKED: time/input budget exceeded')
                    stream.write(row)
                    raw_bytes += len(row)
                    if raw.tell() > max_bytes:
                        raise RuntimeError('BLOCKED: output budget exceeded')
            finally:
                if stream is not raw:
                    stream.close()
            if raw.tell() > max_bytes:
                raise RuntimeError('BLOCKED: output budget exceeded')
        except BaseException:
            output.unlink(missing_ok=True)
            raise
    return dict(stage=stage, unpacked_bytes=raw_bytes, stored_bytes=output.stat().st_size,
                max_bytes=max_bytes, seconds=seconds)


if __name__ == '__main__':
    def interrupted(signum, _frame):
        raise SystemExit(128 + signum)

    for sig in (signal.SIGINT, signal.SIGTERM):
        signal.signal(sig, interrupted)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', choices=[*STAGES, 'epg'])
    parser.add_argument('output', type=Path)
    parser.add_argument('--max-bytes', type=int, default=320_000_000)
    parser.add_argument('--seconds', type=int, default=120)
    args = parser.parse_args()
    print(json.dumps(generate(args.stage, args.output, args.max_bytes, args.seconds), sort_keys=True))
