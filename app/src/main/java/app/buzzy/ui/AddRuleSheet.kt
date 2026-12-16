package app.buzzy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.buzzy.PatternId
import app.buzzy.RuleSnapshot
import app.buzzy.RuleSourceGroup
import app.buzzy.SenderRuleKey
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddRuleSheet(
    snapshot: RuleSnapshot,
    onDismiss: () -> Unit,
    onAddApp: (packageName: String, pattern: PatternId) -> Unit,
    onAddSender: (key: SenderRuleKey, pattern: PatternId) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var target by remember { mutableStateOf<RuleTarget?>(null) }
    val sourceListState = rememberLazyListState()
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

    BackHandler(enabled = target != null) { target = null }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        val currentTarget = target
        if (currentTarget == null) {
            SourceStep(
                snapshot = snapshot,
                query = query,
                onQueryChange = { query = it },
                listState = sourceListState,
                onSourceSelected = { target = it },
            )
        } else {
            PatternStep(
                target = currentTarget,
                onBack = { target = null },
                onChoose = { pattern ->
                    if (pattern != null) {
                        when (currentTarget) {
                            is RuleTarget.App -> onAddApp(
                                currentTarget.packageName,
                                pattern,
                            )

                            is RuleTarget.Sender -> onAddSender(
                                currentTarget.key,
                                pattern,
                            )
                        }
                        hideThenDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun SourceStep(
    snapshot: RuleSnapshot,
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    onSourceSelected: (RuleTarget) -> Unit,
) {
    val groups = remember(snapshot, query) {
        if (snapshot.seenApps.isEmpty()) emptyList() else snapshot.availableRuleSources(query)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
    ) {
        item("header") {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Add a rule", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Pick an app or sender, then choose how it should feel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item("search") {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 8.dp),
                placeholder = { Text("Search apps and senders") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                } else {
                    null
                },
                shape = CircleShape,
                singleLine = true,
            )
        }

        if (groups.isEmpty()) {
            item("empty") {
                EmptySourceState(
                    state = when {
                        snapshot.seenApps.isEmpty() -> EmptySource.Empty
                        query.isNotBlank() -> EmptySource.NoMatches
                        else -> EmptySource.AllCovered
                    },
                )
            }
        } else {
            item("section") {
                Text(
                    if (query.isBlank()) "Recently seen" else "Results",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            groups.forEach { group ->
                sourceGroupItems(group, onSourceSelected)
            }
            item("note") { SourceFooterNote() }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sourceGroupItems(
    group: RuleSourceGroup,
    onSourceSelected: (RuleTarget) -> Unit,
) {
    item(key = "app-header:${group.packageName}") {
        SourceAppHeader(group)
    }
    if (group.includeApp) {
        item(key = "app:${group.packageName}") {
            SourceRow(
                title = "All notifications",
                supporting = "App rule",
                isSender = false,
                onClick = {
                    onSourceSelected(
                        RuleTarget.App(
                            packageName = group.packageName,
                            appLabel = group.appLabel,
                        ),
                    )
                },
            )
        }
    }
    group.senders.forEach { key ->
        item(key = "sender:${group.packageName}:${key.sender}") {
            SourceRow(
                title = key.sender,
                supporting = "Sender rule",
                isSender = true,
                onClick = {
                    onSourceSelected(
                        RuleTarget.Sender(
                            key = key,
                            appLabel = group.appLabel,
                        ),
                    )
                },
            )
        }
    }
    item(key = "divider:${group.packageName}") {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun SourceAppHeader(group: RuleSourceGroup) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = group.packageName, size = 28.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            group.appLabel,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SourceRow(
    title: String,
    supporting: String,
    isSender: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isSender) Icons.Rounded.Person else Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        content = {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Icon(
                Icons.Rounded.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
    )
}

@Composable
private fun SourceFooterNote() {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "New apps appear here after they post a notification.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private enum class EmptySource { Empty, NoMatches, AllCovered }

@Composable
private fun EmptySourceState(state: EmptySource) {
    val icon: ImageVector
    val title: String
    val body: String
    when (state) {
        EmptySource.Empty -> {
            icon = Icons.Rounded.NotificationsNone
            title = "Nothing seen yet"
            body = "Buzzy learns about apps after they post a notification. Check back after you get one."
        }

        EmptySource.NoMatches -> {
            icon = Icons.Rounded.SearchOff
            title = "No matches"
            body = "Try another app or sender name."
        }

        EmptySource.AllCovered -> {
            icon = Icons.Rounded.CheckCircle
            title = "Everything is covered"
            body = "You have added a rule for every app and sender Buzzy has seen."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PatternStep(
    target: RuleTarget,
    onBack: () -> Unit,
    onChoose: (PatternId?) -> Unit,
) {
    val choices = patternChoices(
        includeInherit = false,
        includeOff = target is RuleTarget.Sender,
        offDescription = if (target is RuleTarget.Sender) {
            "Mute this sender, even when the app has a pattern"
        } else {
            "Don't vibrate for this app"
        },
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item("header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Choose a pattern", style = MaterialTheme.typography.titleLarge)
                    Text(
                        target.pickerDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(choices, key = { it.key }) { choice ->
            PatternChoiceRow(
                choice = choice,
                selected = false,
                onClick = { onChoose(choice.pattern) },
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        item("hint") {
            Text(
                "You can change this at any time from the rules list.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}
