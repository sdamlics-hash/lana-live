"""Build the 1117 project and add the dormant Claude module (Settings block: key entry and one test call).
Usage: python android_claude/prepare_claude.py OUT_DIR"""
from pathlib import Path
import shutil, subprocess, sys
ROOT = Path(__file__).resolve().parents[1]
out = Path(sys.argv[1]).resolve()
subprocess.run([sys.executable, str(ROOT / 'android_recovery/prepare_recovery.py'), str(out)], check=True)
src = out / 'app/src/main/java/ai/dreibus/lanalive'
tests = out / 'app/src/test/java/ai/dreibus/lanalive'
for name in ('LanaClaudeMessage.kt', 'LanaClaudeClient.kt', 'LanaClaudeBudget.kt', 'LanaClaudeKeyStore.kt', 'LanaClaudeSettings.kt', 'LanaBeepGuard.kt', 'LanaClaudeRoute.kt', 'LanaGptMessage.kt', 'LanaGptClient.kt', 'LanaGptSettings.kt', 'LanaAiLink.kt', 'LanaNotesPrompt.kt', 'LanaSmallTalk.kt', 'LanaFacts.kt', 'LanaSettingsChapters.kt', 'LanaProjectsSeed.kt', 'LanaFactsPanel.kt', 'LanaFactsMirror.kt', 'LanaAppIntent.kt', 'LanaAppActions.kt', 'LanaHandsService.kt', 'LanaInterrupt.kt', 'LanaLiveVoice.kt', 'LanaLiveButton.kt', 'LanaGoldVoice.kt', 'LanaForClaude.kt', 'LanaForClaudePanel.kt', 'LanaStopWords.kt', 'LanaStopEar.kt', 'LanaGoldLive.kt', 'LanaGoldLink.kt', 'LanaGoldConnect.kt', 'LanaBargeIn.kt', 'LanaVoicePick.kt', 'LanaVoicePicker.kt'):
    assert not (src / name).exists(), name
    shutil.copyfile(ROOT / 'android_claude/src' / name, src / name)
# Replace the presence view with the live-link version (status from real replies, stars only during requests).
assert (src / 'LanaPresenceView.kt').exists()
shutil.copyfile(ROOT / 'android_claude/src/LanaPresenceView.kt', src / 'LanaPresenceView.kt')
for name in ('LanaClaudeMessageTest.kt', 'LanaClaudeClientTest.kt', 'LanaClaudeBudgetTest.kt', 'LanaGptTest.kt', 'LanaClaudeRouteTest.kt', 'LanaAiLinkTest.kt', 'LanaNotesPromptTest.kt', 'LanaSmallTalkTest.kt', 'LanaFactsTest.kt', 'LanaSettingsChaptersTest.kt', 'LanaFactsMirrorTest.kt', 'LanaAppIntentTest.kt', 'LanaBrain1149Test.kt'):
    shutil.copyfile(ROOT / 'android_claude/tests' / name, tests / name)
p = src / 'LanaMemoryTransfer.kt'
text = p.read_text()
anchor = '        offlineSetup.mount(panel)'
assert text.count(anchor) == 1, 'Unexpected anchor'
p.write_text(text.replace(anchor, anchor + '\n        LanaClaudeSettings(activity).mount(panel)\n        LanaGptSettings(activity).mount(panel)'))
def change(name, old, new):
    f = src / name
    t = f.read_text()
    assert t.count(old) == 1, 'Unexpected anchor: ' + old[:80]
    f.write_text(t.replace(old, new))
# Silence the system recognizer start/stop beeps.
change('LanaServiceRecognizer.kt', '            recognizer!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {',
       '            LanaBeepGuard.mute(context)\n            recognizer!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {')
change('LanaServiceRecognizer.kt', '    private fun clearAttempt(destroy: Boolean, cancelCurrent: Boolean = true) {\n',
       '    private fun clearAttempt(destroy: Boolean, cancelCurrent: Boolean = true) {\n        LanaBeepGuard.releaseSoon()\n')
# Free questions: Claude first (key + budget), local model as fallback.
change('LanaRuntimeTransport.kt',
'''        return inference.ask(request.question,previous) { answer, error ->
            complete(answer?.let { LanaOfflineCore.checkedModelReply(request.question,it) },error)
        }''',
'''        return LanaClaudeRoute.ask(context,request.question,previous,complete,diagnostic) {
            inference.ask(request.question,previous) { answer, error ->
                complete(answer?.let { LanaOfflineCore.checkedModelReply(request.question,it) },error)
            }
        }''')
# Settings column regrouped into collapsible chapters (safe no-op if the layout differs).
change('LanaWorkspace.kt', '        LanaDialogueSettings.mount(activity,settings)\n        addPanel(settings)',
       '        LanaDialogueSettings.mount(activity,settings)\n        LanaSettingsChapters.apply(settings)\n        addPanel(settings)')

# 1141: visible typed-input text, thousands of tasks/notes instead of 100, facts list in the Memory tab.
change('LanaTypedDialogue.kt', '            hint = "Вопрос или команда текстом"\n',
       '            hint = "Вопрос или команда текстом"\n            setTextColor(android.graphics.Color.WHITE); setHintTextColor(android.graphics.Color.rgb(176, 176, 184))\n')
change('LanaWorkspace.kt', 'require(loadedTasks.length() <= 100 && loadedNotes.length() <= 100)',
       'require(loadedTasks.length() <= 5000 && loadedNotes.length() <= 5000)')
change('LanaWorkspace.kt', 'if (records.length() >= 100) { notice("Лимит — 100 записей в разделе."); return@button }',
       'if (records.length() >= 5000) { notice("Лимит — 5000 записей в разделе."); return@button }')
change('LanaLocalWorkspace.kt', 'require(tasks.length() <= 100 && notes.length() <= 100)',
       'require(tasks.length() <= 5000 && notes.length() <= 5000)')
change('LanaLocalWorkspace.kt', 'if (list.length() >= 100) return "В разделе уже сто записей. Новая запись не добавлена."',
       'if (list.length() >= 5000) return "В разделе уже пять тысяч записей. Новая запись не добавлена."')
change('LanaMemoryBackup.kt', 'require(tasks.length() <= 100 && notes.length() <= 100)',
       'require(tasks.length() <= 5000 && notes.length() <= 5000)')
change('LanaWorkspace.kt', '        if (!taskMode) addProjectFolder(panel)\n',
       '        if (!taskMode) addProjectFolder(panel)\n        if (!taskMode) LanaFactsPanel.addTo(activity, panel)\n')

# 1143: «Запомни: …» also becomes a fact; Team tab explained.
change('LanaLocalWorkspace.kt',
       'return save() ?: if (note != null) "Запомнила на этом планшете. Заметка не передаётся помощникам без твоего выбора." else "Задача сохранена на этом планшете."',
       'return save() ?: if (note != null) { if (LanaFactsMirror.add(note)) "Запомнила на этом планшете и добавила в факты, Сандик." else "Запомнила на этом планшете. Заметка не передаётся помощникам без твоего выбора." } else "Задача сохранена на этом планшете."')
change('LanaWorkspace.kt', '    fun mount(updateControl: View? = null) {\n        read()\n',
       '    fun mount(updateControl: View? = null) {\n        read()\n        LanaFactsMirror.install(activity)\n')
change('LanaWorkspace.kt', '        addPanel(team)\n',
       '        team.addView(text("Что такое «Команда». Здесь ты даёшь задание помощникам ИИ, а Лана показывает их ответы на проверку. Сейчас задания уходят помощнику ChatGPT через сервер. Claude отвечает в разговоре напрямую; в «Команду» его подключу в следующей версии. Gemini и бот GOLD пока не подключены. Сами по себе ответы ничего не выполняют: решаешь ты. Пример: «Передай команде задание: …»."), 0)\n        addPanel(team)\n')

# 1145: Lana opens and controls tablet apps by voice (alarm, timer, torch, volume, weather, maps, messages...).
manifest = out / 'app/src/main/AndroidManifest.xml'
m = manifest.read_text()
anchor = '<intent><action android:name="android.speech.RecognitionService" /></intent>'
assert m.count(anchor) == 1, 'Unexpected manifest queries'
m = m.replace(anchor, anchor + '\n        <intent><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent>')
anchor = '<uses-permission android:name="android.permission.CAMERA" />'
assert m.count(anchor) == 1
m = m.replace(anchor, anchor + '\n    <uses-permission android:name="com.android.alarm.permission.SET_ALARM" />')
manifest.write_text(m)
change('LanaTypedDialogue.kt', 'for (sample in listOf("Прочитай мои задачи", ',
       'for (sample in listOf("Что ты умеешь на планшете", "Включи фонарик", "Какая погода", "Поставь будильник на 7:00", "Таймер на 5 минут", "Сколько заряда", "Открой WhatsApp", "Маршрут до ", "Включи музыку", "Прочитай мои задачи", ')
change('LanaLocalWorkspace.kt', 'Команда работает через API-помощника; текущий чат ChatGPT, Claude и Manus не подключены."',
       'Команда работает через API-помощника; текущий чат ChatGPT, Claude и Manus не подключены. А ещё я управляю планшетом: спроси «что ты умеешь на планшете»."')
exec((ROOT / 'android_claude/patch_1147.py').read_text(encoding='utf-8'))
# 1149: remarks for Claude in the Memory tab; «передай Клоду …» goes to that list.
change('LanaWorkspace.kt', '        if (!taskMode) LanaFactsPanel.addTo(activity, panel)\n',
       '        if (!taskMode) LanaFactsPanel.addTo(activity, panel)\n        if (!taskMode) LanaForClaudePanel.addTo(activity, panel)\n')
change('LanaTeamVoice.kt', 'return "Claude и Manus пока не подключены к команде.',
       'return LanaForClaude.handle(null, words, emptyList(), "Сандик") ?: "Claude и Manus пока не подключены к команде.')
exec((ROOT / 'android_claude/patch_1151.py').read_text(encoding='utf-8'))
exec((ROOT / 'android_claude/patch_1155.py').read_text(encoding='utf-8'))
print('Claude module added and mounted in Settings:', out)
