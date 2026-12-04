package ai.dreibus.lanalive

/** Never transfer a saved credential to a different endpoint. */
internal object LanaSessionConnection {
    fun setupHint(address: String, token: String?, tokenAddress: String? = address): String? =
        when {
            address.isBlank() -> "Открой «Настройки», введи адрес сервера Ланы и нажми «Проверить связь с ядром»."
            token.isNullOrBlank() -> "Открой «Настройки», введи ключ сервера Ланы и нажми «Проверить связь с ядром»."
            address.trim() != tokenAddress?.trim() ->
                "Адрес сервера изменился. В «Настройках» введи ключ для нового адреса и проверь связь."
            else -> null
        }

    fun resolve(address: String, token: String, saved: Pair<String,String>?): Pair<String,String> {
        val root = address.trim()
        if (token.isNotBlank()) return root to token
        return if (saved != null && root.isNotBlank() && saved.first.trim() == root && saved.second.isNotBlank())
            root to saved.second else root to ""
    }
}
