"""Install the published signed stable APK and upgrade without uninstall on a fresh emulator.
Only synthetic records; no network credentials, paid requests or microphone tests."""
import json
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = 'ai.dreibus.lanalive.stablevoice'
BASE = Path('/tmp/lana-baseline')
NEW = Path('/tmp/lana-delivery')
report = {'checks': [], 'samsung_tested': False, 'live_connection_tested': False}
def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, timeout=120)
def mark(name):
    report['checks'].append(name)
    (NEW/'emulator-migration.json').write_text(json.dumps(report,indent=2))
    print('PASS:',name,flush=True)
def version():
    return int(re.search(r'\bversionCode=(\d+)',adb('shell','dumpsys','package',PACKAGE))[1])
def uid():
    return re.search(r'\buserId=(\d+)',adb('shell','dumpsys','package',PACKAGE))[1]
def launch():
    adb('shell','am','force-stop',PACKAGE)
    adb('shell','am','start','-W','-n',PACKAGE+'/ai.dreibus.lanalive.MainActivity')
def find(text=None,desc=None):
    for _ in range(10):
        try:
            adb('shell','uiautomator','dump','/sdcard/lana-update.xml')
            tree = ET.fromstring(adb('shell','cat','/sdcard/lana-update.xml'))
            for node in tree.iter('node'):
                if node.get('package') != PACKAGE: continue
                if (text is not None and node.get('text','').casefold()==text.casefold()) or (desc is not None and node.get('content-desc')==desc):
                    return node
        except (subprocess.CalledProcessError, ET.ParseError):
            pass
        time.sleep(1)
    raise AssertionError('Missing control: '+str(text or desc))
def tap(text=None,desc=None):
    node=find(text,desc)
    x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get('bounds')))
    adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
def add(tab,field,value,button):
    tap(desc='workspace_tab_'+str(tab)); tap(desc=field)
    adb('shell','input','text',value); adb('shell','input','keyevent','4')
    tap(text=button); find(text=value)

def main():
    old_manifest=json.loads((BASE/'lana-update.json').read_text())
    pair=json.loads((NEW/'update-compatibility.json').read_text())
    assert pair['release_precheck_passed']
    assert PACKAGE==old_manifest['package']==pair['candidate']['package']
    mark('01_verified_signed_pair')
    adb('shell','input','keyevent','82')
    assert 'Success' in adb('install',str(BASE/'LANA-STABLE-VOICE.apk'))
    assert version()==old_manifest['versionCode']
    baseline_uid=uid()
    mark('02_published_baseline_installed')
    launch(); find(desc='workspace_tab_0')
    mark('03_baseline_launch')
    add(1,'workspace_task_input','LANA_UPGRADE_TASK','Добавить задачу')
    tap(text='Отметить выполненной'); find(text='✓ LANA_UPGRADE_TASK')
    mark('04_synthetic_task_created')
    add(2,'workspace_note_input','LANA_UPGRADE_NOTE','Сохранить заметку')
    tap(desc='memory_consent_0')
    assert find(desc='memory_consent_0').get('checked')=='true'
    mark('05_synthetic_note_and_consent_created')
    launch()
    tap(desc='workspace_tab_1'); find(text='✓ LANA_UPGRADE_TASK')
    tap(desc='workspace_tab_2'); find(text='LANA_UPGRADE_NOTE')
    assert find(desc='memory_consent_0').get('checked')=='false'
    mark('06_baseline_persistence_and_consent_reset')
    adb('shell','am','force-stop',PACKAGE)
    assert 'Success' in adb('install','-r',str(NEW/'LANA-STABLE-VOICE.apk'))
    assert version()==pair['candidate']['version_code']>old_manifest['versionCode']
    assert uid()==baseline_uid
    mark('07_in_place_upgrade_same_uid_and_new_version')
    launch(); find(desc='workspace_tab_0')
    tap(desc='workspace_tab_1'); find(text='✓ LANA_UPGRADE_TASK')
    mark('08_completed_task_preserved')
    tap(desc='workspace_tab_2'); find(text='LANA_UPGRADE_NOTE')
    assert find(desc='memory_consent_0').get('checked')=='false'
    mark('09_note_preserved_without_silent_consent')
    launch(); tap(desc='workspace_tab_2'); find(text='LANA_UPGRADE_NOTE')
    tap(desc='workspace_tab_0'); find(text='НАША ПЕРЕПИСКА')
    mark('10_restart_and_dialogue_ui')
    assert len(report['checks'])==10

if __name__=='__main__':
    main()
