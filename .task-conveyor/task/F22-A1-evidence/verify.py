"""Run from the repository root; validates evidence, not application behaviour."""
from pathlib import Path
import hashlib
import json
import subprocess
import xml.etree.ElementTree as ET

root = Path(__file__).parent
summary = json.loads((root / 'summary.json').read_text())
counts = dict(PASS=0, FAIL=0, SKIP=0)
for run in summary['runs']:
    stage = root / run['stage']
    metadata = json.loads((stage / 'result.json').read_text())
    assert metadata == run['runner']
    assert metadata['live_descendants'] == [] and metadata['cleanup_errors'] == []
    assert metadata['deadline'] == 720
    cases = {}
    for path in stage.glob('TEST-*.xml'):
        suite = ET.parse(path).getroot()
        assert suite.attrib['errors'] == '0' and suite.attrib['skipped'] == '0'
        for case in suite.findall('testcase'):
            cases[case.attrib['classname'] + '#' + case.attrib['name']] = 'FAIL' if case.find('failure') is not None else 'PASS'
    assert cases == {r['method']: r['outcome'] for r in run['tests']}
    for result in cases.values():
        counts[result] += 1
assert counts == summary['runtime_counts'] == dict(PASS=10, FAIL=8, SKIP=0)
assert summary['current_counts'] == dict(PASS=8, FAIL=1, SKIP=0)
assert len(summary['current_by_method']) == 9
for path, digest in summary['source_sha256'].items():
    assert hashlib.sha256(Path(path).read_bytes()).hexdigest() == digest, path
for path in ['app-tv/src/main/java/app/iptvplayer/ui/NowPlaying.kt', 'app-tv/src/main/java/app/iptvplayer/ui/VodPlayer.kt', 'app-tv/src/main/java/app/iptvplayer/ui/PlayerTools.kt']:
    assert Path(path).read_bytes() == subprocess.check_output(['git', 'show', summary['base_head'] + ':' + path])
for stage in ['fixture-regression', 'settled-clock-regression']:
    for layout in ['portrait', 'landscape', 'television']:
        trace = (root / stage / 'checkpoints' / f'player-{layout}-lifecycle.txt').read_text()
        assert 'play afterPaused=false' in trace and 'pause beforePaused=false' in trace
        assert 'after-ok sessionPaused=true enginePaused=true' in trace
    journal = (root / stage / 'checkpoints/input-mode.txt').read_text()
    assert journal.count('keyboard=true configuredTouch=false') == journal.count('restoredTouch=true')
line = '- Решение владельца: дополнительная доработка F30 сверх прежнего лимита'
human = Path('.task-conveyor/task/HUMAN.md').read_text()
previous = ''.join(line + '\n' if item.startswith(line) else item for item in human.splitlines(keepends=True))
assert hashlib.sha256(previous.encode()).hexdigest() == '3b1ca1aa7780acc07e070786058746d70df8bf2571220f3560e1b3ae099618d1'
print(json.dumps({'artifact_audit': 'PASS', 'runtime': counts, 'current': summary['current_counts'], 'HUMAN_history': 'preserved'}))
