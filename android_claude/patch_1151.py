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
# GOLD tile and dialog show the live bot status from the server.
change('LanaGoldReportController.kt', '        scene.onGoldClick = ::open\n', '        scene.onGoldClick = ::open\n        refreshLive()\n')
change('LanaGoldReportController.kt', '    private fun open() {\n',
       '    private fun refreshLive() {\n        if (executor.isShutdown) return\n        executor.execute {\n'
       '            val badge = runCatching { LanaGoldVoice.badge(activity) }.getOrNull() ?: return@execute\n'
       '            activity.runOnUiThread { if (!activity.isDestroyed) view?.setGoldStatus(badge, received = true) }\n        }\n    }\n\n'
       '    private fun open() {\n        refreshLive()\n')
change('LanaGoldReportController.kt', 'append("Выбери файл отчёта GOLD', 'append(LanaGoldVoice.lastSpoken ?: "Выбери файл отчёта GOLD')
# 1153: the ingot connects the server; the old report file stays as a secondary choice.
change('LanaGoldReportController.kt', '            .setPositiveButton("Выбрать отчёт") { _, _ ->\n',
       '            .setPositiveButton("Подключить сервер") { _, _ -> LanaGoldConnect.open(activity, ::refreshLive) }\n'
       '            .setNeutralButton("Отчёт из файла") { _, _ ->\n')
change('LanaGoldReportController.kt', 'LanaGoldVoice.lastSpoken ?: "Выбери файл отчёта GOLD v25_role_contract.json. Лана читает его в режиме DEMO."',
       'LanaGoldVoice.lastSpoken ?: "GOLD пока не подключён. Нажми «Подключить сервер»."')
