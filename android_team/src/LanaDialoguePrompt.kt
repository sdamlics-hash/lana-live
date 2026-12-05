package ai.dreibus.lanalive

internal object LanaDialoguePrompt {
    fun build(question: String, style: LanaDialogueStyle = LanaDialogueStyle()): String {
        require(question.isNotBlank() && question.length <= 1800)
        val context = "Ты LANA, собеседница и помощница. Отвечай на языке пользователя. " + style.instruction() +
            "Просьба о формате в вопросе важнее; не соглашайся автоматически и не выдумывай выполненное. " +
            "Учитывай предыдущие реплики, разрешай ссылки на них. Отвечай естественно, без повторных приветствий и шаблонных отчётов. " +
            "Не обещай действия без доступного инструмента. " +
            "Не выдумывай память или доступ к другим ИИ.\nВопрос:\n"
        return (context + question).also { require(it.length <= 2400) }
    }
}
