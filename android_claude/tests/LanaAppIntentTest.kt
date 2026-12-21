package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ai.dreibus.lanalive.LanaAppIntent.Cmd

class LanaAppIntentTest {
    private fun p(s: String) = LanaAppIntent.parse(s)

    @Test fun openKnownApps() {
        assertEquals(Cmd.Open("whatsapp", "ватсап"), p("Лана, открой ватсап"))
        assertEquals("telegram", (p("Запусти Телеграм.") as Cmd.Open).app)
        assertEquals("obsidian", (p("открой obsidian") as Cmd.Open).app)
        assertEquals("youtube", (p("открой ютуб пожалуйста") as Cmd.Open).app)
        assertEquals(Cmd.Open("", "сбербанк"), p("открой сбербанк"))
    }
    @Test fun lanaOwnPhrasesNotIntercepted() {
        for (q in listOf("Прочитай мои задачи", "Привет", "как дела", "Почему небо голубое", "Запомни: купить хлеб", "добавь задачу позвонить маме",
                "расскажи про золото", "что ты умеешь", "включи режим разговора", "найди задачу номер 2", "сколько будет 2 плюс 2"))
            assertNull(q, p(q))
    }
    @Test fun alarms() {
        assertEquals(Cmd.Alarm(7, 30), p("Поставь будильник на 7:30"))
        assertEquals(Cmd.Alarm(7, 0), p("поставь будильник на семь"))
        assertEquals(Cmd.Alarm(7, 30), p("поставь будильник на семь тридцать"))
        assertEquals(Cmd.Alarm(19, 15), p("будильник на 7 15 вечера"))
        assertEquals(Cmd.Alarm(6, 45), p("разбуди меня в 6 часов 45 минут"))
        assertEquals(Cmd.Alarm(-1, 0), p("открой будильник"))
    }
    @Test fun timers() {
        assertEquals(Cmd.Timer(300), p("Таймер на 5 минут"))
        assertEquals(Cmd.Timer(300), p("поставь таймер на пять минут"))
        assertEquals(Cmd.Timer(1800), p("таймер на полчаса"))
        assertEquals(Cmd.Timer(3600 + 1200), p("засеки 1 час 20 минут"))
        assertEquals(Cmd.Timer(30), p("таймер на 30 секунд"))
    }
    @Test fun worldAndDevice() {
        assertEquals(Cmd.Weather(""), p("Какая погода?"))
        assertEquals(Cmd.Weather("берлине"), p("какая погода в берлине"))
        assertEquals(Cmd.Navigate("albstraße 79"), p("Проложи маршрут до Albstraße 79"))
        assertEquals(Cmd.Web("цена золота"), p("найди в интернете цена золота"))
        assertEquals(Cmd.YouTube("новости"), p("включи на ютубе новости"))
        assertEquals(Cmd.Music(""), p("включи музыку"))
        assertEquals(Cmd.Torch(true), p("Включи фонарик"))
        assertEquals(Cmd.Torch(false), p("выключи фонарик"))
        assertEquals(Cmd.Volume("up"), p("громче"))
        assertEquals(Cmd.Volume("down"), p("Сделай тише"))
        assertEquals(Cmd.Battery, p("сколько заряда"))
        assertEquals(Cmd.Panel("wifi"), p("включи вай-фай"))
        assertEquals(Cmd.Panel("bluetooth"), p("открой блютуз"))
        assertEquals(Cmd.Camera, p("сфотографируй"))
        assertEquals(Cmd.Help, p("что ты умеешь на планшете"))
    }
    @Test fun communicationNeverSendsAlone() {
        assertEquals(Cmd.Dial("+4917612345", "маме"), p("позвони маме +49 176 12345"))
        assertEquals(Cmd.Dial(null, "маме"), p("позвони маме"))
        assertEquals("привет", (p("напиши смс 0176 1234567 привет") as Cmd.Sms).text)
        assertEquals(Cmd.Share("whatsapp", "буду через час"), p("напиши в ватсап буду через час"))
        assertEquals(Cmd.Share("telegram", "привет"), p("напиши в телеграм привет"))
        assertEquals(Cmd.Calendar("врач завтра в 10"), p("добавь в календарь врач завтра в 10"))
    }
    @Test fun hands() {
        assertEquals(Cmd.Tap("поиск"), p("Нажми поиск"))
        assertEquals(Cmd.Tap("войти"), p("нажми на кнопку войти"))
        assertEquals(Cmd.Point("настройки"), p("покажи где настройки"))
        assertEquals(Cmd.Nav("back"), p("назад"))
        assertEquals(Cmd.Nav("home"), p("Лана, на главный экран"))
        assertEquals(Cmd.Scroll(true), p("листай вниз"))
        assertEquals(Cmd.Scroll(false), p("прокрути вверх"))
        assertEquals(Cmd.ReadScreen, p("что на экране"))
        assertEquals(Cmd.HandsSetup, p("включи руки"))
    }
    @Test fun dangerousButtonsAreLeftToOwner() {
        for (b in listOf("Отправить", "Оплатить 12 €", "Купить сейчас", "Удалить", "Send", "Pay now", "Подтвердить перевод", "Оформить заказ"))
            org.junit.Assert.assertTrue(b, LanaAppIntent.dangerous(b))
        for (b in listOf("Поиск", "Войти", "Назад", "Настройки", "Новости"))
            org.junit.Assert.assertFalse(b, LanaAppIntent.dangerous(b))
    }
    @Test fun durations() {
        assertEquals("5 мин", LanaAppIntent.durationText(300))
        assertEquals("07:05", LanaAppIntent.timeText(7, 5))
    }
}
