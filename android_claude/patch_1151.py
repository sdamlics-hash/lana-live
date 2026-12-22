# 1151: Lana hears «стоп», «хватит», «остановись» while she is talking.
change('LanaVoiceKeepAliveService.kt', '    private fun relay(snapshot: LanaConversationRuntime.Snapshot) {\n',
       '    private val stopEar by lazy { LanaStopEar(this, ::event) { conversation.interrupt() } }\n'
       '    private fun relay(snapshot: LanaConversationRuntime.Snapshot) {\n'
       '        // Voice sessions only: a typed question never opens the microphone.\n'
       '        if (snapshot.phase == LanaConversationRuntime.Phase.SPEAKING && !snapshot.textOnly && loopConfig != null) stopEar.begin(snapshot.answer)\n'
       '        else stopEar.end()\n')
change('LanaVoiceKeepAliveService.kt', '        LanaInterrupt.unregister()\n', '        LanaInterrupt.unregister()\n        stopEar.end()\n')
change('LanaRuntimeSpeaker.kt', 'if (generation == focusGeneration && change < 0 && done != null)',
       'if (generation == focusGeneration && change < 0 && done != null && !LanaStopEar.active)')
