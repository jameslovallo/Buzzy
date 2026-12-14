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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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

    Scaffold { contentPadding ->
        HomeScreen(
            modifier = Modifier.padding(contentPadding),
            snapshot = snapshot,
            deviceState = deviceState,
            nearbyGranted = nearbyGranted,
            notificationAccessGranted = notificationAccessGranted,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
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
            onToggleScanning = {
                if (deviceState.active) DeviceHub.stop(context) else DeviceHub.start(context)
            },
            onDisconnectDevice = { DeviceHub.stop(context) },
            onAppPatternChange = { packageName, pattern ->
                scope.launch { preferences.setAppPattern(packageName, pattern) }
            },
            onSenderPatternChange = { key, pattern ->
                scope.launch { preferences.setSenderPattern(key, pattern) }
            },
        )
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    snapshot: RuleSnapshot,
    deviceState: DeviceState,
    nearbyGranted: Boolean,
    notificationAccessGranted: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleScanning: () -> Unit,
    onDisconnectDevice: (ConnectedDevice) -> Unit,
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Buzzy", style = MaterialTheme.typography.headlineLarge)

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

                Text(
                    if (deviceState.devices.isEmpty()) "Connect a device" else "Device(s) connected",
                    style = MaterialTheme.typography.titleLarge,
                )
                if (deviceState.error != null) InfoCard(deviceState.error)
                if (deviceState.devices.isEmpty()) {
                    Text(
                        if (deviceState.active) "Scanning for compatible devices…"
                        else "Connect a compatible device to get started.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onToggleScanning,
                        enabled = nearbyGranted,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (deviceState.active) "Stop scanning" else "Connect a device")
                    }
                } else {
                    if (deviceState.devices.size > 1) {
                        InfoCard("Disconnecting any row stops the device session and disconnects all listed devices.")
                    }
                    deviceState.devices.forEach { device ->
                        DeviceRow(device, onDisconnect = { onDisconnectDevice(device) })
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Set rules", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Choose apps or senders and the pattern they should use. Only app and sender names appear in search results.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Active rules", style = MaterialTheme.typography.titleLarge)
                if (activeApps.isEmpty() && activeSenders.isEmpty()) {
                    InfoCard("No rules yet. Add an app or sender below to enable a pattern.")
                }
            }
        }

        items(activeApps, key = { "app:${it.key}" }) { (packageName, pattern) ->
            PatternRuleRow(
                title = snapshot.seenApps[packageName] ?: packageName.substringAfterLast('.'),
                subtitle = "App",
                packageName = packageName,
                selected = pattern,
                allowInherit = false,
                onSelected = { selected -> if (selected != null) onAppPatternChange(packageName, selected) },
                onRemove = { onAppPatternChange(packageName, PatternId.OFF) },
            )
        }

        items(activeSenders, key = { "sender:${it.key.packageName}:${it.key.sender}" }) { (key, pattern) ->
            PatternRuleRow(
                title = key.sender,
                subtitle = snapshot.seenApps[key.packageName] ?: key.packageName,
                packageName = key.packageName,
                selected = pattern,
                allowInherit = true,
                onSelected = { onSenderPatternChange(key, it) },
                onRemove = { onSenderPatternChange(key, null) },
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Add an app or sender", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search apps and senders") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                )
            }
        }

        if (searchQuery.isBlank()) {
            item { InfoCard("Search to find apps and sender names. Results are grouped by app.") }
        } else if (sourceGroups.isEmpty()) {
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

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onClick: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            Text(body, color = MaterialTheme.colorScheme.onTertiaryContainer)
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Text(action)
            }
        }
    }
}

@Composable
private fun DeviceRow(device: ConnectedDevice, onDisconnect: () -> Unit) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.BluetoothConnected, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(device.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
        }
    }
}

@Composable
private fun PatternRuleRow(
    title: String,
    subtitle: String,
    packageName: String,
    selected: PatternId?,
    allowInherit: Boolean,
    onSelected: (PatternId?) -> Unit,
    onRemove: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val choices = if (allowInherit) {
        listOf(null, PatternId.OFF, PatternId.PULSE, PatternId.EARTHQUAKE)
    } else {
        listOf(PatternId.OFF, PatternId.PULSE, PatternId.EARTHQUAKE)
    }

    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, end = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(packageName, subtitle)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Box {
                OutlinedButton(onClick = { expanded = true }) {
                    Text(selected?.title ?: "Use app")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    choices.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(choice?.title ?: "Use app rule") },
                            onClick = {
                                onSelected(choice)
                                expanded = false
                            },
                        )
                    }
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove $title rule")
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
            Row(
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(group.packageName, group.appLabel)
                Spacer(Modifier.width(12.dp))
                Text(group.appLabel, style = MaterialTheme.typography.titleMedium)
            }
            if (group.includeApp) {
                SourceChoiceRow(
                    title = group.appLabel,
                    sourceType = "App",
                    packageName = group.packageName,
                    isApp = true,
                    onClick = onAddApp,
                )
            }
            group.senders.forEach { key ->
                SourceChoiceRow(
                    title = key.sender,
                    sourceType = "Sender",
                    packageName = key.packageName,
                    isApp = false,
                    onClick = { onAddSender(key) },
                )
            }
        }
    }
}

@Composable
private fun SourceChoiceRow(
    title: String,
    sourceType: String,
    packageName: String,
    isApp: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isApp) {
            AppIcon(packageName, title)
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(sourceType, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.Add, contentDescription = "Add $sourceType rule for $title")
    }
}

@Composable
private fun AppIcon(packageName: String, label: String) {
    val context = LocalContext.current
    val bitmap = remember(packageName, context) {
        runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bitmap == null) {
        Icon(Icons.Rounded.Apps, contentDescription = "$label app icon", modifier = Modifier.size(40.dp))
    } else {
        Image(bitmap = bitmap, contentDescription = "$label app icon", modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun InfoCard(message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Text(
            message,
            modifier = Modifier.padding(18.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}