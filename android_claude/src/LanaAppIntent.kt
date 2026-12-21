package ai.dreibus.lanalive

/** Pure parser: a spoken phrase -> a tablet command (apps, time, world, device). No Android imports; unit-tested.
 *  Nothing here performs an action; LanaAppActions does that and never sends, calls or pays on its own. */
internal object LanaAppIntent {
    sealed class Cmd {
        data class Open(val app: String, val spoken: String) : Cmd() // app = known key, or "" = search installed apps by name
        data class Dial(val number: String?, val name: String) : Cmd()
        data class Sms(val number: String?, val text: String) : Cmd()
        data class Share(val app: String, val text: String) : Cmd()
        data class Email(val text: String) : Cmd()
        data class Alarm(val hour: Int, val minute: Int) : Cmd() // hour = -1: open the alarm list
        data class Timer(val seconds: Int) : Cmd() // 0: open the timer screen
        data class Calendar(val title: String) : Cmd()
        data class Navigate(val place: String) : Cmd()
        data class MapShow(val place: String) : Cmd()
        data class Weather(val place: String) : Cmd()
        data class Web(val query: String) : Cmd()
        data class YouTube(val query: String) : Cmd()
        data class Music(val query: String) : Cmd()
        data class Torch(val on: Boolean) : Cmd()
        data class Volume(val action: String) : Cmd() // up, down, mute, unmute, max
        object Battery : Cmd()
        data class Panel(val kind: String) : Cmd() // wifi, bluetooth, settings
        object Camera : Cmd()
        object Help : Cmd()
        // 1147 «руки»: Android accessibility service; the owner switches it on once.
        data class Tap(val target: String) : Cmd()
        data class Point(val target: String) : Cmd()
        data class Nav(val action: String) : Cmd() // back, home, recents, notifications
        data class Scroll(val forward: Boolean) : Cmd()
        object ReadScreen : Cmd()
        object HandsSetup : Cmd()
    }

    /** Buttons Lana never presses herself: the owner confirms sending, paying, deleting. */
    private val dangerous = Regex("(отправ|оплат|плат[её]ж|купи|покуп|заказ|удал|стер|перевест|перевод|подтверд|подпис|выйти из аккаунт|send|pay|buy|order|delete|remove|confirm|transfer|checkout|purchase|sign out|log out)")
    fun dangerous(label: String): Boolean = dangerous.containsMatchIn(normalize(label))

    /** key -> spoken names (normalized, lower case). */
    val apps: Map<String, List<String>> = linkedMapOf(
        "whatsapp" to listOf("whatsapp", "ватсап", "ватсапп", "вотсап", "вацап", "воцап", "ватсапе", "вотсапе", "вацапе", "whats app"),
        "telegram" to listOf("telegram", "телеграм", "телеграмм", "телеграме", "телеграмме", "телега", "телегу"),
        "gmail" to listOf("gmail", "почту", "почта", "почте", "джимейл", "электронную почту"),
        "youtube" to listOf("youtube", "ютуб", "ютюб", "ютубе", "ютьюб"),
        "chrome" to listOf("chrome", "хром", "браузер", "гугл хром", "интернет"),
        "maps" to listOf("карты", "карту", "google maps", "гугл карты", "гугл карту"),
        "obsidian" to listOf("obsidian", "обсидиан"),
        "calculator" to listOf("калькулятор"),
        "contacts" to listOf("контакты"),
        "camera" to listOf("камеру", "камера"),
        "gallery" to listOf("галерею", "галерея", "фото", "фотографии"),
        "calendar" to listOf("календарь"),
        "clock" to listOf("часы", "будильники"),
        "settings" to listOf("настройки"),
        "phone" to listOf("телефон", "звонилку"),
        "messages" to listOf("сообщения", "смс"),
        "spotify" to listOf("spotify", "спотифай"),
        "chatgpt" to listOf("chatgpt", "чат gpt", "чат джипити", "джипити", "чат гпт"),
        "claude" to listOf("claude", "клод", "клода"),
        "gemini" to listOf("gemini", "джемини", "гемини"),
        "play" to listOf("play market", "плей маркет", "гугл плей", "play store"),
        "files" to listOf("файлы", "мои файлы"),
        "instagram" to listOf("instagram", "инстаграм"),
        "facebook" to listOf("facebook", "фейсбук"),
        "viber" to listOf("viber", "вайбер"),
        "tiktok" to listOf("tiktok", "тикток", "тик ток"),
    )

    private val numberWords = mapOf(
        "ноль" to 0, "один" to 1, "одну" to 1, "одна" to 1, "два" to 2, "две" to 2, "три" to 3, "четыре" to 4, "пять" to 5,
        "шесть" to 6, "семь" to 7, "восемь" to 8, "девять" to 9, "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "пятнадцать" to 15, "двадцать" to 20, "тридцать" to 30, "сорок" to 40, "сорок пять" to 45, "пятьдесят" to 50,
    )

    fun normalize(text: String): String =
        text.lowercase().replace('ё', 'е').replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun clean(text: String): String {
        var q = normalize(text)
        var changed = true
        while (changed) {
            changed = false
            for (p in listOf("лана ", "пожалуйста ", "можешь ", "ты можешь ", "будь добра ", "давай ", "а ")) if (q.startsWith(p)) { q = q.removePrefix(p).trim(); changed = true }
            for (s in listOf(" пожалуйста", " лана")) if (q.endsWith(s)) { q = q.removeSuffix(s).trim(); changed = true }
        }
        // spoken numbers -> digits ("семь тридцать" -> "7 30")
        for ((w, n) in numberWords.entries.sortedByDescending { it.key.length }) q = q.replace(Regex("(?<=^| )$w(?= |$)"), n.toString())
        return q
    }

    private fun after(q: String, vararg starts: String): String? {
        for (s in starts) if (q == s.trim() || q.startsWith(s)) return q.removePrefix(s).trim()
        return null
    }

    fun appKey(name: String): String? {
        val n = name.trim().removePrefix("приложение ").trim()
        return apps.entries.firstOrNull { (_, names) -> n in names }?.key
    }

    private fun phone(raw: String): String? {
        val m = Regex("\\+?\\d[\\d\\s()-]{2,}\\d").find(raw) ?: return null
        val digits = m.value.filter { it.isDigit() || it == '+' }
        return if (digits.count { it.isDigit() } >= 3) digits else null
    }

    fun parse(raw: String): Cmd? {
        if (raw.length > 400) return null
        val q = clean(raw)
        if (q.isBlank()) return null
        hands(q)?.let { return it }

        if (q in setOf("что ты умеешь на планшете", "что ты умеешь с приложениями", "какие приложения ты умеешь открывать", "какие приложения ты знаешь", "команды планшета", "что ты умеешь делать на планшете", "что ты умеешь руками"))
            return Cmd.Help

        // Torch
        if (Regex("(?<=^| )фонар(ик|ь)?( |$)").containsMatchIn(q) && q.split(' ').size <= 4) {
            return Cmd.Torch(!Regex("^(выключи|погаси|отключи|убери)").containsMatchIn(q))
        }
        // Volume
        when (q) {
            "громче", "погромче", "сделай громче", "сделай погромче", "прибавь звук", "прибавь громкость", "увеличь громкость", "еще громче" -> return Cmd.Volume("up")
            "тише", "потише", "сделай тише", "сделай потише", "убавь звук", "убавь громкость", "уменьши громкость", "еще тише" -> return Cmd.Volume("down")
            "выключи звук", "отключи звук", "без звука", "беззвучный режим", "включи беззвучный режим" -> return Cmd.Volume("mute")
            "включи звук" -> return Cmd.Volume("unmute")
            "максимальная громкость", "громкость на максимум", "на полную громкость", "сделай на полную", "громкость максимум" -> return Cmd.Volume("max")
        }
        // Battery
        if ((q.contains("заряд") || q.contains("батаре") || q.contains("аккумулятор")) && q.split(' ').size <= 6 &&
            !q.startsWith("купи") && !q.startsWith("напиши")) return Cmd.Battery

        // Timer
        if (q.contains("таймер") || q.startsWith("засеки")) {
            var s = 0
            Regex("(\\d{1,3}) (час|часа|часов)( |$)").find(q)?.let { s += it.groupValues[1].toInt() * 3600 }
            Regex("(\\d{1,3}) (минут|минуты|минуту|мин)( |$)").find(q)?.let { s += it.groupValues[1].toInt() * 60 }
            Regex("(\\d{1,3}) (секунд|секунды|секунду|сек)( |$)").find(q)?.let { s += it.groupValues[1].toInt() }
            if (s == 0) when {
                q.contains("полчаса") -> s = 1800
                Regex("(^| )на час( |$)").containsMatchIn(q) -> s = 3600
                Regex("(^| )на минуту( |$)").containsMatchIn(q) -> s = 60
                Regex("(^| )на (\\d{1,3})$").find(q) != null -> s = Regex("(^| )на (\\d{1,3})$").find(q)!!.groupValues[2].toInt() * 60
            }
            return Cmd.Timer(s.coerceIn(0, 24 * 3600))
        }
        // Alarm
        if (q.contains("будильник") || q.startsWith("разбуди меня")) {
            val m = Regex("(?:на|в|к) (\\d{1,2})(?: (?:часов|часа|час))?(?: (\\d{1,2}))?(?: (?:минут|минуты|минуту))?(?: (утра|вечера|дня|ночи))?").find(q)
                ?: Regex("(?<=^| )(\\d{1,2})(?: (\\d{1,2}))?(?: (утра|вечера|дня|ночи))?$").find(q)
            if (m == null) return Cmd.Alarm(-1, 0)
            var h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toIntOrNull() ?: 0
            val part = m.groupValues[3]
            if ((part == "вечера" || part == "дня") && h in 1..11) h += 12
            if (part == "ночи" && h == 12) h = 0
            if (h !in 0..23 || min !in 0..59) return Cmd.Alarm(-1, 0)
            return Cmd.Alarm(h, min)
        }
        // Weather
        if ((q.contains("погода") || q.contains("погоду") || q.contains("погоде") || q.contains("погодой")) && q.split(' ').size <= 8) {
            val place = Regex("(?:^| )(?:в|во) ([\\p{L} -]{2,40})$").find(q)?.groupValues?.get(1)?.trim()
                ?.takeUnless { it.startsWith("выходн") || it in setOf("понедельник", "вторник", "среду", "четверг", "пятницу", "субботу", "воскресенье") } ?: ""
            return Cmd.Weather(place)
        }
        // Navigation and map
        after(q, "проложи маршрут до ", "проложи маршрут в ", "проложи маршрут к ", "маршрут до ", "маршрут в ", "маршрут к ",
            "как доехать до ", "как добраться до ", "как доехать в ", "как добраться в ", "навигация до ", "навигация в ", "навигатор до ", "поехали до ", "поехали в ", "веди до ", "веди меня до ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Navigate(it) }
        after(q, "покажи на карте ", "найди на карте ", "покажи на картах ", "найди на картах ", "открой на карте ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.MapShow(it) }
        // YouTube and music
        after(q, "включи на ютубе ", "найди на ютубе ", "открой на ютубе ", "поставь на ютубе ", "покажи на ютубе ", "ютуб ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.YouTube(it) }
        Regex("^(?:включи|найди|покажи|поставь) (.+) на (?:ютубе|youtube)$").find(q)?.let { return Cmd.YouTube(it.groupValues[1]) }
        if (q in setOf("включи музыку", "поставь музыку", "включи какую нибудь музыку", "музыку", "хочу музыку", "включи песню", "включи радио")) return Cmd.Music("")
        after(q, "включи музыку ", "поставь музыку ", "включи песню ", "включи песни ", "поставь песню ", "включи трек ", "включи альбом ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Music(it) }
        // Web search
        after(q, "найди в интернете ", "поищи в интернете ", "найди в гугле ", "поищи в гугле ", "загугли ", "погугли ", "поищи ", "найди в сети ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Web(it) }

        // Messages: never sent automatically, the composer opens for review
        after(q, "напиши смс ", "отправь смс ", "напиши эсэмэс ", "смс ")?.let { rest ->
            val number = phone(raw)
            val text = rest.replace(Regex("^(на номер |номеру |на )"), "").replace(Regex("[\\d ]{3,}"), " ").replace(Regex("^(с текстом |текст )"), "").trim()
            return Cmd.Sms(number, text)
        }
        Regex("^(?:напиши|отправь|скинь) (?:в|во) ([\\p{L} ]+?)(?: (.+))?$").find(q)?.let { m ->
            val words = m.groupValues[1].split(' ')
            for (n in words.size downTo 1) {
                val key = appKey(words.take(n).joinToString(" "))
                if (key == "whatsapp" || key == "telegram" || key == "viber") {
                    val text = (words.drop(n).joinToString(" ") + " " + m.groupValues[2]).trim().replace(Regex("^(сообщение |текст )"), "")
                    return Cmd.Share(key, text)
                }
            }
        }
        after(q, "напиши письмо", "отправь письмо", "напиши на почту", "напиши емейл", "напиши имейл")?.let { return Cmd.Email(it.replace(Regex("^(с текстом |текст )"), "").trim()) }
        after(q, "позвони ", "набери ", "набери номер ", "позвонить ")?.let { rest ->
            return Cmd.Dial(phone(raw), rest.replace(Regex("^(на номер |номер |по номеру )"), "").replace(Regex("[\\d ]{3,}"), "").trim())
        }
        if (q in setOf("позвони", "набери номер", "хочу позвонить")) return Cmd.Dial(null, "")

        // Calendar
        after(q, "добавь в календарь ", "запиши в календарь ", "внеси в календарь ", "создай событие ", "добавь событие ", "новое событие ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Calendar(it) }
        // Camera
        if (q in setOf("сфотографируй", "сделай фото", "сделай снимок", "сделай фотографию", "открой камеру", "включи камеру", "запусти камеру")) return Cmd.Camera
        // Wi-Fi / Bluetooth
        val wifi = Regex("(вай ?фай|wi ?fi|wifi|вайфай)").containsMatchIn(q)
        val bt = Regex("(блютуз|блютус|bluetooth)").containsMatchIn(q)
        if ((wifi || bt) && Regex("^(открой|включи|выключи|отключи|настрой|подключи|покажи|настройки)").containsMatchIn(q))
            return Cmd.Panel(if (wifi) "wifi" else "bluetooth")
        if (q in setOf("открой настройки", "настройки планшета", "открой настройки планшета", "открой системные настройки")) return Cmd.Panel("settings")

        // Open an app
        after(q, "открой приложение ", "запусти приложение ", "открой ", "запусти ", "включи ", "зайди в ", "перейди в ")?.let { name ->
            if (name.isBlank()) return null
            val key = appKey(name)
            if (key != null) return Cmd.Open(key, name)
            val opener = q.startsWith("открой") || q.startsWith("запусти")
            if (opener && name.split(' ').size <= 3) return Cmd.Open("", name)
        }
        return null
    }

    private fun hands(q: String): Cmd? {
        when (q) {
            "назад", "вернись назад", "шаг назад", "нажми назад" -> return Cmd.Nav("back")
            "домой", "на главный экран", "главный экран", "на рабочий стол", "нажми домой" -> return Cmd.Nav("home")
            "последние приложения", "недавние приложения", "покажи открытые приложения" -> return Cmd.Nav("recents")
            "открой уведомления", "покажи уведомления", "уведомления" -> return Cmd.Nav("notifications")
            "листай вниз", "листай", "прокрути вниз", "пролистай вниз", "дальше листай", "вниз" -> return Cmd.Scroll(true)
            "листай вверх", "прокрути вверх", "пролистай вверх", "вверх" -> return Cmd.Scroll(false)
            "прочитай экран", "что на экране", "прочитай что на экране", "что ты видишь на экране", "что написано на экране" -> return Cmd.ReadScreen
            "включи руки", "настрой руки", "дай себе руки", "включи управление экраном", "руки" -> return Cmd.HandsSetup
        }
        after(q, "покажи где ", "покажи куда нажать ", "где кнопка ", "где находится кнопка ", "подскажи где ", "покажи кнопку ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Point(it.removePrefix("кнопка ").trim()) }
        after(q, "нажми на кнопку ", "нажми кнопку ", "нажми на ", "нажми ", "кликни на ", "кликни ", "тапни ", "выбери пункт ")
            ?.takeIf { it.isNotBlank() }?.let { return Cmd.Tap(it) }
        return null
    }

    fun timeText(h: Int, m: Int) = "%02d:%02d".format(h, m)

    fun durationText(seconds: Int): String {
        val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts += "$h ч"
        if (m > 0) parts += "$m мин"
        if (s > 0) parts += "$s с"
        return parts.joinToString(" ")
    }
}
