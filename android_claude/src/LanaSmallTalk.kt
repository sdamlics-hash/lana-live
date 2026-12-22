package ai.dreibus.lanalive

/** Instant local answers for trivial phrases, so no paid call is made. Whole-phrase match only; anything else goes on. */
internal object LanaSmallTalk {
    private val greeting = setOf("привет", "привет лана", "здравствуй", "здравствуй лана", "здравствуйте", "добрый день", "добрый вечер", "доброе утро", "доброй ночи", "хай", "салют")
    private val howAreYou = setOf("как дела", "как ты", "как жизнь", "как настроение", "как поживаешь", "как у тебя дела", "как твои дела")
    private val thanks = setOf("спасибо", "спасибо лана", "благодарю", "спасибо большое", "молодец", "умница", "ты молодец")
    private val bye = setOf("пока", "до свидания", "до встречи", "спокойной ночи", "увидимся", "до скорого")
    private val ack = setOf("ладно", "хорошо", "ок", "окей", "понятно", "ясно", "отлично", "понял", "принято", "давай")
    private val whoAmI = setOf("как меня зовут", "ты знаешь как меня зовут", "помнишь как меня зовут", "кто я")
    private val whoAreYou = setOf("как тебя зовут", "кто ты", "ты кто", "представься")
    private val here = setOf("ты тут", "ты здесь", "лана", "алло", "ты слышишь меня", "слышишь меня", "ты меня слышишь")

    fun normalize(text: String): String =
        text.lowercase().replace('ё', 'е').replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

    /** @param variant any int (e.g. time based) to vary the wording. */
    fun reply(question: String, owner: String = LanaClaudeRoute.DEFAULT_ADDRESS, variant: Int = 0): String? {
        val plain = normalize(question).removePrefix("лана ").removeSuffix(" лана").trim()
        // The recognizer often hears «Лана» as «ладно»/«Ваня»: drop it when a greeting is left.
        val unheard = plain.replace(Regex("^(ладно|ваня|ванна) | (ладно|ваня|ванна)$"), "")
        val q = if (unheard in greeting || unheard in howAreYou) unheard else plain
        val who = owner.ifBlank { "друг" }
        fun pick(vararg options: String) = options[Math.floorMod(variant, options.size)]
        return when {
            q == "доброе утро" -> pick("Доброе утро, $who! Рада тебя слышать.", "Доброе утро, $who! Как спалось?")
            q == "добрый вечер" -> "Добрый вечер, $who! Я на связи."
            q in greeting -> pick("Привет, $who! Рада тебя слышать.", "Здравствуй, $who! Как твоё настроение?", "Привет, $who! Я на связи.")
            q in howAreYou -> pick("У меня всё отлично, $who, особенно когда мы вместе работаем. А у тебя?", "Прекрасно, $who! Готова помогать. Как ты?")
            q in thanks -> pick("Всегда пожалуйста, $who!", "Рада стараться, $who!", "Мне приятно, $who.")
            q in bye -> pick("До встречи, $who! Я рядом.", "Пока, $who! Заглядывай.")
            q in ack -> pick("Хорошо, $who.", "Поняла, $who.", "Договорились.")
            q in whoAmI -> "Тебя зовут $who. Я запомнила."
            q in whoAreYou -> "Я Лана, твоя помощница и друг."
            q in here -> pick("Да, $who, я здесь.", "Слушаю тебя, $who.", "Я тут, $who.")
            else -> null
        }
    }
}
