package app.buzzy

data class SenderRuleKey(
    val packageName: String,
    val sender: String,
)

data class RuleSnapshot(
    val seenApps: Map<String, String> = emptyMap(),
    val seenSenders: Set<SenderRuleKey> = emptySet(),
    val appRules: Map<String, PatternId> = emptyMap(),
    val senderRules: Map<SenderRuleKey, PatternId> = emptyMap(),
) {
    fun appPattern(packageName: String): PatternId = appRules[packageName] ?: PatternId.OFF

    fun senderPattern(key: SenderRuleKey): PatternId? = senderRules[key]

    fun resolvePattern(packageName: String, sender: String): PatternId =
        senderRules[SenderRuleKey(packageName, sender)]
            ?: appRules[packageName]
            ?: PatternId.OFF
}