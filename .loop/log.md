# Batch B1 implementation log — 2026-10-25
Baseline: signed release 1043, unchanged. Goal: no more single-line cosmetic releases.
Implemented as one cohesive batch:
- New project-scoped facts, explicit voice commands with timestamps and source=user_explicit; no automatic learning from chat. Up to 100 bounded facts, per-project search and summaries, deduplication.
- AndroidKeyStore AES-GCM encrypted, AtomicFile noBackup storage with singleton serialized read/modify/write. On failed commit state rolls back; corrupt or unreadable data gives explicit error rather than invented recall.
- Routed BOTH background speech (service) and foreground/typed askFromLana through local handler before any model dispatch; incomplete commands rejected locally.
- Added separate versioned user-initiated JSON backup and explicit-confirmation restore, clearly labeling export as UNENCRYPTED. Existing tasks/notes backup and 8-pair dialogue store unchanged.
- UI typed shortcuts and settings explanation; standalone JVM tests of isolation, time, duplicates, write failures, invalid formats, imported backups and incomplete utterances.
PENDING: Android CI and real Samsung storage/voice acceptance. No VM, Claude/Manus, GOLD or Kraken changes.


## B2 log — 2026-11-22
- Queried actual GitHub ref 745518f9 and verified Actions run 44954656885: success, run_number=47, signed release tag lana-stable-1047, APK 14,162,853 bytes.
- Parsed shipped JPEG header from GitHub contents (not inferred from screenshot): 144x144, 3,122 bytes. Found scaling path LanaPresenceView.drawAndroid via BitmapFactory + canvas.drawBitmap.
- Recovered exact approved portrait from personal Library GIF (506x508, 6 frames), visually checked first-frame match, exported a static higher-resolution image. Source file remains in user Library.
- Created isolated working branch work/lana-1048-clear-portrait-20261122. No binary uploaded to GitHub and no new APK built; all installation and 20-minute voice claims pending.

## B2 implementation continuation — 2026-11-22
- File bridge: exported 506x508 first-frame JPEG, SHA-256 d49b2e74abd37ca42869592910e0d9164d9ab14d0d8065b3976d39df3cac552e; Git create_blob returned SHA 721f0942a52689353e9bbfd1bcda647d0b8b38a9 matching local git hash-object. Temporary transfer text moved to Library trash.
- Branch commit 8668259 changed only image blob; additional commits added a dedicated CI workflow and pull request #67 (draft). PR compare verified five changed paths only (portrait, workflow, three loop docs). Backup branch backup/lana-stable-1047-20261122 created.
- In GitHub Actions run 45003835541 portrait source/header hash and generated app asset copy passed; full Gradle test/build is not yet complete. Also LANA Voice Repair and core package validation checks in progress. No release/installation performed.

1053: generated same-package Android project and checked four code assertions and the manifest removal marker for INTERNET. No local Gradle/device run.

2026-11-26: получен CI-архив 1053/1054 (run 45634888320), обе SHA-256 сверены. В 1055 подтверждение пробы привязано к onDone конкретной реплики. Повторная генерация в занятую папку штатно отклонена, чистая генерация прошла. Приёмки на планшете пока нет.

1057: добавлен выделенный канал обновлений с ручным резервным путём. Генератор отключает старые сетевые кнопки и удаляет сервис захвата экрана. Обычные голосовые и текстовые маршруты остаются локальными. CI собирает, проверяет подписи и публикует только проверенный APK в выделенном канале.

1059: в чистой генерации успешно собраны исходники Android с выбором локального голоса. При сохранённом выборе применяется он, иначе доступный системный голос. Подписанная сборка и публикация проверяются в CI.

1061: быстрый путь для известных реплик только по финалу Android и при пустом буфере. Окно обычных фраз 900 мс, явно незаконченных 1400 мс. Q200 собран из пяти классов сценариев по 40 вариантов.

1063: встроен утверждённый портрет 506×508; побайтовое сравнение ресурса с исходником прошло. Добавлены тесты сближения звёзд и отступов для трёх размеров, включая узкий экран.

1067: локальный маршрут дополнен быстрыми ответами, фильтром эхоповторов, переиспользованием движка и двумя измерениями времени. Генерация Android прошла, в CI проверяются 100 комбинаций и остальная регрессия.

1069: добавлено расширение сцены на экране разговора, три вида и направления звёзд. Изолированные короткие вопросы о времени и проверка связи дополнены быстрым маршрутом. Локальная генерация и проверка diff прошли; Android CI проверяет геометрию и регрессию.

Свободный разговор: история формируется как последние две валидные пары сообщений, текущий вопрос передаётся отдельно. Подготовлены сто прогонов ограничений истории и инструментальный тест на настоящем Qwen на Android-эмуляторе.

## 1101
Generated the offline Android project from signed 1071 with the 1099 presence panel. Verified the generated panel uses the four bundled portraits and labels helpers as offline. Checked that generated transport uses LanaLocalInference and recognition uses the on-device recognizer. The Kotlin/Android signing workflow is configured to run the pinned Qwen instrumentation in airplane mode, then verify upgrade from 1099 and rollback.

## 2026-12-19 Claude: direct Claude call (stage 1), branch claude/plan-20261219
Baseline work/lana-greeting-1117 @ 2e519c0. Added android_claude: LanaClaudeMessage (request/parse), LanaClaudeClient (one call, no retry, key as parameter), LanaClaudeBudget (daily calls/tokens cap), LanaClaudeKeyStore (Android Keystore AES-GCM, noBackupFilesDir). Python tests from handoff re-run: gateway 44 OK, core 51 OK. Kotlin NOT compiled or tested locally (no kotlinc); Android CI must run these tests. Not wired into the app; no network calls made; no key exists.
Next: wire into generated project via a patch script, CI run, show real status only after a real reply.
CI run 50475410542 (JVM module build): code compiled; 12/13 tests passed. Failure: LanaClaudeClientTest.httpErrorsMap... expected word "ошибку" for HTTP 500, but code correctly returns "перегружен" (api_error). Test expectation was wrong, not the code. Fixed test; rerun pending. KeyStore file is not covered by this JVM job (needs Android).
CI run 50475902387: jvm-tests SUCCESS (13 tests) and android-build SUCCESS: 1117 project generated by android_claude/prepare_claude.py, Claude module (incl. Keystore file) compiled, all Android unit tests passed, unsigned debug APK built. Nothing published, nothing signed, no device test. Module still dormant (no UI, no key, no network call).
Next: settings UI to enter the key and a "Спросить Claude" path, then status from a real reply only.
CI run 50476300937: jvm-tests and android-build SUCCESS with LanaClaudeSettings mounted in Settings (key field, save, one 16-token test call, delete). Status "ответил" only after a real reply; budget claimed before the call. Still unsigned debug build only; not installed anywhere; no real call made (no key exists).
Next: signed candidate 1119 with rollback 1120 on the same certificate (needs owner approval before touching the update channel), then device test: enter key, one test call.

## 2026-12-19 Lana 1119 published (owner standing approval given 11:32 for signed, same-package, higher-versionCode, rollback-backed, green-CI releases)
Branch work/lana-claude-1119, workflow run 50476789250: verify, verify-local-model, publish-download all SUCCESS. Emulator: 1117 -> 1119 update and rollback 1120 (code of 1117) installed; certificate equality with released 1048 checked in CI. Release lana-offline-1119; channel manifest versionCode 1119, sha256 4614163b...65de7, size 67170393 — independently compared with the downloaded APK: match. Not tested on Samsung. No key, no paid call made.
Next on tablet: green button -> 1119 -> Settings -> Claude block. Real Claude call only with the owner's separate approval and his own key.

## 2026-12-19 Owner report on 1119 (installed, shows 1119): recognizer beeps on every listen start/stop; free answers take ~6.3 s (Qwen 0.6B, CPU); wrong answer to "как меня зовут"; Claude status offline (expected: no key).
Cause of beeps (hypothesis, not proven): the Android system recognizer's own earcons; the app contains no sound code (grep). Change: LanaBeepGuard mutes notification+system streams (only if audible) while listening, restores 1.5 s after. Candidate 1121, rollback 1122 = code of 1119 (commit 16272a4). Needs Samsung check. If beeps remain, the earcon is on another stream (music) - extend guard.
Speed: not changed; CPU backend + 0.6B model is the limit. Direction: route free questions to Claude (needs the owner's key).
Run 50478186673 (1121): verify, verify-local-model, publish-download SUCCESS; 1119->1121 upgrade and rollback 1122 installed on emulator; channel manifest 1121 matches the downloaded APK (sha256/size) - checked independently. Not tested on Samsung.

## 2026-12-19 Claude routing for free questions (owner: speech too slow, wants Claude/Gemini to help in seconds)
Beep fix 1121 confirmed by owner ("пищалку убрала"). Added LanaClaudeRoute: free (non-rule) questions go to Claude (sonnet, 250 tokens, last 6 turns) if a key exists and the daily budget (100 calls / 30000 tokens) allows; any failure falls back to local Qwen, no retry. Rule answers (arithmetic, date) stay local.
CI run 50479297344: JVM tests OK; Android build FAILED: @Volatile on local variables (Kotlin error). Fixed with AtomicBoolean/AtomicReference; rerun pending.
Run 50479828819 (1123): verify, verify-local-model, publish-download SUCCESS; 1121->1123 upgrade and rollback 1124 (code of 1121) on emulator; channel manifest 1123 matches downloaded APK (checked independently). Claude path not exercised live: no key. Not tested on Samsung.

## 2026-12-19 GPT path (owner's OpenAI account has API balance $9.90, auto-reload OFF; screenshot 13:11)
Added GPT provider (gpt-4.1-mini, chat completions) next to Claude: LanaGptMessage/Client/Settings, key store parametrised by provider (Claude file/alias unchanged), route order Claude key -> GPT key -> local model. Separate daily budget counters. Tests: LanaGptTest. Needs CI; no key exists yet; no paid call made.
CI: android-build failed: in LanaClaudeRoute the new local `name` shadowed Thread.name ('val' cannot be reassigned). Fixed with this.name; rerun.
Run 50486340087 (1125): verify, verify-local-model, publish-download SUCCESS; 1123->1125 and rollback 1126 (code of 1123) on emulator; channel manifest 1125 matches downloaded APK (independent check). No key, no paid call, not tested on Samsung.

## 2026-12-19 13:55 — версия 1127 (имя владельца, история, без извинений)
- GPT подтверждён статистикой OpenAI: 5 запросов, 862 токена, 0,00045 $ (лимит ключа 5 $/мес).
- Правка: LanaClaudeRoute.system() — имя Сандис, опора на последние реплики, запрет извинений; тест LanaClaudeRouteTest.
- Workflow lana-claude-1127.yml: кандидат 1127, откат 1128 = код 1125 (95967f7).

## 2026-12-19 14:20 — версия 1129 (статусы онлайн и звёздочки)
- 1127 опубликована (sha256/size канала == APK). Владелец: Sandis (Сандис), в запросе к ИИ.
- Просьба владельца: ChatGPT «Онлайн» зелёным / «Офлайн» белым; линия шире; звёздочки только при запросе туда и обратно.
- Правки: LanaAiLink (чистая логика, тесты), LanaPresenceView копия в модуле (подмена в prepare_claude.py), метки request/reply/failure/cancel в маршруте и в проверочных кнопках Настроек.
- Workflow lana-claude-1129.yml; откат 1130 = код 1127 (2939e36). Сначала зелёные unit-тесты на claude/**, потом пуш work/lana-claude-1129.

## 2026-12-19 14:45 — версия 1131
- 1129 установлена владельцем, имя «Сандис» работает, ответы 0,9–1,4 с.
- 1131: линии шире (22/7 dp, в т.ч. золотая), переключатель «Передавать мои заметки помощникам» (по умолчанию выкл.), LanaNotesPrompt + тесты; откат 1132 = код 1129 (b6833e1). CI зелёный, канал == APK.

## 2026-12-19 15:20 — версия 1133
- Владелец: линии убрать, звёздочки только туда/обратно; звёзд не было видно (золото на золоте, ~1 с). Правка: линии убраны, яркие звёзды, MIN_OUT 0,9 с, BURST 1,6 с. Откат 1134 = код 1131 (c44292a). CI зелёный, канал == APK.

## 2026-12-19 15:46 — версия 1135
- Владелец: общаться тепло, с улыбкой, шутками, уважением, дружбой. В запрос добавлен характер (без романтического образа). Откат 1136 = код 1133 (930782f). CI зелёный, канал == APK.

## 2026-12-19 16:25 — версия 1137
- Владелец: называть «Сандик»; простое Лана отвечает сама (экономия токенов); голос TTS не изменился (следующий шаг); подключение Claude и слух 24/7 — дальше. LanaSmallTalk (целые фразы), женский род в промпте. Откат 1138 = код 1135 (5af42c5). CI зелёный, канал == APK.

## 2026-12-19 16:42 — версия 1139 (большая, вместо мелких)
- Владелец недоволен мелкими обновлениями: собирать крупные. 1139 = 1137 (простое локально, Сандик, женский род) + LanaFacts (автопамять, 0 токенов, до 500 фактов) + главы в Настройках (LanaSettingsChapters, защитная обёртка) + факты/заметки по умолчанию в запросе (выключатель в Настройках). Откат 1140 = код 1137 (f748d2c). CI зелёный, канал == APK.
- Не сделано: лимит задач (в базе 100), голос TTS, Claude-ключ, слух 24/7, вкладка Команда.

## 1141 (19.12.2026)
- Содержимое: видимый светлый текст в поле ввода разговора; вкладка «Память» показывает факты Ланы с «Забыть это»; стартовая база по проектам Лана и GOLD (11 фактов, можно удалять); лимит задач и заметок 5000 вместо 100; строже женский род в запросе к ИИ.
- Проверки: юнит-тесты зелёные, подписанная сборка success, обновление 1139→1141 и откат 1142 (код 1139, база d05c70d) на эмуляторе, sha256 01e9739c…b193 и размер 67235929 в канале равны APK релиза.
- Не сделано: голос (нужен лучший русский голос в настройках Samsung), слух 24/7, вкладка «Команда», Gemini, сжатое хранение больших списков.

## 1145 (20.12.2026) — Лана управляет планшетом
- Просьба владельца: подключить максимум приложений планшета (связь, время и дела, мир, устройство), идём к Джарвису; крупная версия.
- Новое: LanaAppIntent (чистый разбор фраз, JVM-тесты) + LanaAppActions (Android-интенты). Вызов в LanaClaudeRoute до малых разговоров: 0 токенов.
- Звонок открывает набор номера, СМС/WhatsApp/Telegram/почта открывают черновик — отправляет владелец. Wi‑Fi/Bluetooth только открывают панель (Android не даёт переключать).
- Манифест: SET_ALARM, видимость приложений с ярлыком (queries LAUNCHER). Быстрые кнопки в текстовом вводе.
- Ограничение: из фона (экран Ланы скрыт) Android может не дать открыть другое приложение — проверить на Samsung.
- Откат 1146 = код 1143 (c53c7dd).
- 1145 опубликована: CI 50595186329 зелёный (юнит-тесты, подпись, обновление 1143→1145 и откат 1146 на эмуляторе). Канал: versionCode 1145, sha256 e63d22b5…cc7b, размер 67301465. Проверка на Samsung — за владельцем.

## 1147 (21.12.2026) — идеи OpenAI Skydive
- Владелец выбрал все 4: мгновенный стоп, «руки», подсказки поверх экрана, живой голос.
- Стоп: LanaConversationRuntime.interrupt() (READY, цикл продолжается); касание по Лане; «тише» через LanaHandsService; голое «стоп» не уходит в модель.
- Руки: LanaHandsService (Accessibility): нажми/покажи где/назад/домой/листай/прочитай экран; опасные кнопки (отправить/оплатить/удалить…) не нажимает, только показывает рамкой. Включение — владелец в Спец. возможностях (+ «ограниченные настройки» для APK).
- Живой голос: LanaLiveVoice (okhttp WebSocket, gpt-realtime-mini, PCM 24 кГц, server VAD с перебиванием). Только по кнопке; ≤5 мин сессия, ≤15 мин/день, 60 с тишины = выкл; закрытие экрана = выкл.
- Откат 1148 = код 1145 (6f35cb8). Проверка на Samsung — за владельцем (эхо, громкая связь, ограниченные настройки).

## 1149 (22.12.2026) — ответы Ланы (версия 1149)
- Снимок владельца на 1147: Лана просит разрешение вызвать GPT, хотя отвечает сама модель; просит «маленький шаг»; теряет фразу («Не расслышала окончание»); про GOLD общие слова.
- Причины: строка базы «Платные вызовы… только с разрешения» и отсутствие в промпте сведений, на чём работает Лана.
- Правки: промпт (brain), переформулировка двух строк базы (миграция seed_v2), завершённая фраза не теряется из-за шума после неё, статус GOLD из файла отчёта (0 токенов), «ладно» = «Лана» в приветствиях.
- Пауза 900 мс перед отправкой оставлена: на неё рассчитаны тесты речи.
- Список «Для Claude» (LanaForClaude, вкладка «Память»): «плохой ответ», «запиши для Claude…»; наружу только по кнопке.
- GOLD: GET {сохранённый сервер}/v1/lana/gold с ключом этого сервера, формат отчёта V25; если нет, файл. Серверная часть ещё не установлена и не проверена.
- Откат 1150 = код 1147 (838598e).

## Следующая версия (копим)
- 1149 на Samsung 22.12: «Что происходит с золотом» ушло в GPT (не было слова «золото») -> добавлено. Пауза для целого вопроса 900->500 мс.
- Дальше: потоковый ответ GPT (говорить с первого предложения), серверная часть GOLD.
- «Стоп» не работал: микрофон при ответе выключен. Добавлено LanaStopEar (отдельный распознаватель только на стоп-слова). На Samsung не проверено: эхо, приглушение озвучки распознавателем.
- Сервер 22.12: lana-api.service (127.0.0.1:8765) и lana-tunnel.service работают; v25_role_contract.json устарели (27.10), нужен другой источник свежего состояния.
- 1151 на Samsung 22.12: «голдрейдинг» не распознан как GOLD -> основы слов вместо списка; «Да, Сантик» -> «Да, Сандик». В следующую версию.
- 1153 на Samsung 22.12: GOLD подключён (43 сделки). «Стоп» НЕ сработал; голос «как терминатор».
- 1155: ухо с AudioRecord VOICE_COMMUNICATION + AEC, стоп по слову или по громкой речи поверх Ланы (LanaBargeIn), причины видны на экране; голоса Google TTS (в т.ч. сетевые, бесплатные), выбор на слух, запасной офлайн-голос. На Samsung не проверено.

## СТОП-ТОЧКА 22.12.2026 вечер — продолжить 23.12
- На планшете 1155. Ветка разработки claude/smart-1149, выпуск work/lana-claude-1155. Следующий номер 1157 (откат 1158; добавить в prepare_identity.py).
- Работает: GOLD вживую через слиток (server_gold установлен на сервере, ключ планшета только для чтения), цифры и цена голосом, «голдрейдинг», список «Для Claude», ожидание целого вопроса 0,5 с.
- НЕ работает: «стоп» голосом на Samsung. В диагностике 1155 нет ни «Стоп: …», ни «Стоп-слова недоступны»: не сработали ни слово, ни громкость. Касание портрета: запасной способ.
- Голос владельцу не понравился («как терминатор»); он хочет, чтобы голос подобрали за него, без списка.
- План, предложен, ответа «начинай» ещё нет: 1) бесплатный нейроголос внутри приложения и «стоп» с известным эталоном звука; 2) разбор убыточных сделок GOLD (43: 15/28, −31,62 €), только чтение; 3) уведомления GOLD с сервера; 4) календарь, контакты, уведомления о письмах, затем Gmail/Диск; 5) «останови/запусти» GOLD, только демо, с подтверждением.
- Ограничения: новых трат нет; адрес сервера временный, сменится при перезапуске туннеля (вставить заново через слиток).
