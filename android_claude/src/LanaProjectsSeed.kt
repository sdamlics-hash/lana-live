package ai.dreibus.lanalive

import org.json.JSONArray

/** Starting knowledge base about the owner's projects. Pure logic; stored as ordinary facts, so the owner can delete any of them. */
internal object LanaProjectsSeed {
    const val PREF_DONE = "projects_seed_v1"

    val FACTS: List<String> = listOf(
        "Проект «Лана»: Android-приложение AI Lana, объединяет ChatGPT, Claude, Gemini и торгового бота GOLD Trading «12 апостолов».",
        "Цель Ланы: быть лучше Джарвиса: управлять тремя ИИ и ботами, самой улучшаться, работать с почтой, вести много проектов, ставить задачи ИИ и проверять их.",
        "ИИ проверяют друг друга: Claude проверяет GPT и наоборот, потому что GPT иногда ошибается.",
        "Лану развивает Claude вместе с владельцем; обновления владелец ставит сам зелёной кнопкой в приложении.",
        "Платные вызовы, ключи, подписки, удаление данных и настоящие сделки возможны только с отдельного разрешения владельца.",
        "Ключи ChatGPT и Claude хранятся только в защищённой памяти планшета, их нельзя пересылать и показывать.",
        "Владелец любит работать по одному маленькому шагу, получать короткие точные ответы, тёплое и уважительное общение без извинений.",
        "Вкладки Ланы: Разговор, Задачи, Память, Команда, Настройки.",
        "Проект GOLD Trading «12 апостолов»: торговый бот для золота через API брокера, 12 ролей, код сначала писал GPT.",
        "Цель бота GOLD: скальпинг золота, около 30 сделок в день; пока только демо-счёт, настоящих сделок нет.",
        "В боте GOLD оставлен один сценарий входа: откат по тренду; два старых сценария отключены.",
    )

    /** Adds the seed facts that are not stored yet, seeds first; the owner's own facts keep their order. */
    fun withSeed(state: String): String {
        val current = LanaFacts.parse(state)
        val missing = FACTS.filter { f -> current.none { it.equals(f, ignoreCase = true) } }
        if (missing.isEmpty()) return state
        return JSONArray((missing + current).takeLast(LanaFacts.MAX_FACTS)).toString()
    }

    /** Seeds once per install; safe to call on every use. */
    fun ensure(p: android.content.SharedPreferences) {
        if (p.getBoolean(PREF_DONE, false)) return
        p.edit().putString(LanaFacts.PREF, withSeed(p.getString(LanaFacts.PREF, "[]") ?: "[]")).putBoolean(PREF_DONE, true).apply()
    }
}
