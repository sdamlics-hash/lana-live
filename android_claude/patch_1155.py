# 1155: a softer voice, breathing between sentences, and stopping by voice through an echo-cancelled microphone.
change('LanaVoiceKeepAliveService.kt', '&& !snapshot.textOnly && loopConfig != null) stopEar.begin', '&& !snapshot.textOnly) stopEar.begin')
change('LanaRuntimeSpeaker.kt', '        tts = TextToSpeech(context) { code ->\n', '        tts = LanaVoicePick.engine(context) { code ->\n')
change('LanaRuntimeSpeaker.kt', 'if (id != null && id == utterance) onStarted?.invoke()', 'if (id != null && id.substringBefore("#") == utterance) { heard = true; onStarted?.invoke(); onStarted = null }')
change('LanaRuntimeSpeaker.kt', 'if (id != null && id == utterance) finish("Ошибка системной озвучки. Ответ доступен текстом.")',
       'if (id != null && id.substringBefore("#") == utterance) { if (!heard && retryOffline != null) retryOffline?.invoke() else finish("Ошибка системной озвучки. Ответ доступен текстом.") }')
change('LanaRuntimeSpeaker.kt', '    private var utterance: String? = null\n', '    private var utterance: String? = null\n    private var heard = false\n    private var retryOffline: (() -> Unit)? = null\n')
change('LanaRuntimeSpeaker.kt', '        waiting = null; utterance = null\n', '        waiting = null; utterance = null; retryOffline = null\n')
change('LanaRuntimeSpeaker.kt', '        fun runVoice() {\n', '        fun runVoice(network: Boolean = LanaVoicePick.online(context)) {\n')
_f = 'LanaRuntimeSpeaker.kt'
_t = (src / _f).read_text()
_a = _t.index('            val local = engine.voices.orEmpty().filter {'); _b = _t.index('            if (!acquireFocus())', _a)
_c = _t.index('            val key = "lana_runtime_$id"', _b); _d = _t.index('        if (ready == null) {', _c)
_t = (_t[:_a] + '''            val all = LanaVoicePick.russian(engine)
            val wanted = LanaVoicePick.prefs(context).getString(LanaVoicePick.PREF, null) ?: voice.voiceName.takeIf { n -> all.none { it.isNetworkConnectionRequired } && n.isNotBlank() }
            val choice = LanaVoicePick.pick(all.map(LanaVoicePick::of), wanted, network)
            val selected = all.firstOrNull { it.name == choice?.name }
            if (selected == null) {
                finish("Ответ записан в переписку. Для озвучки установи русский офлайн-голос в «Настройках»."); return
            }
            if (engine.setVoice(selected) != TextToSpeech.SUCCESS) {
                if (network) { runVoice(false); return }
                finish("Android не смог включить русский голос. Ответ доступен текстом."); return
            }
            engine.setSpeechRate((voice.rate * 0.96f).coerceIn(0.6f,1.4f)); engine.setPitch(1f)
''' + _t[_b:_c].replace('if (!acquireFocus())', 'if (focus == null && !acquireFocus())') + '''            val key = "lana_runtime_${id}_" + (if (network) "n" else "l"); utterance = key; heard = false
            // A slow or lost connection must not leave Lana silent: the same answer is said by an offline voice.
            retryOffline = if (!selected.isNetworkConnectionRequired) null else ({
                retryOffline = null
                if (generation == id && done != null && !heard) { utterance = null; engine.stop(); runVoice(false) }
            })
            if (retryOffline != null) main.postDelayed({ if (generation == id && !heard) retryOffline?.invoke() }, 3500)
            val parts = LanaVoicePick.sentences(text)
            for ((i, part) in parts.withIndex()) {
                val last = i == parts.lastIndex
                val queued = engine.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, if (last) key else "$key#$i")
                if (queued != TextToSpeech.SUCCESS) { finish("Системный голос не запустился. Ответ доступен текстом."); return }
                if (!last) engine.playSilentUtterance(170, TextToSpeech.QUEUE_ADD, "$key#pause$i")
            }
        }
''' + _t[_d:])
(src / _f).write_text(_t)
change('MainActivity.kt', '    private fun installVoiceControls() {\n',
       '    private fun installVoiceControls() {\n'
       '        LanaStopEar.onScreen = { message -> runOnUiThread { if (!isDestroyed) voiceDiagnostic(message) } }\n'
       '        findViewById<Button>(R.id.testVoice).let { old ->\n'
       '            (old.parent as? android.view.ViewGroup)?.let { it.addView(LanaVoicePicker.button(this), it.indexOfChild(old) + 1) }\n'
       '            old.visibility = android.view.View.GONE; findViewById<android.view.View>(R.id.voiceChoice).visibility = android.view.View.GONE\n        }\n')
m = manifest.read_text()
anchor = '<intent><action android:name="android.speech.RecognitionService" /></intent>'
assert m.count(anchor) == 1
m = m.replace(anchor, anchor + '\n        <intent><action android:name="android.intent.action.TTS_SERVICE" /></intent>')
if 'android.permission.ACCESS_NETWORK_STATE' not in m:
    anchor = '<uses-permission android:name="android.permission.CAMERA" />'
    assert m.count(anchor) == 1
    m = m.replace(anchor, anchor + '\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />')
manifest.write_text(m)
