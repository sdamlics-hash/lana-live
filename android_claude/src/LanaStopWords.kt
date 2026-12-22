package ai.dreibus.lanalive

/** Pure logic: did the owner say a stop word while Lana was talking? Her own voice in the microphone is not a stop. */
internal object LanaStopWords {
    private val words = setOf("стоп", "хватит", "остановись", "остановитесь", "замолчи", "помолчи", "молчи", "тихо", "стой", "достаточно", "перестань", "прекрати")

    /** Stop words Lana says herself in this answer are ignored, otherwise her echo would cut her off. */
    fun heard(text: String, ownAnswer: String): Boolean {
        val own = LanaSmallTalk.normalize(ownAnswer).split(' ').toSet()
        return LanaSmallTalk.normalize(text).split(' ').any { it in words && it !in own }
    }
}
