package com.autotext.assistant

import com.autotext.assistant.model.*
import org.junit.Assert.*
import org.junit.Test

class MatcherTest {
    private val hits = listOf(Hit("Start Game", Bounds(0, 0, 100, 50)), Hit("เริ่มเล่น", Bounds(200, 200, 300, 260)))

    @Test fun partialMatch() = assertTrue(Matcher.textMatches("Start Game", "start", MatchMode.PARTIAL))
    @Test fun exactMatchFailsOnSubstring() = assertFalse(Matcher.textMatches("Start Game", "start", MatchMode.EXACT))
    @Test fun exactMatchIgnoresCase() = assertTrue(Matcher.textMatches(" START game ", "start game", MatchMode.EXACT))
    @Test fun emptyTargetNeverMatches() = assertFalse(Matcher.textMatches("abc", "", MatchMode.PARTIAL))

    @Test fun orLogic() {
        val r = Rule(texts = listOf("nothing", "start"), logic = Logic.OR)
        assertEquals(50, Matcher.evaluate(r, hits, emptyMap())?.cx)
    }
    @Test fun andLogicNeedsAll() {
        val r = Rule(texts = listOf("start", "missing"), logic = Logic.AND)
        assertNull(Matcher.evaluate(r, hits, emptyMap()))
        val r2 = Rule(texts = listOf("start", "เริ่ม"), logic = Logic.AND)
        assertNotNull(Matcher.evaluate(r2, hits, emptyMap()))
    }
    @Test fun textAndImageCombined() {
        val r = Rule(texts = listOf("start"), images = listOf("icon"), logic = Logic.AND)
        assertNull(Matcher.evaluate(r, hits, emptyMap()))
        assertNotNull(Matcher.evaluate(r, hits, mapOf("icon" to Bounds(1, 1, 3, 3))))
    }
    @Test fun emptyRuleNeverFires() = assertNull(Matcher.evaluate(Rule(), hits, emptyMap()))

    @Test fun paymentWordsBlocked() {
        assertTrue(Matcher.isBlocked("Pay now"))
        assertTrue(Matcher.isBlocked("ยืนยันการสั่งซื้อ"))
        assertFalse(Matcher.isBlocked("Start"))
    }

    @Test fun jsonRoundTrip() {
        val p = Profile(name = "t", rules = listOf(Rule(name = "r", texts = listOf("a"), priority = 3)), mode = ScanMode.FAST)
        val back = AppJson.decodeFromString(Profile.serializer(), AppJson.encodeToString(Profile.serializer(), p))
        assertEquals(p, back)
    }
}
