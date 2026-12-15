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
    fun availableRuleSourcesAreAlphabeticalFilteredAndExcludeActiveRules() {
        val activeSender = SenderRuleKey("com.example.alpha", "Zoe")
        val matchingSender = SenderRuleKey("com.example.alpha", "Alex")
        val betaSender = SenderRuleKey("com.example.beta", "Amber")
        val snapshot = RuleSnapshot(
            seenApps = mapOf(
                "com.example.beta" to "Beta Chat",
                "com.example.alpha" to "Alpha Chat",
            ),
            seenSenders = setOf(activeSender, matchingSender, betaSender),
            appRules = mapOf("com.example.beta" to PatternId.PULSE),
            senderRules = mapOf(activeSender to PatternId.EARTHQUAKE),
        )

        assertEquals(
            listOf(
                RuleSourceGroup("com.example.alpha", "Alpha Chat", true, listOf(matchingSender)),
                RuleSourceGroup("com.example.beta", "Beta Chat", false, listOf(betaSender)),
            ),
            snapshot.availableRuleSources("a"),
        )
    }

    @Test
    fun builtInPatternsStayBoundedAndWithinPositionRange() {
        listOf(PatternId.PULSE, PatternId.WAVE, PatternId.FIREWORKS, PatternId.EARTHQUAKE).forEach { pattern ->
            val actions = PatternCatalog.actions(pattern)

            assertEquals(0L, actions.first().atMillis)
            assertEquals(4_000L, PatternCatalog.totalDurationMillis(pattern))
            assertEquals(4_000L, actions.last().atMillis)
            assertEquals(true, actions.zipWithNext().all { (start, end) -> start.atMillis < end.atMillis })
            assertEquals(true, actions.all { it.position in 0..100 })
        }
    }

    @Test
    fun waveInterpolatesBetweenSuppliedActionPoints() {
        assertEquals(35f, PatternCatalog.positionAt(PatternId.WAVE, 0), 0.001f)
        assertEquals(76.5f, PatternCatalog.positionAt(PatternId.WAVE, 375), 0.001f)
        assertEquals(35f, PatternCatalog.positionAt(PatternId.WAVE, 4_000), 0.001f)
    }

    @Test
    fun patternSamplesPreserveActionTimesAndAvoidTightIntervals() {
        val patterns = listOf(PatternId.PULSE, PatternId.WAVE, PatternId.FIREWORKS, PatternId.EARTHQUAKE)
        patterns.forEach { pattern ->
            val actions = PatternCatalog.actions(pattern)
            val samples = PatternCatalog.samples(pattern)

            val sampledTimes = samples.map(PatternSample::atMillis)
            val actionTimes = actions.map(PatternAction::atMillis)
            assertEquals(true, sampledTimes.containsAll(actionTimes))
            assertEquals(
                true,
                samples.zipWithNext().all { (start, end) -> end.atMillis - start.atMillis in 30L..50L },
            )
        }
    }

    @Test
    fun allFourRequestedPatternsAreAvailable() {
        assertEquals(
            listOf(PatternId.PULSE, PatternId.WAVE, PatternId.FIREWORKS, PatternId.EARTHQUAKE),
            PatternId.entries.filter { it != PatternId.OFF },
        )
    }
}