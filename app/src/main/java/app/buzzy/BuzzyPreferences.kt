package app.buzzy

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.buzzyDataStore by preferencesDataStore(name = "buzzy_settings")

class BuzzyPreferences(context: Context) {
    private val dataStore = context.applicationContext.buzzyDataStore

    val snapshot: Flow<RuleSnapshot> = dataStore.data.map(::toSnapshot)

    suspend fun recordNotification(packageName: String, appLabel: String, sender: String) {
        dataStore.edit { preferences ->
            preferences[seenAppKey(packageName)] = appLabel
            if (sender.isNotBlank()) {
                preferences[seenSenderKey(SenderRuleKey(packageName, sender))] = sender
            }
        }
    }

    suspend fun setAppPattern(packageName: String, pattern: PatternId) {
        dataStore.edit { preferences ->
            val key = appRuleKey(packageName)
            if (pattern == PatternId.OFF) {
                preferences.remove(key)
            } else {
                preferences[key] = pattern.name
            }
        }
    }

    suspend fun setSenderPattern(key: SenderRuleKey, pattern: PatternId?) {
        dataStore.edit { preferences ->
            val preferenceKey = senderRuleKey(key)
            if (pattern == null) {
                preferences.remove(preferenceKey)
            } else {
                preferences[preferenceKey] = pattern.name
            }
        }
    }

    private fun toSnapshot(preferences: Preferences): RuleSnapshot {
        val values = preferences.asMap()
        val seenApps = values.entries
            .filter { it.key.name.startsWith(SEEN_APP_PREFIX) }
            .mapNotNull { entry ->
                val value = entry.value as? String ?: return@mapNotNull null
                entry.key.name.removePrefix(SEEN_APP_PREFIX) to value
            }
            .toMap()

        val seenSenders = values.keys
            .filter { it.name.startsWith(SEEN_SENDER_PREFIX) }
            .mapNotNull { it.name.removePrefix(SEEN_SENDER_PREFIX).toSenderKey() }
            .toSet()

        val appRules = values.entries
            .filter { it.key.name.startsWith(APP_RULE_PREFIX) }
            .mapNotNull { entry ->
                val pattern = (entry.value as? String)?.toPatternOrNull()
                    ?: return@mapNotNull null
                entry.key.name.removePrefix(APP_RULE_PREFIX) to pattern
            }
            .toMap()

        val senderRules = values.entries
            .filter { it.key.name.startsWith(SENDER_RULE_PREFIX) }
            .mapNotNull { entry ->
                val key = entry.key.name.removePrefix(SENDER_RULE_PREFIX).toSenderKey()
                    ?: return@mapNotNull null
                val pattern = (entry.value as? String)?.toPatternOrNull()
                    ?: return@mapNotNull null
                key to pattern
            }
            .toMap()

        return RuleSnapshot(seenApps, seenSenders, appRules, senderRules)
    }

    private fun String.toPatternOrNull(): PatternId? =
        runCatching { PatternId.valueOf(this) }.getOrNull()

    private fun String.toSenderKey(): SenderRuleKey? {
        val separator = indexOf(SENDER_SEPARATOR)
        if (separator <= 0 || separator == lastIndex) return null
        return SenderRuleKey(
            packageName = substring(0, separator),
            sender = substring(separator + 1),
        )
    }

    private fun seenAppKey(packageName: String) = stringPreferencesKey("$SEEN_APP_PREFIX$packageName")

    private fun seenSenderKey(key: SenderRuleKey) =
        stringPreferencesKey("$SEEN_SENDER_PREFIX${key.encode()}")

    private fun appRuleKey(packageName: String) = stringPreferencesKey("$APP_RULE_PREFIX$packageName")

    private fun senderRuleKey(key: SenderRuleKey) =
        stringPreferencesKey("$SENDER_RULE_PREFIX${key.encode()}")

    private fun SenderRuleKey.encode(): String = "$packageName$SENDER_SEPARATOR$sender"

    private companion object {
        const val SEEN_APP_PREFIX = "seen_app."
        const val SEEN_SENDER_PREFIX = "seen_sender."
        const val APP_RULE_PREFIX = "rule_app."
        const val SENDER_RULE_PREFIX = "rule_sender."
        const val SENDER_SEPARATOR = '\u001f'
    }
}