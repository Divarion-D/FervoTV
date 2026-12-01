from pathlib import Path
import json, re, shutil, xml.etree.ElementTree as ET

root=Path('.task-conveyor/task/F22-remote-evidence')
records=[]
for path in sorted(root.glob('*/result.json'),key=lambda p:int(p.parent.name.rsplit('-',1)[1])):
    folder=path.parent
    result=json.loads(path.read_text())
    raw=(folder/'instrumentation.log').read_text()
    # Keep unrelated process inventories in the private runner log, not the published evidence.
    clean=[]; inventory=False
    for line in raw.splitlines():
        if line.startswith('+ '):
            inventory=' shell ps -A' in line
            clean.append(line.replace('083572527Q002382','<serial>'))
            if inventory:clean.append('[Unrelated process inventory omitted; private raw runner output retained locally.]')
        elif not inventory:clean.append(line.replace('083572527Q002382','<serial>'))
    safe='\n'.join(clean)+'\n'
    (folder/'instrumentation.log').write_text(safe)
    executed='INSTRUMENTATION_STATUS: test=' in raw
    skipped=executed and 'INSTRUMENTATION_STATUS_CODE: -3' in raw
    status='SETUP ERROR' if not executed else ('SKIP' if skipped else ('PASS' if result['exit_code']==0 else 'FAIL'))
    stack=re.search(r'INSTRUMENTATION_STATUS: stack=([^\n]+)',raw)
    time=re.search(r'\bTime: ([\d.,]+)',raw)
    runner=re.findall(r'evidence=([^\n]+)',raw)
    item={'method':result['filter'],'outcome':status,'executed':executed,'skipped':skipped,'runner_seconds':result['elapsed_seconds'],
          'native_test_seconds':float(time[1].replace(',','.')) if time else None,'detail':stack[1] if stack else '',
          'evidence':str(folder.relative_to(root)),'runner':runner[-1] if runner else None,'live_descendants':result['live_descendants'],'cleanup_errors':result['cleanup_errors']}
    (folder/'outcome.json').write_text(json.dumps(item,indent=2,ensure_ascii=False)+'\n')
    suite=ET.Element('testsuite',name=result['filter'].split('#')[0],tests=str(int(executed)),failures=str(int(status=='FAIL')),errors='0',skipped=str(int(skipped)))
    if executed:
        case=ET.SubElement(suite,'testcase',classname=result['filter'].split('#')[0],name=result['filter'].split('#')[1],time=str(item['native_test_seconds'] or 0))
        if status=='FAIL':ET.SubElement(case,'failure',message=item['detail']).text=safe
        if skipped:ET.SubElement(case,'skipped')
        ET.ElementTree(suite).write(folder/'junit.xml',encoding='utf-8',xml_declaration=True)
    else:
        # A failed install executed zero methods; there is no native test result to convert.
        for name in ['junit.xml','setup-error.xml']:
            if (folder/name).exists():(folder/name).unlink()
    own=result['filter'].split('#')[1]
    if (folder/'checkpoints').exists():
        for child in (folder/'checkpoints').iterdir():
            if child.is_dir() and child.name!=own:shutil.rmtree(child) # duplicate copies; originals remain in their own method evidence
    records.append(item)
latest={}
for r in records:
    if r['executed']:latest[r['method']]=r
totals={s:sum(r['outcome']==s for r in records) for s in ['PASS','FAIL','SKIP','SETUP ERROR']}
summary={'device':'TECNO CH6i / Android 13 / API33','mode':'phone-forced-tv','input':'programmatic Android keys; no physical TV/remote',
         'all_attempts':totals,'runtime_methods':sum(r['executed'] for r in records),'latest_by_method':latest,'attempts':records}
(root/'summary.json').write_text(json.dumps(summary,indent=2,ensure_ascii=False)+'\n')
rows=['| Метод | Итог | Runner, с | Evidence |','| --- | --- | ---: | --- |']
for r in latest.values():rows.append(f"| `{r['method'].removeprefix('app.iptvplayer.')}` | {r['outcome']} | {r['runner_seconds']} | [{r['evidence']}](F22-remote-evidence/{r['evidence']}/outcome.json) |")
(root/'latest-table.md').write_text('\n'.join(rows)+'\n')
print(json.dumps({'all_attempts':totals,'runtime_methods':summary['runtime_methods'],'latest':{s:sum(r['outcome']==s for r in latest.values()) for s in ['PASS','FAIL','SKIP']}},ensure_ascii=False))
