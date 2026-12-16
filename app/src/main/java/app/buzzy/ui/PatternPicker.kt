package app.buzzy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.buzzy.PatternId
import kotlinx.coroutines.launch

internal data class PatternChoice(
    val pattern: PatternId?,
    val title: String,
    val description: String,
) {
    val key: String = pattern?.name ?: "inherit"
}

internal fun patternChoices(
    includeInherit: Boolean,
    includeOff: Boolean,
    offDescription: String,
): List<PatternChoice> = buildList {
    if (includeInherit) {
        add(
            PatternChoice(
                pattern = null,
                title = "Use app rule",
                description = "Follow the pattern set for the whole app",
            ),
        )
    }
    if (includeOff) {
        add(
            PatternChoice(
                pattern = PatternId.OFF,
                title = "Off",
                description = offDescription,
            ),
        )
    }
    PatternId.entries.filter { it != PatternId.OFF }.forEach { pattern ->
        add(
            PatternChoice(
                pattern = pattern,
                title = pattern.title,
                description = pattern.description,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PatternPickerSheet(
    target: RuleTarget,
    selectedPattern: PatternId?,
    onSelect: (PatternId?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()

    fun hideThenDismiss() {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onDismiss()
        }
    }

    val choices = patternChoices(
        includeInherit = target is RuleTarget.Sender,
        includeOff = true,
        offDescription = if (target is RuleTarget.Sender) {
            "Mute this sender, even when the app has a pattern"
        } else {
            "Don't vibrate for this app"
        },
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item("header") {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Choose a pattern", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        target.pickerDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(choices, key = { it.key }) { choice ->
                PatternChoiceRow(
                    choice = choice,
                    selected = choice.pattern == selectedPattern,
                    onClick = {
                        onSelect(choice.pattern)
                        hideThenDismiss()
                    },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
internal fun PatternChoiceRow(
    choice: PatternChoice,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PatternPreview(
            pattern = choice.pattern,
            modifier = Modifier.size(width = 60.dp, height = 34.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(choice.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                choice.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RadioButton(selected = selected, onClick = null)
    }
}
