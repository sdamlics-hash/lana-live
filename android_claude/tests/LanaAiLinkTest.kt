package ai.dreibus.lanalive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanaAiLinkTest {
    @Test fun startsOfflineAndQuiet() {
        val l = LanaAiLink()
        assertFalse(l.online(LanaAiLink.GPT, 1000))
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.GPT, 1000))
    }
    @Test fun starsRunToAiWhileWaitingThenBackToLanaAfterReply() {
        val l = LanaAiLink()
        l.request(LanaAiLink.GPT, 1000)
        assertEquals(LanaAiLink.Flow.TO_AI, l.flow(LanaAiLink.GPT, 1500))
        assertFalse(l.online(LanaAiLink.GPT, 1500))
        l.reply(LanaAiLink.GPT, 2000)
        assertEquals(LanaAiLink.Flow.TO_LANA, l.flow(LanaAiLink.GPT, 2500))
        assertTrue(l.online(LanaAiLink.GPT, 2500))
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.GPT, 2000 + LanaAiLink.BURST_MS + 1))
        assertTrue(l.online(LanaAiLink.GPT, 2000 + LanaAiLink.BURST_MS + 1))
    }
    @Test fun fastReplyStillShowsStarsGoingOutFirst() {
        val l = LanaAiLink()
        l.request(LanaAiLink.GPT, 1000)
        l.reply(LanaAiLink.GPT, 1100)
        assertEquals(LanaAiLink.Flow.TO_AI, l.flow(LanaAiLink.GPT, 1500))
        assertEquals(LanaAiLink.Flow.TO_LANA, l.flow(LanaAiLink.GPT, 1000 + LanaAiLink.MIN_OUT_MS + 100))
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.GPT, 1000 + LanaAiLink.MIN_OUT_MS + LanaAiLink.BURST_MS + 1))
    }
    @Test fun failureMakesOfflineAndStopsStars() {
        val l = LanaAiLink()
        l.reply(LanaAiLink.CLAUDE, 1000)
        l.request(LanaAiLink.CLAUDE, 5000)
        l.failure(LanaAiLink.CLAUDE, 6000)
        assertFalse(l.online(LanaAiLink.CLAUDE, 6000))
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.CLAUDE, 6000))
    }
    @Test fun staleRequestStopsStarsAndOldReplyExpires() {
        val l = LanaAiLink()
        l.request(LanaAiLink.GEMINI, 0)
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.GEMINI, LanaAiLink.PENDING_MAX_MS + 1))
        l.reply(LanaAiLink.GPT, 0)
        assertFalse(l.online(LanaAiLink.GPT, LanaAiLink.ONLINE_WINDOW_MS + 1))
    }
    @Test fun nodesAreIndependent() {
        val l = LanaAiLink()
        l.reply(LanaAiLink.GPT, 10)
        assertFalse(l.online(LanaAiLink.CLAUDE, 20))
        assertFalse(l.online(LanaAiLink.GEMINI, 20))
    }
    @Test fun cancelStopsStarsButKeepsOnline() {
        val l = LanaAiLink()
        l.reply(LanaAiLink.GPT, 1000)
        l.request(LanaAiLink.GPT, 5000)
        l.cancel(LanaAiLink.GPT)
        assertEquals(LanaAiLink.Flow.NONE, l.flow(LanaAiLink.GPT, 5100))
        assertTrue(l.online(LanaAiLink.GPT, 5100))
    }
}
