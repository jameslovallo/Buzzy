package app.buzzy.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.buzzy.ConnectedDevice
import app.buzzy.DeviceState
import app.buzzy.PatternId
import app.buzzy.RuleSnapshot
import app.buzzy.SenderRuleKey
import app.buzzy.ui.theme.BuzzyTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BuzzyHomeScreen(
    snapshot: RuleSnapshot,
    deviceState: DeviceState,
    nearbyGranted: Boolean,
    notificationAccessGranted: Boolean,
    onPairDevice: () -> Unit,
    onStopDevice: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSetAppPattern: (String, PatternId) -> Unit,
    onSetSenderPattern: (SenderRuleKey, PatternId?) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var addRuleOpen by rememberSaveable { mutableStateOf(false) }
    var patternTarget by remember { mutableStateOf<RuleTarget?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val appGroups = remember(snapshot) { snapshot.toAppRuleGroups() }
    val ruleCount = snapshot.appRules.size + snapshot.senderRules.size

    fun showUndo(message: String, undo: () -> Unit) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Undo",
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) undo()
        }
    }

    fun removeAppRule(group: AppRuleGroup) {
        val previous = group.appPattern ?: return
        onSetAppPattern(group.packageName, PatternId.OFF)
        showUndo("Removed ${group.appLabel} rule") {
            onSetAppPattern(group.packageName, previous)
        }
    }

    fun removeSenderRule(group: AppRuleGroup, sender: SenderPattern) {
        val key = SenderRuleKey(group.packageName, sender.sender)
        onSetSenderPattern(key, null)
        showUndo("Removed ${sender.sender} override") {
            onSetSenderPattern(key, sender.pattern)
        }
    }

    fun choosePattern(target: RuleTarget, pattern: PatternId?) {
        when (target) {
            is RuleTarget.App -> {
                if (pattern != null) {
                    val previous = snapshot.appRules[target.packageName] ?: PatternId.OFF
                    if (pattern == PatternId.OFF) {
                        onSetAppPattern(target.packageName, PatternId.OFF)
                        if (previous != PatternId.OFF) {
                            showUndo("Removed ${target.appLabel} rule") {
                                onSetAppPattern(target.packageName, previous)
                            }
                        }
                    } else {
                        onSetAppPattern(target.packageName, pattern)
                    }
                }
            }

            is RuleTarget.Sender -> {
                val previous = snapshot.senderRules[target.key]
                if (pattern == null) {
                    onSetSenderPattern(target.key, null)
                    if (previous != null) {
                        showUndo("Removed ${target.key.sender} override") {
                            onSetSenderPattern(target.key, previous)
                        }
                    }
                } else {
                    onSetSenderPattern(target.key, pattern)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BuzzyTopBar(
                deviceState = deviceState,
                notificationAccessGranted = notificationAccessGranted,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onStopDevice = onStopDevice,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { addRuleOpen = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add rule") },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!notificationAccessGranted) {
                item("notification-access") {
                    NotificationAccessCard(onOpenSettings = onOpenNotificationSettings)
                }
            }

            item("device") {
                DeviceCard(
                    deviceState = deviceState,
                    nearbyGranted = nearbyGranted,
                    onPairDevice = onPairDevice,
                    onStopDevice = onStopDevice,
                    onRequestPermissions = onRequestPermissions,
                )
            }

            item("rules-header") { RulesHeader(ruleCount = ruleCount) }

            if (appGroups.isEmpty()) {
                item("empty-rules") {
                    EmptyRulesCard(onAddRule = { addRuleOpen = true })
                }
            } else {
                items(appGroups, key = { "rules:${it.packageName}" }) { group ->
                    AppRulesCard(
                        group = group,
                        modifier = Modifier.animateItem(),
                        onEditApp = {
                            patternTarget = RuleTarget.App(
                                packageName = group.packageName,
                                appLabel = group.appLabel,
                            )
                        },
                        onEditSender = { sender ->
                            patternTarget = RuleTarget.Sender(
                                key = SenderRuleKey(group.packageName, sender.sender),
                                appLabel = group.appLabel,
                            )
                        },
                        onRemoveApp = { removeAppRule(group) },
                        onRemoveSender = { sender -> removeSenderRule(group, sender) },
                    )
                }
                item("privacy-note") { PrivacyNote() }
            }
        }
    }

    val target = patternTarget
    if (target != null) {
        val selected = when (target) {
            is RuleTarget.App -> snapshot.appRules[target.packageName] ?: PatternId.OFF
            is RuleTarget.Sender -> snapshot.senderRules[target.key]
        }
        PatternPickerSheet(
            target = target,
            selectedPattern = selected,
            onSelect = { pattern -> choosePattern(target, pattern) },
            onDismiss = { patternTarget = null },
        )
    }

    if (addRuleOpen) {
        AddRuleSheet(
            snapshot = snapshot,
            onDismiss = { addRuleOpen = false },
            onAddApp = { packageName, pattern ->
                onSetAppPattern(packageName, pattern)
            },
            onAddSender = { key, pattern ->
                onSetSenderPattern(key, pattern)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BuzzyTopBar(
    deviceState: DeviceState,
    notificationAccessGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onStopDevice: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val connected = deviceState.devices.isNotEmpty()
    val subtitle = when {
        connected && deviceState.devices.size == 1 -> deviceState.devices.first().name
        connected -> "${deviceState.devices.size} devices connected"
        deviceState.active -> "Scanning for devices"
        !notificationAccessGranted -> "Notification access needed"
        else -> "Notifications you can feel"
    }

    LargeFlexibleTopAppBar(
        title = {
            Text("Buzzy", maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        subtitle = {
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        actions = {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Notification access settings") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenNotificationSettings()
                        },
                    )
                    if (deviceState.active || connected) {
                        DropdownMenuItem(
                            text = { Text(if (connected) "Disconnect devices" else "Stop scanning") },
                            leadingIcon = {
                                Icon(Icons.Rounded.BluetoothDisabled, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onStopDevice()
                            },
                        )
                    }
                }
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun NotificationAccessCard(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Turn on notification access",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                "Buzzy needs permission to see which apps send notifications. " +
                    "Everything is matched on this device.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.tertiaryContainer,
                ),
            ) {
                Text("Open settings")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeviceCard(
    deviceState: DeviceState,
    nearbyGranted: Boolean,
    onPairDevice: () -> Unit,
    onStopDevice: () -> Unit,
    onRequestPermissions: () -> Unit,
) {
    val connectedDevice = deviceState.devices.firstOrNull()
    val connected = connectedDevice != null
    val scanning = deviceState.active && !connected
    val canVibrate = deviceState.devices.any { it.canVibrate }

    val containerColor by animateColorAsState(
        targetValue = when {
            connected -> MaterialTheme.colorScheme.primaryContainer
            scanning -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "deviceCardContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            connected -> MaterialTheme.colorScheme.onPrimaryContainer
            scanning -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "deviceCardContent",
    )
    val accentColor = when {
        connected -> MaterialTheme.colorScheme.primary
        scanning -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val accentContentColor = when {
        connected -> MaterialTheme.colorScheme.onPrimary
        scanning -> MaterialTheme.colorScheme.onSecondary
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val statusLabel = when {
        !connected -> if (scanning) "Scanning" else "Not connected"
        canVibrate -> "Connected"
        else -> "Connected · can't vibrate"
    }
    val title = when {
        connected -> connectedDevice.name
        scanning -> "Looking for devices"
        else -> "No device connected"
    }
    val supporting = when {
        connected && !canVibrate -> "This device does not report vibration support."
        connected && deviceState.devices.size > 1 -> deviceState.devices
            .drop(1)
            .joinToString(prefix = "Also connected: ") { it.name }

        connected -> "Ready for your notification patterns."
        scanning -> "Keep your device nearby and in pairing mode."
        else -> "Pair a compatible device to feel your notifications."
    }
    val iconShape = MaterialShapes.Clover4Leaf.toShape()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(accentColor, iconShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            connected -> Icons.Rounded.BluetoothConnected
                            scanning -> Icons.AutoMirrored.Rounded.BluetoothSearching
                            else -> Icons.Rounded.Bluetooth
                        },
                        contentDescription = null,
                        tint = accentContentColor,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(contentColor.copy(alpha = 0.7f), CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(statusLabel, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.size(2.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        supporting,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (scanning) {
                LinearWavyProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = contentColor,
                    trackColor = contentColor.copy(alpha = 0.2f),
                )
            }

            if (deviceState.error != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            deviceState.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            when {
                connected -> TextButton(
                    onClick = onStopDevice,
                    colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                ) {
                    Icon(
                        Icons.Rounded.BluetoothDisabled,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Disconnect")
                }

                scanning -> TextButton(
                    onClick = onStopDevice,
                    colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                ) {
                    Text("Stop scanning")
                }

                else -> Button(
                    onClick = if (nearbyGranted) onPairDevice else onRequestPermissions,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (nearbyGranted) "Pair a device" else "Allow Bluetooth")
                }
            }
        }
    }
}

@Composable
private fun RulesHeader(ruleCount: Int) {
    Column(
        modifier = Modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            "Rules",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (ruleCount == 0) {
                "Choose what buzzes"
            } else {
                "$ruleCount active ${if (ruleCount == 1) "rule" else "rules"}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AppRulesCard(
    group: AppRuleGroup,
    modifier: Modifier = Modifier,
    onEditApp: () -> Unit,
    onEditSender: (SenderPattern) -> Unit,
    onRemoveApp: () -> Unit,
    onRemoveSender: (SenderPattern) -> Unit,
) {
    val ruleCount = (if (group.appPattern != null) 1 else 0) + group.senders.size
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(packageName = group.packageName, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        group.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "$ruleCount ${if (ruleCount == 1) "rule" else "rules"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            )

            RuleRow(
                pattern = group.appPattern ?: PatternId.OFF,
                title = "All notifications",
                supporting = appRuleSupporting(group),
                onClick = onEditApp,
                onRemove = if (group.appPattern != null) onRemoveApp else null,
            )

            group.senders.forEach { sender ->
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )
                RuleRow(
                    pattern = sender.pattern,
                    title = sender.sender,
                    supporting = senderSupporting(group, sender),
                    onClick = { onEditSender(sender) },
                    onRemove = { onRemoveSender(sender) },
                )
            }
        }
    }
}

@Composable
private fun RuleRow(
    pattern: PatternId,
    title: String,
    supporting: String,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PatternPreview(
            pattern = pattern,
            modifier = Modifier.size(width = 56.dp, height = 32.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRemove != null) {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More options for $title",
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Change pattern") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onClick()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Remove rule",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyRulesCard(onAddRule: () -> Unit) {
    val iconShape = MaterialShapes.SoftBurst.toShape()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, iconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Vibration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                "Nothing buzzing yet",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                "Add a rule for an app or sender, then choose the pattern you want to feel.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            FilledTonalButton(onClick = onAddRule) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add your first rule")
            }
        }
    }
}

@Composable
private fun PrivacyNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "Notifications are matched on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun appRuleSupporting(group: AppRuleGroup): String {
    val pattern = group.appPattern
    return when {
        pattern == null && group.senders.isNotEmpty() -> "Off · Only sender rules vibrate"
        pattern == null -> "Off · No vibration"
        group.senders.isEmpty() -> "${pattern.title} · Every notification"
        else -> "${pattern.title} · App default"
    }
}

private fun senderSupporting(group: AppRuleGroup, sender: SenderPattern): String = when {
    sender.pattern == PatternId.OFF -> "Off · Muted"
    group.appPattern != null -> "${sender.pattern.title} · Override"
    else -> "${sender.pattern.title} · Sender pattern"
}

private data class AppRuleGroup(
    val packageName: String,
    val appLabel: String,
    val appPattern: PatternId?,
    val senders: List<SenderPattern>,
)

private data class SenderPattern(
    val sender: String,
    val pattern: PatternId,
)

private fun RuleSnapshot.toAppRuleGroups(): List<AppRuleGroup> {
    val packageNames = appRules.keys + senderRules.keys.map { it.packageName }
    return packageNames
        .distinct()
        .map { packageName ->
            val label = seenApps[packageName]
                ?: packageName.substringAfterLast('.').ifBlank { packageName }
            AppRuleGroup(
                packageName = packageName,
                appLabel = label,
                appPattern = appRules[packageName],
                senders = senderRules
                    .filterKeys { it.packageName == packageName }
                    .map { (key, pattern) -> SenderPattern(key.sender, pattern) }
                    .sortedBy { it.sender.lowercase() },
            )
        }
        .sortedBy { it.appLabel.lowercase() }
}

private val previewSnapshot = RuleSnapshot(
    seenApps = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.google.android.gm" to "Gmail",
    ),
    appRules = mapOf(
        "com.whatsapp" to PatternId.WAVE,
    ),
    senderRules = mapOf(
        SenderRuleKey("com.whatsapp", "Alice") to PatternId.PULSE,
        SenderRuleKey("com.whatsapp", "Ben") to PatternId.OFF,
        SenderRuleKey("com.google.android.gm", "Work") to PatternId.FIREWORKS,
    ),
)

@Preview(showBackground = true, widthDp = 390, heightDp = 900)
@Composable
private fun BuzzyHomePreview() {
    BuzzyTheme {
        BuzzyHomeScreen(
            snapshot = previewSnapshot,
            deviceState = DeviceState(
                active = true,
                scanning = true,
                devices = listOf(ConnectedDevice(id = 1, name = "Luma", canVibrate = true)),
            ),
            nearbyGranted = true,
            notificationAccessGranted = true,
            onPairDevice = {},
            onStopDevice = {},
            onRequestPermissions = {},
            onOpenNotificationSettings = {},
            onSetAppPattern = { _, _ -> },
            onSetSenderPattern = { _, _ -> },
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 900)
@Composable
private fun BuzzyHomeOnboardingPreview() {
    BuzzyTheme {
        BuzzyHomeScreen(
            snapshot = RuleSnapshot(),
            deviceState = DeviceState(),
            nearbyGranted = false,
            notificationAccessGranted = false,
            onPairDevice = {},
            onStopDevice = {},
            onRequestPermissions = {},
            onOpenNotificationSettings = {},
            onSetAppPattern = { _, _ -> },
            onSetSenderPattern = { _, _ -> },
        )
    }
}
