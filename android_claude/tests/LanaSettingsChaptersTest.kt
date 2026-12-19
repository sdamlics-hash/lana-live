package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanaSettingsChaptersTest {
    @Test fun splitFindsFourChapters() {
        val t = listOf("Адрес", "Голос", "Скачать локальную модель Qwen3 (один раз)", "Claude: ключ не задан", "Импорт локальной модели Qwen3", "Сохранить копию", "Как разговаривает Лана", "Короткие")
        assertEquals(listOf(0, 2, 4, 6), LanaSettingsChapters.split(t))
    }
    @Test fun unexpectedLayoutIsLeftAlone() {
        assertNull(LanaSettingsChapters.split(listOf("a", "b")))
        assertNull(LanaSettingsChapters.split(listOf("Импорт локальной модели", "Скачать локальную модель", "Как разговаривает Лана")))
        assertNull(LanaSettingsChapters.split(listOf("x", "Скачать локальную модель", "Как разговаривает Лана", "Импорт локальной модели")))
    }
}
