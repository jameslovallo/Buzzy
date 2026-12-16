package app.buzzy.ui

import app.buzzy.SenderRuleKey

/** A rule that can be edited from the main screen or selected while adding a rule. */
internal sealed interface RuleTarget {
    val appLabel: String

    data class App(
        val packageName: String,
        override val appLabel: String,
    ) : RuleTarget

    data class Sender(
        val key: SenderRuleKey,
        override val appLabel: String,
    ) : RuleTarget

    val title: String
        get() = when (this) {
            is App -> "All notifications"
            is Sender -> key.sender
        }

    val pickerDescription: String
        get() = when (this) {
            is App -> "For all notifications from $appLabel"
            is Sender -> "For ${key.sender} in $appLabel"
        }
}
