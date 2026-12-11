# LANA checkpoint — Batch B1 / 2026-10-25
Stable release 1043 unchanged; branch work/lana-memory-v2-batch.
Added: LanaProjectMemory (bounded explicit facts per project, source, timestamp, fail-safe saves), AndroidKeystore encrypted AtomicFile, dual voice/typed routing, separate export/import UI with confirmation, settings and tests.
Next: open single draft PR; Kotlin Android CI + emulator persistence screenshot; fix failures up to 5 loops. Only after green checks and backup verification consider signed in-place candidate. User to perform actual Samsung tests. No VM/GOLD/Kraken/API keys altered.
Important: Claude, Manus and entire ChatGPT history NOT connected; 24/7 microphone stability not independently proven.


## Latest checkpoint — 2026-11-22 / B2 clear approved portrait
Current stable: signed LANA 1047 / release lana-stable-1047 / GitHub Actions run 44954656885 SUCCESS, but this only verifies build+unit checks, not Samsung speech.
Confirmed visual defect: android_team/assets/lana_approved_1047.jpg 144x144, scaled in LanaPresenceView. Exact higher-detail original found: personal Library "Futuristiska LANA AI portreta animācijā.gif", 506x508, 6 frames. First frame matches approved art. Exported locally, not yet present in GitHub.
Working branch: work/lana-1048-clear-portrait-20261122 from 745518f9. Signed release and installed app untouched.
Next: integrate recovered 506x508 still into this isolated branch replacing low-resolution drawable, test visual resource pipeline and Android CI. Only after build/cert/hash verification publish LANA 1048. Real Samsung 20-min conversation, STOP and note-consent persistence still need physical confirmation. Keep no new package ID, no uninstall/data reset, no credential changes.

## B2 continuation — 2026-11-22 / source integrated
Recovered full-size first GIF frame was encoded to 506x508 JPEG (SHA-256 d49b2e74abd37ca42869592910e0d9164d9ab14d0d8065b3976d39df3cac552e) and uploaded as Git blob 721f0942a52689353e9bbfd1bcda647d0b8b38a9; verified byte-for-byte by matching local Git blob SHA. Committed to isolated branch at 8668259d70a2a4b1155277777a14dc4fd57a71b1, replacing 144x144 resource. Draft PR #67 compares to existing signed 1047 build branch; stable and device unchanged. CI: image dimension/hash check and exact generated drawable copy passed in run 45003835541; full Gradle and other PR checks remain IN_PROGRESS as last checked. Safe backup ref backup/lana-stable-1047-20261122 preserves baseline. Next: review CI conclusions, fix failures if any, and ONLY THEN consider signed 1048 candidate; 20-minute real Samsung acceptance remains outstanding. Do not report 1048 APK ready before evidence.

## Offline voice follow-up — 1053 source
Baseline 82c7b96 (1051). Updated voice settings refresh and preview selection. Generated project and identity checks passed. Next: compile and sign with original key, check 25 audible turns and STOP on Samsung. APK and device acceptance pending.

## 2026-11-26 — кандидат 1055
На Samsung видна 1051 и один свободный текстовый ответ. Звук и работа в авиарежиме не подтверждены. Архив 1053/1054 восстановлен и проверен по контрольным суммам. Ветка work/lana-voice-followup готовит 1055/1056. Следующий шаг после CI — короткий тест на Samsung: проба женского русского голоса, ответ, STOP, затем серия реплик в авиарежиме.

## 1057 — кнопка обновления
Ветка work/lana-button-update, основа 804f132. Канал lana-offline-channel, релиз lana-offline-1057, подписанный откат 1058 на код 1055. После CI подтвердить открытие опубликованного манифеста и совпадение APK. На Samsung отдельно проверить сообщение об актуальной версии, пробу голоса и STOP. Следующим выпуском для проверки реального обновления через кнопку должна быть версия выше 1058.

Результат 1057: GitHub Actions 45792314752 завершился успешно, включая модульные тесты, проверку прежнего сертификата у обоих APK и публикацию. Манифест прочитан извне, опубликованный APK совпал с подписанным артефактом; SHA-256 936e8763c3176f3616e3b85a4364e6be337ee866eaa18a96d4a460ed0146be60. На Samsung ещё нужны проверка кнопки, голос и установка следующей версии с канала.

## 1059 — ответ голосом
1057 установлена на Samsung, пробный голос слышен, ответ «Я на связи» пришёл текстом; журнал пишет о неподтверждённом голосе. 1059 убирает этот барьер и сохраняет удачную пробу из настроек. По зелёной кнопке ожидается обновление 1057 → 1059. Откат 1060 к коду 1057; после обновления нужна одна голосовая реплика на Samsung.

Выпуск 1059: первый запуск остановлен ошибками Maven 429. Повтор через зеркало прошёл, CI 45796416559, оба APK подписаны прежним сертификатом. Канал 1059 прочитан извне, скачанный APK совпал по размеру и SHA-256. Следующий шаг — зелёная кнопка и одна устная реплика на Samsung. Реальная озвучка на планшете пока не подтверждена.

## 1061 — задержка
1059 установилась через канал и заговорила на Samsung по сообщению пользователя. 1061 сокращает программную задержку после финала Android, сохраняя окно для очевидно незаконченных фраз. После CI проверить канал и затем задержку на Samsung. Откат 1062 возвращает 1059.

Выпуск 1061: Q200 и сборка прошли, CI 45797623234, обе подписи проверены. Канал 1061 отдаёт APK с совпадающими размером и SHA-256. На Samsung ещё проверить короткий вопрос и фразу с паузой. Последний замер 1059 — конец речи → текст 1411 мс для одной реплики; скорость 1061 на планшете пока не измерялась.

## 1063 — портрет
Ветка work/lana-portrait-1063. Портрет и орбита на месте прежнего шара. Откат 1064 к 1061. После CI проверить канал, затем на Samsung открыть разговор и произнести короткую реплику. Командный пилот остаётся отдельно в work/lana-team-pilot.

Выпуск 1063: тесты движения и сборка прошли в CI 45800836646, подписи 1063 и 1064 проверены. Канал отдаёт 1063, фактический размер и SHA-256 совпали. На Samsung проверить портрет, сближение звёзд при ответе и отзывчивость разговора.


## Следующий этап
На скрине 1063 портрет отображается. Голосовый фрагмент появился в 11:30:51, следом сообщение о завершении сеанса. Подтверждён дефект в коде: скрытие открытого экрана помечается как окончательное завершение. Связь именно этого события со скриншотом остаётся гипотезой до прогона на Samsung. После голоса: расширяемая сцена со звёздами на разных траекториях, затем панель GOLD12 справа для просмотра статуса.

## 1065 — фоновый разговор
На 1063 пользователь подтвердил остановку при смене приложений. 1065 включает фоновый режим при явном запуске разговора и не закрывает активный экранный сеанс при отказе Android запустить фоновый сервис. Переключение в Google на Samsung остаётся физической проверкой.

Выпуск 1065: канал обновлений уже отдаёт 1065. Публикующий шаг проверяет сборку, тесты, прежнюю подпись и совпадение скачанного APK с подписанным файлом до смены манифеста. Следующий шаг на Samsung: «Слушать», перейти в Google, сказать «Лана, ты тут?», проверить STOP.

## 1067 — разговор
1065 слушает в фоне на Samsung. Пакет 1067 сокращает затраты повторного запуска модели, отвечает локально на частые реплики, отбрасывает служебные повторы и измеряет подготовку и запуск озвучки. Откат 1068 возвращает 1065. После CI проверить публикацию и затем повторить разговор на Samsung.

Выпуск 1067: CI 45805938411, 100 сценариев и общие тесты прошли. Подпись сверена, канал отдаёт 1067, размер и SHA-256 APK совпали. На Samsung проверяем несколько подряд реплик, задержку до старта голоса и работу после перехода в Google.

## 1069 — сцена и короткие реплики
База 1067. Ветка work/lana-scene-1069. Расширение, звёзды двух направлений и быстрые локальные вопросы собраны в едином пакете. После CI проверить канал; на Samsung сравнить обычную и широкую сцену и короткий ответ о времени. Откат 1070.

Выпуск 1069: CI 45807987646 прошёл, подписи проверены и канал отдаёт APK с совпадающими размером и SHA-256. Дополнительная проверка геометрии охватила 38178 положений. На Samsung нужно открыть расширенную сцену, проверить короткий вопрос и фразу с паузой.

## Качество разговора после 1069
1069 установлена, часы ответили верно, свободный ответ почти повторил запрос. Исправление включает точный ответ о возможностях приложения и фильтр эха с пропавшим первым вопросительным словом. По пользовательскому запросу копим пакет. Настоящее улучшение свободных ответов модели требует прогона на Android с моделью.

## Структурированный свободный разговор
Ветка work/lana-structured-dialogue, база eb8f681, действующий канал 1069. Проверяем сохранение ролей и реальные ответы на арифметику и вопрос из контекста. После прогона определить, готов ли пакет; на Samsung ещё нужен голосовой тест.

CI 45811201252 успешно выполнил 100 сценариев истории и инструментальный тест рабочего Qwen на Android 35: арифметика и восстановление города по истории. Проверка на Samsung и качество широкого диалога остаются открыты. Подписываем 1071, откат 1072 к 1069.

## 1101 offline conversation and enlarged scene
Local source is based on signed offline 1071 (447a5f0) with the 1099 portraits and controls. Verified generation into the same Android application ID. Candidate 1101, rollback 1102 to 1099. Pending Android CI and physical Russian speech testing.

Samsung 1099 screenshots confirm the date appeared as text after on-device recognition, followed by a speech output failure. 1101 now uses the compact “Обнова” tab as the first navigation entry and update control; the separate row is gone. Generated UI and three targeted tests passed. Real-device speech remains an acceptance check.

## 1103
Green update circle lives separately on the far left; the conversation tab is back. Android source generation and three targeted tests passed. The signed workflow checks installation over 1101, the update control, and Qwen in airplane mode, then publishes the direct APK and updates the offline manifest.

## 1105
Added the fourth GOLD Trading medallion and a distinct inactive link. No read-only event feed has been identified in this Android repository, so the node reports disconnected. Generated Android source and three targeted tests passed. Signed build and wide/narrow capture remain CI checks.

## 1107
The navigation bar shows the installed version code under the green circle. GOLD now sits lower on the right beside the Lana portrait, with the three assistants back in the upper row. Generated Android source and three targeted tests passed. Signed APK and screenshots await CI.

## 1109
Samsung screenshot confirms the installed 1107 badge and version label. For 1109 the medal center uses a locally bundled gold-ingot drawable. The caption and disconnected link remain in place. Local generation and three targeted tests passed; signed release is pending.

1109 also uses the same solid gold path rendering for GOLD and the assistants. GOLD's disconnected label remains visible and the path has no animated transfer events.

## 1111
Matched the Samsung screenshots to two changes: a rectangular gold bullion bar with a visible 999.9 stamp, and local replies for acknowledgment, hearing checks and explicit addition. Ambiguous decimal transcripts ask for clarification. Generated Android source and three Python checks passed, along with all 17 Kotlin offline-core tests. No Samsung latency claim until the signed build is tested on the device.

## 1113
The Memory screen opens a dedicated “Проект Лана” folder with “План работы”. The document is bundled and copied to app-private storage on first open, without altering the existing notes store. Generated Android source and two targeted tests passed. Signed release still pending.

## 1115
GOLD medallion opens a read-only report selector and displays the report timestamp and separate role counts. The animation travels from GOLD to Lana after a real V25 DEMO report has been read and validated. No background network connection is configured. Local generated-source checks and the parser tests passed; the activity and Android document-provider flow still need device verification.

Samsung 1111 screenshot showed that local Qwen had misdirected a compliment back to the speaker. Added a fast local reply for the exact rapport phrases and clarified speaker roles for model-generated answers. All 18 offline-core tests passed. 1115 branch also has a signing and release workflow, pending its separate publication.

## 1117
Samsung was still on 1111 in the 11 December screenshot. The date reply was ready in 0 ms and speech started in 201 ms from the beginning of processing; the preceding reply took 4511 ms to prepare. Added local greetings for direct and repeated greetings without intercepting substantive questions. All 19 Kotlin offline-core tests passed.

1117 also supports repeating the last reply from the existing conversation transcript, including saved multiline replies. Foreground and hands-free modes read the same persisted log, so reopening the app does not require the model to reconstruct the reply. All 20 offline-core tests passed. Signed APK and device verification are pending.
