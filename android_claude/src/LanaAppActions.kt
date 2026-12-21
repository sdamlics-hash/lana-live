package ai.dreibus.lanalive

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings

/** Executes a parsed tablet command. Never calls, sends, pays or deletes by itself:
 *  calls open the dialer, messages open a composer, the owner presses the final button. */
internal object LanaAppActions {
    private val packages = mapOf(
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "gmail" to listOf("com.google.android.gm", "com.samsung.android.email.provider"),
        "youtube" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome", "com.sec.android.app.sbrowser"),
        "maps" to listOf("com.google.android.apps.maps"),
        "obsidian" to listOf("md.obsidian"),
        "calculator" to listOf("com.sec.android.app.popupcalculator", "com.google.android.calculator"),
        "spotify" to listOf("com.spotify.music"),
        "chatgpt" to listOf("com.openai.chatgpt"),
        "claude" to listOf("com.anthropic.claude"),
        "gemini" to listOf("com.google.android.apps.bard", "com.google.android.googlequicksearchbox"),
        "play" to listOf("com.android.vending"),
        "files" to listOf("com.sec.android.app.myfiles", "com.google.android.documentsui"),
        "instagram" to listOf("com.instagram.android"),
        "facebook" to listOf("com.facebook.katana"),
        "viber" to listOf("com.viber.voip"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "clock" to listOf("com.sec.android.app.clockpackage", "com.google.android.deskclock"),
        "phone" to listOf("com.samsung.android.dialer", "com.google.android.dialer"),
        "messages" to listOf("com.samsung.android.messaging", "com.google.android.apps.messaging"),
        "gallery" to listOf("com.sec.android.gallery3d", "com.google.android.apps.photos"),
        "calendar" to listOf("com.samsung.android.calendar", "com.google.android.calendar"),
    )
    private val names = mapOf(
        "whatsapp" to "WhatsApp", "telegram" to "Telegram", "gmail" to "почту", "youtube" to "YouTube", "chrome" to "браузер",
        "maps" to "карты", "obsidian" to "Obsidian", "calculator" to "калькулятор", "contacts" to "контакты", "camera" to "камеру",
        "gallery" to "галерею", "calendar" to "календарь", "clock" to "часы", "settings" to "настройки", "phone" to "телефон",
        "messages" to "сообщения", "spotify" to "Spotify", "chatgpt" to "ChatGPT", "claude" to "Claude", "gemini" to "Gemini",
        "play" to "Play Маркет", "files" to "файлы", "instagram" to "Instagram", "facebook" to "Facebook", "viber" to "Viber", "tiktok" to "TikTok",
    )

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

    private fun launch(context: Context, pkg: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(pkg)?.let { start(context, it) } ?: false

    private fun category(context: Context, cat: String) = start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat))

    private fun web(context: Context, query: String): Boolean =
        start(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)) ||
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))

    private fun youtube(context: Context, query: String): Boolean =
        start(context, Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", query)) ||
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))))

    /** Installed app whose visible name matches the spoken name (e.g. «открой Сбер»). */
    private fun byLabel(context: Context, spoken: String): Pair<String, Intent>? {
        val pm = context.packageManager
        val target = LanaAppIntent.normalize(spoken)
        if (target.length < 2) return null
        val all = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val labelled = all.map { LanaAppIntent.normalize(it.loadLabel(pm).toString()) to it }
        val hit = labelled.firstOrNull { it.first == target }
            ?: labelled.firstOrNull { it.first.length >= 3 && (it.first.startsWith(target) || target.startsWith(it.first)) }
            ?: labelled.firstOrNull { it.first.length >= 3 && it.first.contains(target) }
            ?: return null
        val info = hit.second.activityInfo
        return hit.second.loadLabel(pm).toString() to Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(info.packageName, info.name)
    }

    private fun open(context: Context, key: String): Boolean = when (key) {
        "contacts" -> start(context, Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        "camera" -> start(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        "settings" -> start(context, Intent(Settings.ACTION_SETTINGS))
        "clock" -> start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS)) || packages.getValue(key).any { launch(context, it) }
        "calendar" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_CALENDAR)
        "gallery" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_GALLERY)
        "gmail" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_EMAIL)
        "chrome" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_BROWSER)
        "maps" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_MAPS)
        "messages" -> packages.getValue(key).any { launch(context, it) } || category(context, Intent.CATEGORY_APP_MESSAGING)
        "phone" -> start(context, Intent(Intent.ACTION_DIAL))
        else -> packages[key]?.any { launch(context, it) } ?: false
    }

    private const val HANDS_HOWTO = "Открыла Спец. возможности, WHO. Найди «Установленные приложения» → «Руки Ланы» и включи. Если Android не даёт — в сведениях о приложении LANA нажми ⋮ → «Разрешить ограниченные настройки» и повтори."
    private fun hands(context: Context, who: String, action: (LanaHandsService) -> String): String {
        val h = LanaHandsService.instance
        if (h != null) return action(h)
        LanaHandsService.openSettings(context)
        return "Сначала дай мне руки, " + who + ". " + HANDS_HOWTO.replace("WHO", who)
    }

    /** @return the spoken reply, or null when the phrase should go on to the assistants (unknown app name). */
    fun run(context: Context, cmd: LanaAppIntent.Cmd, who: String): String? {
        val fail = "Не нашла на планшете подходящее приложение, $who."
        return when (cmd) {
            is LanaAppIntent.Cmd.Open -> if (cmd.app.isNotEmpty()) {
                if (open(context, cmd.app)) "Открываю ${names[cmd.app] ?: cmd.spoken}, $who." else "Не нашла ${names[cmd.app] ?: cmd.spoken} на планшете, $who. Можно установить из Play Маркета."
            } else byLabel(context, cmd.spoken)?.let { (label, intent) -> if (start(context, intent)) "Открываю $label, $who." else fail }
            is LanaAppIntent.Cmd.Dial -> {
                val ok = start(context, Intent(Intent.ACTION_DIAL, cmd.number?.let { Uri.parse("tel:" + Uri.encode(it)) }))
                when {
                    !ok -> fail
                    cmd.number != null -> "Набрала номер, $who. Нажми зелёную трубку, чтобы позвонить."
                    cmd.name.isNotBlank() -> "Открыла телефон, $who. Найди «${cmd.name}» в контактах и нажми вызов."
                    else -> "Открыла телефон, $who. Скажи номер или выбери контакт."
                }
            }
            is LanaAppIntent.Cmd.Sms -> {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (cmd.number ?: ""))).putExtra("sms_body", cmd.text)
                if (start(context, i)) "Открыла сообщение, $who. Проверь и нажми «Отправить» сам." else fail
            }
            is LanaAppIntent.Cmd.Share -> {
                val pkgs = packages[cmd.app].orEmpty()
                val ok = pkgs.any { p -> start(context, Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(p).putExtra(Intent.EXTRA_TEXT, cmd.text)) }
                if (ok) "Открыла ${names[cmd.app]}, $who. Выбери, кому, и отправь сам." else "Не нашла ${names[cmd.app]} на планшете, $who."
            }
            is LanaAppIntent.Cmd.Email -> {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_TEXT, cmd.text)
                if (start(context, i)) "Открыла новое письмо, $who. Впиши адрес и нажми «Отправить»." else fail
            }
            is LanaAppIntent.Cmd.Alarm -> if (cmd.hour < 0) {
                if (open(context, "clock")) "Открыла будильники, $who. Скажи время, например: поставь будильник на семь тридцать." else fail
            } else {
                val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, cmd.hour).putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Лана").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                if (start(context, i)) "Поставила будильник на ${LanaAppIntent.timeText(cmd.hour, cmd.minute)}, $who. Разбужу!" else fail
            }
            is LanaAppIntent.Cmd.Timer -> if (cmd.seconds <= 0) {
                if (start(context, Intent(AlarmClock.ACTION_SHOW_TIMERS)) || open(context, "clock")) "Открыла таймер, $who. Скажи, например: таймер на пять минут." else fail
            } else {
                val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds).putExtra(AlarmClock.EXTRA_MESSAGE, "Лана").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                if (start(context, i)) "Таймер на ${LanaAppIntent.durationText(cmd.seconds)} запущен, $who." else fail
            }
            is LanaAppIntent.Cmd.Calendar -> {
                val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, cmd.title)
                if (start(context, i)) "Открыла новое событие «${cmd.title}», $who. Выбери время и нажми «Сохранить»." else fail
            }
            is LanaAppIntent.Cmd.Navigate -> {
                val ok = start(context, Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(cmd.place)))) ||
                    start(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(cmd.place))))
                if (ok) "Прокладываю маршрут до «${cmd.place}», $who. В добрый путь!" else fail
            }
            is LanaAppIntent.Cmd.MapShow ->
                if (start(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(cmd.place))))) "Показываю «${cmd.place}» на карте, $who." else fail
            is LanaAppIntent.Cmd.Weather ->
                if (web(context, ("погода " + cmd.place).trim())) "Открыла прогноз погоды${if (cmd.place.isNotBlank()) " в ${cmd.place}" else ""}, $who." else fail
            is LanaAppIntent.Cmd.Web -> if (web(context, cmd.query)) "Ищу «${cmd.query}», $who." else fail
            is LanaAppIntent.Cmd.YouTube -> if (youtube(context, cmd.query)) "Ищу на YouTube «${cmd.query}», $who." else fail
            is LanaAppIntent.Cmd.Music -> if (cmd.query.isBlank()) {
                if (launch(context, "com.google.android.apps.youtube.music") || launch(context, "com.spotify.music") || category(context, Intent.CATEGORY_APP_MUSIC) || youtube(context, "музыка"))
                    "Включаю музыку, $who. Приятного прослушивания!" else fail
            } else {
                val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, cmd.query).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                if (start(context, i) || youtube(context, cmd.query)) "Включаю «${cmd.query}», $who." else fail
            }
            is LanaAppIntent.Cmd.Torch -> {
                val cm = context.getSystemService(CameraManager::class.java) ?: return fail
                val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                    ?: return "На этом планшете нет вспышки для фонарика, $who."
                cm.setTorchMode(id, cmd.on)
                if (cmd.on) "Фонарик включён, $who. Да будет свет!" else "Фонарик выключен, $who."
            }
            is LanaAppIntent.Cmd.Volume -> {
                val am = context.getSystemService(AudioManager::class.java) ?: return fail
                val s = AudioManager.STREAM_MUSIC
                when (cmd.action) {
                    "up" -> { am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, 0); "Сделала громче, $who." }
                    "down" -> { am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, 0); "Сделала тише, $who." }
                    "mute" -> { am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); "Звук выключен, $who. Скажи «включи звук», чтобы вернуть." }
                    "unmute" -> { am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI); "Звук включён, $who." }
                    else -> { am.setStreamVolume(s, am.getStreamMaxVolume(s), AudioManager.FLAG_SHOW_UI); "Громкость на максимум, $who." }
                }
            }
            LanaAppIntent.Cmd.Battery -> {
                val bm = context.getSystemService(BatteryManager::class.java) ?: return fail
                val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (level !in 0..100) return "Не получилось узнать заряд, $who."
                val charging = bm.isCharging
                "Заряд $level процентов, $who" + (if (charging) ", и планшет заряжается." else if (level < 20) ". Пора на зарядку!" else ".")
            }
            is LanaAppIntent.Cmd.Panel -> when (cmd.kind) {
                "wifi" -> if (start(context, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) || start(context, Intent(Settings.ACTION_WIFI_SETTINGS)))
                    "Открыла Wi‑Fi, $who. Android не даёт приложениям переключать его самим — нажми переключатель." else fail
                "bluetooth" -> if (start(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
                    "Открыла Bluetooth, $who. Переключатель — одним касанием." else fail
                else -> if (open(context, "settings")) "Открыла настройки планшета, $who." else fail
            }
            LanaAppIntent.Cmd.Camera -> if (open(context, "camera")) "Открыла камеру, $who. Улыбочку!" else fail
            is LanaAppIntent.Cmd.Tap -> hands(context, who) { it.tap(cmd.target, who) }
            is LanaAppIntent.Cmd.Point -> hands(context, who) { it.point(cmd.target, who) }
            is LanaAppIntent.Cmd.Nav -> hands(context, who) { it.nav(cmd.action, who) }
            is LanaAppIntent.Cmd.Scroll -> hands(context, who) { it.scroll(cmd.forward, who) }
            LanaAppIntent.Cmd.ReadScreen -> hands(context, who) { it.readScreen(who) }
            LanaAppIntent.Cmd.HandsSetup -> if (LanaHandsService.enabled()) "Руки уже включены, $who. Скажи: «нажми …», «назад», «листай вниз», «прочитай экран», «покажи где …»."
                else if (LanaHandsService.openSettings(context)) HANDS_HOWTO.replace("WHO", who) else fail
            LanaAppIntent.Cmd.Help ->
                "На планшете я умею, $who: открыть приложение — «открой WhatsApp»; позвонить — «позвони» и номер; написать — «напиши в Telegram» или «напиши смс»; будильник — «поставь будильник на семь тридцать»; таймер — «таймер на пять минут»; календарь — «добавь в календарь»; маршрут — «маршрут до»; погода, поиск в интернете, YouTube и музыка; фонарик, громче и тише, заряд батареи, Wi‑Fi и Bluetooth, камера. А с «руками» — нажимаю кнопки, листаю, читаю экран и показываю, куда нажать; «стоп» — касание по мне или кнопка тише. Отправку, оплату и звонок всегда подтверждаешь ты."
        }
    }
}
