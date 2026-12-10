package app.buzzy

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRulesTest {
    @Test
    fun unseenSourcesAreOffByDefault() {
        val snapshot = RuleSnapshot()

        assertEquals(PatternId.OFF, snapshot.resolvePattern("com.example.chat", "Alex"))
    }

    @Test
    fun senderUsesAppPatternWhenItHasNoOverride() {
        val snapshot = RuleSnapshot(
            appRules = mapOf("com.example.chat" to PatternId.PULSE),
        )

        assertEquals(PatternId.PULSE, snapshot.resolvePattern("com.example.chat", "Alex"))
    }

    @Test
    fun senderPatternOverridesItsAppPattern() {
        val key = SenderRuleKey("com.example.chat", "Alex")
        val snapshot = RuleSnapshot(
            appRules = mapOf("com.example.chat" to PatternId.PULSE),
            senderRules = mapOf(key to PatternId.EARTHQUAKE),
        )

        assertEquals(PatternId.EARTHQUAKE, snapshot.resolvePattern(key.packageName, key.sender))
    }

    @Test
    fun explicitSenderOffOverridesEnabledApp() {
        val key = SenderRuleKey("com.example.chat", "Alex")
        val snapshot = RuleSnapshot(
            appRules = mapOf("com.example.chat" to PatternId.PULSE),
            senderRules = mapOf(key to PatternId.OFF),
        )

        assertEquals(PatternId.OFF, snapshot.resolvePattern(key.packageName, key.sender))
    }

    @Test
    fun builtInPatternsStayBoundedAndWithinIntensityRange() {
        listOf(PatternId.PULSE, PatternId.EARTHQUAKE).forEach { pattern ->
            val steps = PatternCatalog.steps(pattern)

            assertEquals(true, steps.isNotEmpty())
            assertEquals(true, steps.all { it.intensity in 0f..1f && it.durationMillis in 1L..1_000L })
            assertEquals(true, PatternCatalog.totalDurationMillis(pattern) <= 5_000)
        }
    }
}