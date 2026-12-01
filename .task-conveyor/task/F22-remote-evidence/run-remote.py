import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
import hashlib

def public_log(value):
    lines=[]
    inventory=False
    for line in value.splitlines():
        if line.startswith('+ '):
            inventory=' shell ps -A' in line
            lines.append(line)
            if inventory:lines.append('[Unrelated process inventory omitted; private raw runner output retained locally.]')
        elif not inventory:lines.append(line)
    return '\n'.join(lines).replace(os.environ['ANDROID_SERIAL'],'<serial>')+'\n'

method = sys.argv[1]
assert method.startswith('app.iptvplayer.') and '#' in method
label = method.split('.')[-1].replace('#', '-')
base = Path('.task-conveyor/task/F22-remote-evidence') / (label + '-' + str(int(time.time())))
base.mkdir(parents=True)
apks=[]
for path in ['app-tv/build/outputs/apk/uiTest/app-tv-uiTest.apk','app-tv/build/outputs/apk/androidTest/uiTest/app-tv-uiTest-androidTest.apk']:
    apks.append({'path':path,'sha256':hashlib.sha256(Path(path).read_bytes()).hexdigest()})
(base/'apks.json').write_text(json.dumps(apks,indent=2)+'\n')
adb = ['/home/divarion_d/Android/Sdk/platform-tools/adb', '-s', os.environ['ANDROID_SERIAL']]
identity={key:subprocess.check_output(adb+['shell','getprop',key],text=True).strip() for key in ['ro.product.model','ro.build.version.sdk','ro.build.version.release']}
identity.update(mode='phone-forced-tv', input='programmatic Android keys; no physical remote')
(base/'device.json').write_text(json.dumps(identity,indent=2)+'\n')
server = logcat = None
def stop(proc):
    if proc is not None:
        proc.terminate()
        try: proc.wait(timeout=8)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=3)
try:
    with (base / 'server.log').open('w') as stream:
        server = subprocess.Popen([sys.executable, 'tools/media-test-server.py', '--bind', '127.0.0.1', '--port', '8765', '--directory', '.gradle/f22-remote-media'], stdout=stream, stderr=subprocess.STDOUT)
    for _ in range(50):
        if server.poll() is not None: raise RuntimeError('Owned fixture server exited')
        try:
            with socket.create_connection(('127.0.0.1',8765),timeout=.2): break
        except OSError: time.sleep(.1)
    else: raise RuntimeError('Owned fixture server not ready')
    with (base / 'device.log').open('w') as stream:
        logcat = subprocess.Popen(adb + ['logcat','-T','1','-v','threadtime','F22Remote:I','F29:I','AndroidRuntime:E','*:S'], stdout=stream, stderr=subprocess.STDOUT)
    before = set(Path('.gradle/scoped-check').glob('run-*'))
    result = subprocess.run(['tools/run-scoped-check.sh','--kind','device','--deadline','280','--filter',method,'--mode','phone-forced-tv','--reverse','8765'], stdout=subprocess.PIPE, stderr=subprocess.STDOUT,text=True,timeout=320)
    safe_output=public_log(result.stdout)
    (base / 'instrumentation.log').write_text(safe_output)
    created = set(Path('.gradle/scoped-check').glob('run-*')) - before
    assert len(created)==1, created
    run = created.pop()
    meta = json.loads((run/'result.json').read_text())
    executed='INSTRUMENTATION_STATUS: test=' in result.stdout
    (base/'outcome.json').write_text(json.dumps({'executed':executed,'setup_error':not executed,'pass':result.returncode==0,'skipped':0},indent=2)+'\n')
    shutil.copyfile(run/'result.json',base/'result.json')
    suite=ET.Element('testsuite',name=method.split('#')[0], tests='1',failures=str(int(result.returncode!=0)),errors='0',skipped='0')
    test=ET.SubElement(suite,'testcase',classname=method.split('#')[0],name=method.split('#')[1],time=str(meta['elapsed_seconds']))
    if result.returncode: ET.SubElement(test,'failure',message='See raw instrumentation status; setup and assertion failures are distinguished in report').text=safe_output
    ET.ElementTree(suite).write(base/('junit.xml' if executed else 'setup-error.xml'),encoding='utf-8',xml_declaration=True)
    archive = subprocess.run(adb+['exec-out','run-as','io.github.divarion_d.fervotv.uitest','tar','-c','files/remote-acceptance'],stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=15)
    if archive.returncode==0:
        import io,tarfile
        with tarfile.open(fileobj=io.BytesIO(archive.stdout)) as tar:
            for entry in tar.getmembers():
                if entry.isfile():
                    parts=Path(entry.name).parts
                    assert parts[:2]==('files','remote-acceptance') and '..' not in parts
                    if len(parts)<4 or parts[2]!=method.split('#')[1]: continue
                    target=base/'checkpoints'/Path(*parts[2:]);target.parent.mkdir(parents=True,exist_ok=True)
                    target.write_bytes(tar.extractfile(entry).read())
    else: (base/'checkpoint-setup.txt').write_bytes(archive.stderr)
    cleanup={}
    for name,args in [('pids',['shell','pidof','io.github.divarion_d.fervotv.uitest','io.github.divarion_d.fervotv.uitest.test']),('reverse',['reverse','--list'])]:
        r=subprocess.run(adb+args,stdout=subprocess.PIPE,text=True,timeout=10);cleanup[name]=r.stdout.strip()
    (base/'remote-cleanup.json').write_text(json.dumps(cleanup,indent=2)+'\n')
    print(json.dumps({'method':method,'exit':result.returncode,'runner':str(run),'evidence':str(base),'elapsed':meta['elapsed_seconds'],'cleanup':cleanup}))
finally:
    stop(logcat)
    stop(server)
    (base/'server-cleanup.json').write_text(json.dumps({'server_exit':server.returncode if server else None,'logcat_exit':logcat.returncode if logcat else None})+'\n')
sys.exit(result.returncode)
