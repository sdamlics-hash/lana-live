"""Build the 1117 project and add the dormant Claude module (Settings block: key entry and one test call).
Usage: python android_claude/prepare_claude.py OUT_DIR"""
from pathlib import Path
import shutil, subprocess, sys
ROOT = Path(__file__).resolve().parents[1]
out = Path(sys.argv[1]).resolve()
subprocess.run([sys.executable, str(ROOT / 'android_recovery/prepare_recovery.py'), str(out)], check=True)
src = out / 'app/src/main/java/ai/dreibus/lanalive'
tests = out / 'app/src/test/java/ai/dreibus/lanalive'
for name in ('LanaClaudeMessage.kt', 'LanaClaudeClient.kt', 'LanaClaudeBudget.kt', 'LanaClaudeKeyStore.kt', 'LanaClaudeSettings.kt'):
    assert not (src / name).exists(), name
    shutil.copyfile(ROOT / 'android_claude/src' / name, src / name)
for name in ('LanaClaudeMessageTest.kt', 'LanaClaudeClientTest.kt', 'LanaClaudeBudgetTest.kt'):
    shutil.copyfile(ROOT / 'android_claude/tests' / name, tests / name)
p = src / 'LanaMemoryTransfer.kt'
text = p.read_text()
anchor = '        offlineSetup.mount(panel)'
assert text.count(anchor) == 1, 'Unexpected anchor'
p.write_text(text.replace(anchor, anchor + '\n        LanaClaudeSettings(activity).mount(panel)'))
print('Claude module added and mounted in Settings:', out)
