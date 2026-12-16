package app.buzzy

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.buzzy.ui.theme.BuzzyTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BuzzyTheme {
                BuzzyApp()
            }
        }
    }
}

@Composable
private fun BuzzyApp() {
    val context = LocalContext.current
    val preferences = remember(context) { BuzzyPreferences(context) }
    val snapshot by preferences.snapshot.collectAsStateWithLifecycle(initialValue = RuleSnapshot())
    val deviceState by DeviceHub.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var addRuleSheetVisible by rememberSaveable { mutableStateOf(false) }
    var permissionRefresh by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        permissionRefresh++
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val launchState = context.getSharedPreferences("launch_state", Context.MODE_PRIVATE)
        if (!launchState.getBoolean("runtime_permissions_requested", false)) {
            launchState.edit().putBoolean("runtime_permissions_requested", true).apply()
            val missing = requestedRuntimePermissions().filter { permission ->
                androidx.core.content.ContextCompat.checkSelfPermission(context, permission) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
        }
    }

    val nearbyGranted = remember(permissionRefresh) { hasBluetoothPermissions(context) }
    val notificationAccessGranted = remember(permissionRefresh) {
        hasNotificationListenerAccess(context)
    }

    Scaffold(
        bottomBar = {
            BottomAppBar {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val connectedDevice = deviceState.devices.firstOrNull()
                    if (connectedDevice == null) {
                        Button(
                            onClick = { DeviceHub.start(context) },
                            modifier = Modifier.weight(1f),
                            enabled = nearbyGranted,
                        ) {
                            Icon(Icons.Rounded.BluetoothConnected, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Pair a device")
                        }
                    } else {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                connectedDevice.name,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { DeviceHub.stop(context) }) {
                                Icon(
                                    Icons.Rounded.BluetoothDisabled,
                                    contentDescription = "Disconnect ${connectedDevice.name}",
                                )
                            }
                        }
                    }
                    IconButton(onClick = { addRuleSheetVisible = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add a rule")
                    }
                }
            }
        },
    ) { contentPadding ->
        HomeScreen(
            modifier = Modifier.padding(contentPadding),
            snapshot = snapshot,
            deviceState = deviceState,
            nearbyGranted = nearbyGranted,
            notificationAccessGranted = notificationAccessGranted,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            addRuleSheetVisible = addRuleSheetVisible,
            onDismissAddRuleSheet = { addRuleSheetVisible = false },
            onRequestPermissions = {
                val missing = requestedRuntimePermissions().filter { permission ->
                    androidx.core.content.ContextCompat.checkSelfPermission(context, permission) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
                permissionRefresh++
            },
            onOpenNotificationSettings = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            onAppPatternChange = { packageName, pattern ->
                scope.launch { preferences.setAppPattern(packageName, pattern) }
            },
            onSenderPatternChange = { key, pattern ->
                scope.launch { preferences.setSenderPattern(key, pattern) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    snapshot: RuleSnapshot,
    deviceState: DeviceState,
    nearbyGranted: Boolean,
    notificationAccessGranted: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    addRuleSheetVisible: Boolean,
    onDismissAddRuleSheet: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAppPatternChange: (String, PatternId) -> Unit,
    onSenderPatternChange: (SenderRuleKey, PatternId?) -> Unit,
) {
    val activeApps = remember(snapshot.appRules, snapshot.seenApps) {
        snapshot.appRules.entries
            .filter { it.value != PatternId.OFF }
            .sortedBy { snapshot.seenApps[it.key]?.lowercase() ?: it.key.lowercase() }
    }
    val activeSenders = remember(snapshot.senderRules, snapshot.seenApps) {
        snapshot.senderRules.entries.sortedWith(
            compareBy(
                { snapshot.seenApps[it.key.packageName].orEmpty().lowercase() },
                { it.key.sender.lowercase() },
            ),
        )
    }
    val sourceGroups = remember(snapshot, searchQuery) {
        if (searchQuery.isBlank()) emptyList() else snapshot.availableRuleSources(searchQuery)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Active rules",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!notificationAccessGranted) {
                    PermissionCard(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Allow notification access",
                        body = "Android requires approval in Settings so Buzzy can match apps and senders you enable.",
                        action = "Open notification settings",
                        onClick = onOpenNotificationSettings,
                    )
                }

                if (!nearbyGranted) {
                    PermissionCard(
                        icon = Icons.Rounded.BluetoothConnected,
                        title = "Allow nearby devices",
                        body = "Bluetooth access is needed to discover and control compatible devices.",
                        action = "Grant permissions",
                        onClick = onRequestPermissions,
                    )
                }

                if (deviceState.error != null) InfoCard(deviceState.error)
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeApps.isEmpty() && activeSenders.isEmpty()) {
                    Text(
                        "No active rules",
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    activeApps.forEach { (packageName, pattern) ->
                        val appLabel = snapshot.seenApps[packageName] ?: packageName.substringAfterLast('.')
                        key("app:$packageName") {
                            PatternRuleRow(
                                title = appLabel,
                                appLabel = appLabel,
                                packageName = packageName,
                                selected = pattern,
                                allowInherit = false,
                                onSelected = { selected ->
                                    if (selected != null) onAppPatternChange(packageName, selected)
                                },
                                onRemove = { onAppPatternChange(packageName, PatternId.OFF) },
                            )
                        }
                    }

                    activeSenders.forEach { (senderKey, pattern) ->
                        key("sender:${senderKey.packageName}:${senderKey.sender}") {
                            PatternRuleRow(
                                title = senderKey.sender,
                                appLabel = snapshot.seenApps[senderKey.packageName] ?: senderKey.packageName,
                                packageName = senderKey.packageName,
                                selected = pattern,
                                allowInherit = true,
                                onSelected = { onSenderPatternChange(senderKey, it) },
                                onRemove = { onSenderPatternChange(senderKey, null) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (addRuleSheetVisible) {
        ModalBottomSheet(onDismissRequest = onDismissAddRuleSheet) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Add a rule") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                    )
                }

                if (searchQuery.isNotBlank() && sourceGroups.isEmpty()) {
                    item { InfoCard("No available apps or senders match this search.") }
                } else {
                    items(sourceGroups, key = { "source:${it.packageName}" }) { group ->
                        RuleSourceGroupCard(
                            group = group,
                            onAddApp = { onAppPatternChange(group.packageName, PatternId.PULSE) },
                            onAddSender = { onSenderPatternChange(it, PatternId.PULSE) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onClick: () -> Unit,
) {
    Card {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(title)
            }
            Text(body)
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Text(action)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatternRuleRow(
    title: String,
    appLabel: String,
    packageName: String,
    selected: PatternId?,
    allowInherit: Boolean,
    onSelected: (PatternId?) -> Unit,
    onRemove: () -> Unit,
) {
    var patternSheetVisible by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) onRemove()
    }
    val choices = if (allowInherit) {
        listOf(
            null,
            PatternId.OFF,
            PatternId.PULSE,
            PatternId.WAVE,
            PatternId.FIREWORKS,
            PatternId.EARTHQUAKE,
        )
    } else {
        listOf(
            PatternId.OFF,
            PatternId.PULSE,
            PatternId.WAVE,
            PatternId.FIREWORKS,
            PatternId.EARTHQUAKE,
        )
    }

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val isDismissing = dismissState.dismissDirection != SwipeToDismissBoxValue.Settled
            Surface(
                modifier = Modifier
                    .fillMaxSize(),
                color = if (isDismissing) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentAlignment = when (dismissState.dismissDirection) {
                        SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                        else -> Alignment.CenterEnd
                    },
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null)
                }
            }
        },
    ) {
        ListItem(
            onClick = { patternSheetVisible = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 0.dp),
            leadingContent = { AppIcon(packageName, "$appLabel app") },
            content = { Text(title) },
            supportingContent = { Text(selected?.title ?: "Use app rule") },
        )
    }

    if (patternSheetVisible) {
        ModalBottomSheet(onDismissRequest = { patternSheetVisible = false }) {
            Column(modifier = Modifier.padding(bottom = 16.dp)) {
                Text(
                    "Choose a pattern",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                choices.forEach { choice ->
                    ListItem(
                        onClick = {
                            onSelected(choice)
                            patternSheetVisible = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        content = { Text(choice?.title ?: "Use app rule") },
                        supportingContent = {
                            Text(choice?.description ?: "Use the app's selected pattern")
                        },
                        trailingContent = {
                            RadioButton(selected = choice == selected, onClick = null)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleSourceGroupCard(
    group: RuleSourceGroup,
    onAddApp: () -> Unit,
    onAddSender: (SenderRuleKey) -> Unit,
) {
    Card {
        Column {
            ListItem(
                leadingContent = { AppIcon(group.packageName, "${group.appLabel} app") },
                content = { Text(group.appLabel) },
            )
            if (group.includeApp) {
                ListItem(
                    onClick = onAddApp,
                    leadingContent = { AppIcon(group.packageName, "${group.appLabel} app") },
                    supportingContent = {
                        Text("App")
                    },
                    trailingContent = { Icon(Icons.Rounded.Add, contentDescription = "Add App rule for ${group.appLabel}") },
                    content = {
                        Text(group.appLabel)
                    },
                )
            }
            group.senders.forEach { key ->
                ListItem(
                    onClick = { onAddSender(key) },
                    leadingContent = {
                        Icon(Icons.Rounded.Person, contentDescription = null)
                    },
                    supportingContent = {
                        Text("Sender")
                    },
                    trailingContent = {
                        Icon(Icons.Rounded.Add, contentDescription = "Add Sender rule for ${key.sender}")
                    },
                    content = {
                        Text(key.sender)
                    },
                )
            }
        }
    }
}

@Composable
private fun AppIcon(packageName: String, contentDescription: String) {
    val context = LocalContext.current
    val icon = remember(context, packageName) {
        runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap().asImageBitmap()
        }.getOrNull()
    }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(32.dp),
        )
    } else {
        Icon(Icons.Rounded.Apps, contentDescription = contentDescription)
    }
}

@Composable
private fun InfoCard(message: String) {
    Card {
        Text(
            message,
            modifier = Modifier.padding(18.dp),
        )
    }
}