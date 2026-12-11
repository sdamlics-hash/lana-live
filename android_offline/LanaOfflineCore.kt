package ai.dreibus.lanalive

import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Local-only policy: no credential, endpoint, network client or cloud fallback. */
internal class LanaOfflineCore(
    private val clock: Clock = Clock.systemDefaultZone(),
    private val projectPlan: () -> String? = { null },
    private val conversationHistory: () -> String = { "" },
    private val fullProjectPlan: () -> String? = { null },
) {
    private val addition = Regex(
        """(?:сколько (?:будет|получится) )?($OPERAND)\s*(?:плюс|\+)\s*($OPERAND)(?: сколько (?:будет|получится))?"""
    )
    private val ambiguousNumber = Regex(
        """(?:сколько (?:будет|получится) [+-]?\d{1,12}[,.]\d{1,8}|[+-]?\d{1,12}[,.]\d{1,8} сколько (?:будет|получится))"""
    )

    fun answer(words: String): String {
        if (words.length > 4000) return "Вопрос слишком длинный. Раздели его на части."
        val spoken = words.trim().lowercase(Locale.ROOT).replace('ё', 'е')
        val calculation = spoken.replace(Regex("""^(?:(?:лана|lana|ладно|скажи|пожалуйста)[,\s:]+)+"""), "")
            .trimEnd('.', '?', '!', '…').replace(Regex("""\s+"""), " ")
        addition.matchEntire(calculation)?.let { match ->
            val left = operandValue(match.groupValues[1])
            val right = operandValue(match.groupValues[2])
            return left.add(right).stripTrailingZeros().toPlainString().replace('.', ',') + "."
        }
        if (ambiguousNumber.matches(calculation)) {
            return "Ты имеешь в виду одно число или два числа? Если два, скажи, какое действие нужно."
        }

        val q = normalizedQuestion(spoken)
        if (q.isBlank()) return "Скажи или напиши вопрос."
        val now = ZonedDateTime.now(clock)
        return when (q) {
            "сколько времени", "сколько время", "который час", "какое сейчас время", "сколько сейчас времени", "сколько время сейчас" ->
                "По часам планшета сейчас " + now.format(DateTimeFormatter.ofPattern("HH:mm")) + "."
            "какая сегодня дата", "какое сегодня число", "какой сегодня день" ->
                "Сегодня " + now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu",Locale.forLanguageTag("ru"))) + "."
            "ты тут", "ты здесь", "где ты пропадаешь" -> "Я на связи."
            "привет", "здравствуй", "здравствуйте" -> "Привет! Рада тебя слышать."
            "доброе утро", "я говорю доброе утро" -> "Доброе утро! Как ты?"
            "добрый день", "я говорю добрый день" -> "Добрый день! Рада тебя слышать."
            "добрый вечер", "я говорю добрый вечер" -> "Добрый вечер! Как прошёл день?"
            "спасибо", "ясно спасибо", "понятно спасибо", "хорошо спасибо" -> "Пожалуйста."
            "ты меня слышишь", "ты слышишь меня", "слышишь меня", "меня слышишь", "слышишь" -> "Да, слышу тебя."
            "ты красивая", "ты очень красивая", "какая ты красивая" -> "Спасибо, приятно слышать."
            "ты молодец", "молодец", "хорошо получилось" -> "Спасибо. Рада, что получилось."
            "как дела", "как твои дела", "как твои дела сегодня", "как твое настроение", "хорошо а у тебя" ->
                "Всё хорошо, спасибо, что спросил. Как проходит твой день?"
            "у меня все хорошо", "у меня все хорошо спасибо" -> "Рада это слышать."
            "повторяешь все за мной", "повторяешь все за мной да", "зачем ты повторяешь за мной",
            "ты повторяешь за мной", "ты повторяешь мои вопросы" ->
                "Поняла. Ты ждёшь ответа по смыслу. Задай вопрос ещё раз."
            "совсем некорректно говоришь", "ты говоришь некорректно", "ты меня неправильно поняла" ->
                "Я неверно поняла фразу. Скажи, что именно нужно уточнить."
            "что ты на планшете еще можешь посмотреть", "что ты можешь посмотреть на планшете",
            "что ты видишь на планшете", "что ты умеешь на планшете" ->
                "Могу сказать дату и время, прочитать задачи и заметки из Ланы. Экран других приложений сейчас мне недоступен."
            "повтори ответ", "повтори последний ответ", "что ты только что сказала", "прочитай свой последний ответ" ->
                savedTurns().lastOrNull { it.role == "assistant" }?.content
                    ?: "В переписке пока нет моего ответа, который можно повторить."
            "о чем мы говорили", "что мы обсуждали", "напомни о чем мы говорили", "напомни что мы обсуждали" -> {
                val recent = savedTurns().filter { it.role == "user" }
                    .map { it.content.replace(Regex("""\s+"""), " ").take(125) }
                    .filterNot { normalizedQuestion(it) in recentHistoryQuestions }
                    .takeLast(3)
                if (recent.isEmpty()) "В этой переписке пока нет предыдущих реплик."
                else "Вот твои недавние реплики: " + recent.joinToString("; ") { "«$it»" } + "."
            }
            "план работы над ланой", "какой у нас план по лане", "напомни план работы над ланой",
            "какой план работы над ланой" ->
                projectPlan() ?: PLAN_UNAVAILABLE
            "прочитай план работы", "прочитай план работы над ланой", "прочитай весь план работы",
            "прочитай весь план работы над ланой", "прочитай план работы целиком" ->
                fullProjectPlan()?.takeIf { it.isNotBlank() } ?: PLAN_UNAVAILABLE
            "ты работаешь без сервера", "режим работы", "ты в интернете" -> "Локальный режим. Запросы в облако не отправляются."
            else -> NEED_MODEL
        }
    }
    private fun normalizedQuestion(text: String) = text.lowercase(Locale.ROOT).replace('ё', 'е')
        .replace(Regex("[\\p{P}\\s]+"), " ").trim()
        .replace(Regex("^(?:лана|lana|ладно) "), "")
        .replace(Regex(" (?:лана|lana)$"), "")
        .replace(Regex("^(?:(?:приятно|спасибо|скажи пожалуйста|скажи|пожалуйста) )+"), "")
        .replace(Regex(" пожалуйста$"), "")

    private fun savedTurns(): List<LanaLegacyTurn> =
        conversationHistory().split(Regex("""(?m)(?=^(?:Вы|LANA|Лана): )""")).mapNotNull { entry ->
            val role = when {
                entry.startsWith("Вы: ") -> "user"
                entry.startsWith("LANA: ") || entry.startsWith("Лана: ") -> "assistant"
                else -> return@mapNotNull null
            }
            entry.substringAfter(": ").trim().takeIf { it.isNotBlank() }?.let { LanaLegacyTurn(role, it) }
        }

    companion object {
        private const val PLAN_UNAVAILABLE = "Не получилось открыть план. Он находится в «Память» → «Проект Лана»."
        private val recentHistoryQuestions = setOf("о чем мы говорили", "что мы обсуждали",
            "напомни о чем мы говорили", "напомни что мы обсуждали")
        private val spokenNumbers = listOf("ноль", "один", "два", "три", "четыре", "пять", "шесть",
            "семь", "восемь", "девять", "десять", "одиннадцать", "двенадцать", "тринадцать",
            "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать", "двадцать")
            .withIndex().associate { it.value to it.index }
        private val OPERAND = """[+-]?\d{1,12}(?:[.,]\d{1,8})?|${spokenNumbers.keys.joinToString("|")}"""

        private fun operandValue(value: String) = spokenNumbers[value]?.toBigDecimal()
            ?: value.replace(',', '.').toBigDecimal()


        const val NEED_MODEL = "Для свободного разговора нужна локальная нейросеть. Она ещё не подключена. В облако ничего не отправлено."
        const val REPHRASE = "Я не уверена, что поняла. Можешь сказать чуть иначе?"
        fun boundedHistory(turns: List<LanaLegacyTurn>): List<LanaLegacyTurn> =
            turns.takeLast(4).chunked(2)
                .filter { it.size == 2 && it[0].role == "user" && it[1].role == "assistant" &&
                    it.all { turn -> turn.content.isNotBlank() } }
                .flatten().map { it.copy(content = it.content.take(200)) }

        fun checkedModelReply(question: String, answer: String): String {
            val reply = answer.trim()
            fun normalized(value: String) = value.lowercase(Locale.ROOT).replace('ё', 'е')
                .replace(Regex("[\\p{P}\\s]+"), " ").trim()
            val plain = normalized(reply)
            val prompt = normalized(question).removePrefix("лана ").removePrefix("пожалуйста ")
            val tail = prompt.substringAfter(' ', "")
            val droppedQuestionWord = prompt.substringBefore(' ') in setOf("что", "как", "где", "почему", "зачем", "когда")
            val strippedEcho = droppedQuestionWord && tail.count { it == ' ' } >= 3 && plain == tail
            return if (plain == prompt || plain == normalized(question) || strippedEcho ||
                plain == "текущий вопрос" || plain.startsWith("текущий вопрос ") ||
                plain.startsWith("предыдущие реплики как справка")) REPHRASE else reply
        }
        const val TEAM_DISABLED = "Облачные помощники отключены в локальном режиме. Задание не отправлено."
        fun capability(text: String, original: String?): String? {
            if (original == null) return null
            return if (listOf("OpenAI", "Claude", "Manus", "ChatGPT").any { original.contains(it,true) } &&
                !original.contains("Всей истории",true)) TEAM_DISABLED else original
        }
    }
}
