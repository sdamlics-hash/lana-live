package ai.dreibus.lanalive

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanaClaudeRouteTest {
    @Test fun systemPromptNamesOwnerAndForbidsApologies() {
        val s = LanaClaudeRoute.system()
        assertTrue(s.contains("Сандик"))
        assertTrue(s.contains("не извиняйся"))
        assertTrue(s.contains("последние реплики"))
        assertTrue(s.contains("дружелюбная"))
        assertTrue(s.contains("шути"))
        assertTrue(s.contains("уважительная"))
        assertTrue(s.contains("женском роде"))
    }
    @Test fun systemPromptWithoutOwnerHasNoName() {
        val s = LanaClaudeRoute.system("", "")
        assertFalse(s.contains("зовут"))
    }
}
