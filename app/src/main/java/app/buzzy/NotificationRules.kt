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

    fun availableRuleSources(query: String): List<RuleSourceGroup> {
        val search = query.trim().lowercase()
        return seenApps.entries
            .sortedBy { it.value.lowercase() }
            .mapNotNull { (packageName, appLabel) ->
                val appMatches = search.isEmpty() ||
                    appLabel.lowercase().contains(search) ||
                    packageName.lowercase().contains(search)
                val senders = seenSenders
                    .asSequence()
                    .filter { it.packageName == packageName && it !in senderRules }
                    .filter { search.isEmpty() || it.sender.lowercase().contains(search) }
                    .sortedBy { it.sender.lowercase() }
                    .toList()
                val includeApp = appMatches && packageName !in appRules
                if (!includeApp && senders.isEmpty()) return@mapNotNull null
                RuleSourceGroup(packageName, appLabel, includeApp, senders)
            }
    }
}

data class RuleSourceGroup(
    val packageName: String,
    val appLabel: String,
    val includeApp: Boolean,
    val senders: List<SenderRuleKey>,
)