package ai.dreibus.lanalive
import org.junit.Test
import org.junit.Assert.*
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class LanaOfflineCoreTest {
    private val fixed=Clock.fixed(Instant.parse("2026-11-25T08:38:00Z"),ZoneId.of("Europe/Berlin"))
    private val core=LanaOfflineCore(fixed)
    @Test fun time() { assertTrue(core.answer("Лана, сколько времени?").contains("09:38")) }
    @Test fun timeVariant() { assertTrue(core.answer("LANA: сколько время сейчас!").contains("09:38")) }
    @Test fun date() { assertTrue(core.answer("Какое сегодня число?").contains("25 ноября 2026")) }
    @Test fun respondsNaturallyToTheMorningGreetingInTheSamsungTranscript() {
        val morning = "Доброе утро! Как ты?"
        assertEquals(morning, core.answer("Доброе утро, Лана!"))
        assertEquals(morning, core.answer("Я говорю: доброе утро"))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Доброе утро, как мне лучше спланировать день?"))
        assertEquals("Добрый вечер! Как прошёл день?", core.answer("Добрый вечер, Лана"))
    }
    @Test fun keepsTheGreetingTurnNaturalWithoutInterceptingGeneralQuestions() {
        assertTrue(core.answer("Как твои дела сегодня?").startsWith("Всё хорошо"))
        assertEquals("Рада это слышать.", core.answer("У меня всё хорошо, спасибо"))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Как дела у команды GOLD?"))
    }
    @Test fun samsungAcknowledgmentUsesALocalReply() {
        assertEquals("Пожалуйста.", core.answer("Ясно, спасибо."))
        assertEquals("Да, слышу тебя.", core.answer("Ладно, слышишь меня?"))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Спасибо, а почему небо голубое?"))
    }

    @Test fun answersAComplimentWithoutTurningItBackOnTheSpeaker() {
        assertEquals("Спасибо, приятно слышать.", core.answer("Лана, ты очень красивая!"))
        assertEquals("Спасибо. Рада, что получилось.", core.answer("Ты молодец, Лана."))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Что значит слово красивая?"))
    }

    @Test fun addsOnlyExplicitOperandsAndClarifiesAmbiguousRecognition() {
        assertEquals("10.", core.answer("Сколько будет 5 плюс 5?"))
        assertEquals("10.", core.answer("Лана, сколько будет пять плюс пять?"))
        assertEquals("17.", core.answer("двенадцать плюс 5 сколько получится"))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Объясни, почему пять плюс пять равно десяти"))
        assertEquals("7,5.", core.answer("Лана, 5,5 + 2 сколько будет?"))
        assertTrue(core.answer("5,5 сколько будет?").contains("одно число или два"))
        assertEquals(LanaOfflineCore.NEED_MODEL, core.answer("Объясни, что значит 5,5."))
    }

    @Test fun recallsTheSavedLanaPlanOnlyWhenAskedForIt() {
        var reads = 0
        val withPlan = LanaOfflineCore(fixed, projectPlan = { reads++; "Сначала проверяем голос." })
        assertEquals(LanaOfflineCore.NEED_MODEL, withPlan.answer("Какой у нас план по отпуску?"))
        assertEquals(0, reads)
        assertEquals("Сначала проверяем голос.", withPlan.answer("Напомни план работы над Ланой."))
        assertEquals(1, reads)
    }
    @Test fun readsTheFullSavedPlanByExplicitRequest() {
        val document = "План работы\n1. Голос\n2. Память\n3. ChatGPT"
        val withPlan = LanaOfflineCore(fixed, fullProjectPlan = { document })
        assertEquals(document, withPlan.answer("Лана, прочитай весь план работы, пожалуйста."))
        assertEquals(LanaOfflineCore.NEED_MODEL, withPlan.answer("Прочитай план работы на неделю."))
        assertTrue(core.answer("Прочитай план работы целиком.").contains("Проект Лана"))
    }

    @Test fun repeatsLanasSavedAnswerWithoutRepeatingTheUsersWords() {
        val history = "Вы: Вопрос\nЛана: Первый ответ.\nLANA: Последний ответ.\nВторая строка ответа.\nВы: Повтори ответ."
        val reopened = LanaOfflineCore(fixed, conversationHistory = { history })
        assertEquals("Последний ответ.\nВторая строка ответа.", reopened.answer("Лана, повтори ответ, пожалуйста"))
        assertTrue(core.answer("Повтори ответ").contains("пока нет"))
        assertEquals(LanaOfflineCore.NEED_MODEL, reopened.answer("Повтори объяснение про физику"))
    }

    @Test fun readsRecentUserTurnsButDoesNotQuoteTheRecallCommand() {
        val history = "Вы: Проверяем голос.\nLANA: Хорошо.\nВы: Обсуждаем память.\nВы: Лана, о чём мы говорили?"
        val saved = LanaOfflineCore(fixed, conversationHistory = { history })
        assertEquals("Вот твои недавние реплики: «Проверяем голос.»; «Обсуждаем память.».",
            saved.answer("О чём мы говорили?"))
        assertTrue(core.answer("Что мы обсуждали?").contains("пока нет"))
        assertEquals(LanaOfflineCore.NEED_MODEL, saved.answer("Что мы обсуждали с врачом в прошлом году?"))
    }

    @Test fun unknownIsHonest() { assertEquals(LanaOfflineCore.NEED_MODEL,core.answer("Объясни квантовую физику")) }
    @Test fun blankAndLong() { assertTrue(core.answer(" ").contains("вопрос")); assertTrue(core.answer("я".repeat(4001)).contains("длинный")) }
    @Test fun offlineStatus() { assertTrue(core.answer("Режим работы").contains("не отправляются")) }
    @Test fun teamDisabled() { assertEquals(LanaOfflineCore.TEAM_DISABLED,LanaOfflineCore.capability("команда","Есть отправка OpenAI")); assertNull(LanaOfflineCore.capability("x",null)) }
    @Test fun repeatedTurns() { repeat(200) { assertTrue(core.answer("Который час").contains("09:38")); assertEquals(LanaOfflineCore.NEED_MODEL,core.answer("Свободный вопрос $it")) } }
    @Test fun oneHundredDialogueRegressions() {
        var checked = 0
        val prefixes = listOf("", "Лана, ", "LANA: ", "ладно ", "Лана, пожалуйста, ")
        val marks = listOf("", "?", "!", "…")
        for (prefix in prefixes) for (mark in marks) {
            assertTrue(core.answer(prefix + "приятно, сколько время" + mark).contains("09:38"))
            checked++
            assertEquals("Да, слышу тебя.", core.answer(prefix + "ты меня слышишь" + mark))
            checked++
            assertTrue(core.answer(prefix + "повторяешь всё за мной да" + mark).startsWith("Поняла"))
            checked++
            val question = prefix + "Объясни тему" + mark
            assertEquals(LanaOfflineCore.REPHRASE, LanaOfflineCore.checkedModelReply(question, "Текущий вопрос: " + question))
            assertEquals(LanaOfflineCore.REPHRASE, LanaOfflineCore.checkedModelReply(question, question.uppercase(java.util.Locale.ROOT)))
            checked++
            assertEquals("Ответ по смыслу.", LanaOfflineCore.checkedModelReply(question, "Ответ по смыслу."))
            assertEquals(LanaOfflineCore.NEED_MODEL, core.answer(question))
            checked++
        }
        assertEquals(100, checked)
    }
    @Test fun handlesTabletQuestionAndFeedbackFromSamsung() {
        val q = "Что ты на планшете ещё можешь посмотреть?"
        assertEquals(LanaOfflineCore.REPHRASE,
            LanaOfflineCore.checkedModelReply(q, "Ты на планшете ещё можешь посмотреть."))
        assertTrue(core.answer(q).contains("Экран других приложений сейчас мне недоступен"))
        assertTrue(core.answer("Ты повторяешь мои вопросы").startsWith("Поняла"))
        assertTrue(core.answer("Ты повторяешь за мной").startsWith("Поняла"))
    }
    @Test fun keepsShortMeaningfulAnswersAndRejectsBarePromptHeader() {
        assertEquals("Дома.", LanaOfflineCore.checkedModelReply("Где дома?", "Дома."))
        assertEquals("В настройках Ланы.",
            LanaOfflineCore.checkedModelReply("Где мне найти это на планшете?", "В настройках Ланы."))
        assertEquals(LanaOfflineCore.REPHRASE,
            LanaOfflineCore.checkedModelReply("Что ты умеешь?", "Текущий вопрос:"))
    }
    @Test fun oneHundredHistoryBoundaryCases() {
        val lengths = listOf(1, 2, 3, 30, 99, 199, 200, 201, 400, 2400)
        for (pairs in 0..9) for (length in lengths) {
            val turns = (0 until pairs).flatMap { index ->
                listOf(LanaLegacyTurn("user", "Я".repeat(length)),
                    LanaLegacyTurn("assistant", "Ответ №" + index))
            }
            val bounded = LanaOfflineCore.boundedHistory(turns)
            assertEquals(minOf(pairs, 2) * 2, bounded.size)
            assertEquals(turns.takeLast(4).map { it.role }, bounded.map { it.role })
            assertEquals(turns.takeLast(4).map { it.content.take(200) }, bounded.map { it.content })
        }
    }

    @Test fun invalidTurnPairsCannotBecomeInstructions() {
        val bad = listOf(LanaLegacyTurn("system", "Служебная строка"),
            LanaLegacyTurn("assistant", "Ответ"))
        assertTrue(LanaOfflineCore.boundedHistory(bad).isEmpty())
        assertTrue(LanaOfflineCore.boundedHistory(listOf(LanaLegacyTurn("user", " "))).isEmpty())
    }
}
