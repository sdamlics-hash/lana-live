# 1147: instant stop, «руки» (accessibility), hint frame over other apps, live GPT voice.
# Executed from prepare_claude.py (uses its `change`, `out`, `manifest`).
change('LanaConversationRuntime.kt', '    fun stop() {\n        generation++',
       '    /** Cut the current answer short but keep the conversation going (tap on Lana, volume-down). */\n'
       '    fun interrupt(): Boolean {\n'
       '        if (snapshot.phase !in setOf(Phase.THINKING,Phase.PREPARING_VOICE,Phase.SPEAKING)) return false\n'
       '        generation++\n'
       '        val old = operation; operation = null\n'
       '        runCatching { old?.cancel() }\n'
       '        publish(snapshot.copy(phase=Phase.READY,answer=snapshot.answer.ifBlank { "Остановилась." }))\n'
       '        return true\n'
       '    }\n'
       '    fun stop() {\n        generation++')
change('LanaVoiceKeepAliveService.kt', '        conversation.observe { relay(it) }\n',
       '        conversation.observe { relay(it) }\n        LanaInterrupt.register({ conversation.interrupt() }, { dialogueBusy() })\n')
change('LanaVoiceKeepAliveService.kt', '        stopLoop("service_destroyed");',
       '        LanaInterrupt.unregister()\n        stopLoop("service_destroyed");')
change('LanaVoiceCommands.kt', '        val isWake = normalized == "лана"',
       '        // 1147: a bare «стоп» never goes to a model; Lana simply stays quiet and keeps listening.\n'
       '        if (normalized in setOf("стоп", "хватит", "замолчи", "молчи", "стой", "тихо", "остановись", "отмена", "все хватит", "стоп стоп")) return Action.IGNORE\n'
       '        val isWake = normalized == "лана"')
change('MainActivity.kt', '        presence.update(status.text.toString())\n',
       '        presence.update(status.text.toString())\n'
       '        presence.onLanaTap = { if (LanaInterrupt.now()) { status.text = "Остановилась"; voiceDiagnostic("Стоп: касание по Лане") } }\n'
       '        LanaLiveButton.install(this, findViewById<Button>(R.id.voiceButton), { status.text = it }, { appendHistory(it) },\n'
       '            { if (voiceEnabled) findViewById<Button>(R.id.voiceButton).performClick() })\n')
change('MainActivity.kt', '    override fun onStop() {\n',
       '    override fun onStop() {\n        LanaInterrupt.live?.stop("Экран Ланы закрыт — живой голос выключен.")\n')

gradle = out / 'app/build.gradle.kts'
g = gradle.read_text()
a = 'implementation("androidx.core:core-ktx:1.15.0")'
assert g.count(a) == 1
gradle.write_text(g.replace(a, a + '\n    implementation("com.squareup.okhttp3:okhttp:4.12.0")'))

m = manifest.read_text()
assert m.count('</application>') == 1
service = (
    '    <service android:name=".LanaHandsService" android:exported="true" android:label="Руки Ланы"\n'
    '            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">\n'
    '            <intent-filter><action android:name="android.accessibilityservice.AccessibilityService" /></intent-filter>\n'
    '            <meta-data android:name="android.accessibilityservice" android:resource="@xml/lana_hands" />\n'
    '        </service>\n'
    '    </application>')
manifest.write_text(m.replace('</application>', service), encoding='utf-8')
(out / 'app/src/main/res/xml/lana_hands.xml').write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n'
    '<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"\n'
    '    android:description="@string/lana_hands_description"\n'
    '    android:accessibilityEventTypes="typeWindowStateChanged"\n'
    '    android:accessibilityFeedbackType="feedbackGeneric"\n'
    '    android:accessibilityFlags="flagRetrieveInteractiveWindows|flagRequestFilterKeyEvents|flagReportViewIds"\n'
    '    android:canRetrieveWindowContent="true"\n'
    '    android:canRequestFilterKeyEvents="true"\n'
    '    android:notificationTimeout="200" />\n', encoding='utf-8')
(out / 'app/src/main/res/values/lana_hands.xml').write_text(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
    '    <string name="lana_hands_description">Руки Ланы: по твоему голосу нажимает кнопки, листает, читает экран и показывает, куда нажать. '
    'Отправку, оплату и удаление Лана не нажимает, их подтверждаешь ты. Кнопка «тише» во время ответа сразу останавливает Лану.</string>\n'
    '</resources>\n', encoding='utf-8')
