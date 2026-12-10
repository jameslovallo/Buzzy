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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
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
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.BluetoothConnected, contentDescription = null) },
                    label = { Text("Connect") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                    label = { Text("Patterns") },
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.Rule, contentDescription = null) },
                    label = { Text("Rules") },
                )
            }
        },
    ) { contentPadding ->
        when (selectedTab) {
            0 -> ConnectScreen(
                modifier = Modifier.padding(contentPadding),
                deviceState = deviceState,
                nearbyGranted = nearbyGranted,
                notificationAccessGranted = notificationAccessGranted,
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
            )

            1 -> PatternScreen(
                modifier = Modifier.padding(contentPadding),
                canPlay = deviceState.active && deviceState.devices.any(ConnectedDevice::canVibrate),
                onPlay = PatternPlayer::play,
                onStop = PatternPlayer::stop,
            )

            else -> RulesScreen(
                modifier = Modifier.padding(contentPadding),
                snapshot = snapshot,
                onAppPatternChange = { packageName, pattern ->
                    scope.launch { preferences.setAppPattern(packageName, pattern) }
                },
                onSenderPatternChange = { key, pattern ->
                    scope.launch { preferences.setSenderPattern(key, pattern) }
                },
            )
        }
    }
}

@Composable
private fun ConnectScreen(
    modifier: Modifier = Modifier,
    deviceState: DeviceState,
    nearbyGranted: Boolean,
    notificationAccessGranted: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleScanning: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Buzzy", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Your notifications, with a little rhythm.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!notificationAccessGranted) {
            PermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "Allow notification access",
                body = "Android requires you to approve notification access in Settings. Buzzy only uses it to match sources you explicitly enable.",
                action = "Open notification settings",
                onClick = onOpenNotificationSettings,
            )
        }

        if (!nearbyGranted) {
            PermissionCard(
                icon = Icons.Rounded.BluetoothConnected,
                title = "Allow nearby devices",
                body = "Bluetooth access is needed to discover and control compatible devices nearby.",
                action = "Grant permissions",
                onClick = onRequestPermissions,
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.BluetoothConnected,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Nearby devices", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    when {
                        deviceState.error != null -> deviceState.error
                        deviceState.active && deviceState.devices.isNotEmpty() ->
                            "${deviceState.devices.size} device${if (deviceState.devices.size == 1) "" else "s"} found"
                        deviceState.active -> "Scanning for compatible devices…"
                        else -> "Connect one or more Buttplug-compatible devices to get started."
                    },
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Button(
                    onClick = onToggleScanning,
                    enabled = nearbyGranted,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (deviceState.active) "Stop scanning and disconnect" else "Start scanning")
                }
            }
        }

        if (deviceState.devices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Connected", style = MaterialTheme.typography.titleLarge)
                deviceState.devices.forEach { device ->
                    DeviceCard(device)
                }
            }
        }

        Card {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quiet by default", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Every app and sender starts off. Choose a pattern in Rules before any notification can trigger a device.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun DeviceCard(device: ConnectedDevice) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.BluetoothConnected, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (device.canVibrate) "Vibration ready" else "No vibration output detected",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val indicatorColor = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .size(12.dp)
                    .padding(1.dp),
            ) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawCircle(indicatorColor)
                }
            }
        }
    }
}

@Composable
private fun PatternScreen(
    modifier: Modifier = Modifier,
    canPlay: Boolean,
    onPlay: (PatternId) -> Unit,
    onStop: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Patterns", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Try a pattern when a device is connected. These previews are manual; notification rules remain off until you enable them.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!canPlay) InfoCard("Start scanning and connect a vibration-capable device to try a pattern.")
        PatternCard(PatternId.PULSE, canPlay, onPlay)
        PatternCard(PatternId.EARTHQUAKE, canPlay, onPlay)
        TextButton(onClick = onStop, modifier = Modifier.align(Alignment.End)) {
            Text("Stop vibration")
        }
    }
}

@Composable
private fun PatternCard(pattern: PatternId, enabled: Boolean, onPlay: (PatternId) -> Unit) {
    Card {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Vibration, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(pattern.title, style = MaterialTheme.typography.titleLarge)
            }
            Text(pattern.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${PatternCatalog.totalDurationMillis(pattern) / 1_000.0}s preview",
                style = MaterialTheme.typography.labelLarge,
            )
            Button(onClick = { onPlay(pattern) }, enabled = enabled) { Text("Try pattern") }
        }
    }
}

@Composable
private fun RulesScreen(
    modifier: Modifier = Modifier,
    snapshot: RuleSnapshot,
    onAppPatternChange: (String, PatternId) -> Unit,
    onSenderPatternChange: (SenderRuleKey, PatternId?) -> Unit,
) {
    val apps = remember(snapshot.seenApps) { snapshot.seenApps.toList().sortedBy { it.second.lowercase() } }
    val senders = remember(snapshot.seenSenders, snapshot.seenApps) {
        snapshot.seenSenders.sortedWith(
            compareBy<SenderRuleKey>({ snapshot.seenApps[it.packageName].orEmpty().lowercase() }, { it.sender.lowercase() }),
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Notification rules", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "Choose which apps or senders may trigger a pattern. All app rules start off; sender rules inherit their app setting until changed.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item { Text("Apps", style = MaterialTheme.typography.titleLarge) }
        if (apps.isEmpty()) {
            item {
                InfoCard("Apps appear here after they post a notification while Buzzy has access.")
            }
        } else {
            items(apps, key = { "app:${it.first}" }) { (packageName, label) ->
                PatternRuleRow(
                    title = label,
                    subtitle = packageName,
                    selected = snapshot.appPattern(packageName),
                    allowInherit = false,
                    onSelected = { pattern ->
                        if (pattern != null) onAppPatternChange(packageName, pattern)
                    },
                )
            }
        }

        item { Text("Senders", style = MaterialTheme.typography.titleLarge) }
        if (senders.isEmpty()) {
            item { InfoCard("Sender rules appear here after Buzzy sees a notification title.") }
        } else {
            items(senders, key = { "sender:${it.packageName}:${it.sender}" }) { key ->
                PatternRuleRow(
                    title = key.sender,
                    subtitle = snapshot.seenApps[key.packageName] ?: key.packageName,
                    selected = snapshot.senderPattern(key),
                    allowInherit = true,
                    onSelected = { onSenderPatternChange(key, it) },
                )
            }
        }
    }
}

@Composable
private fun PatternRuleRow(
    title: String,
    subtitle: String,
    selected: PatternId?,
    allowInherit: Boolean,
    onSelected: (PatternId?) -> Unit,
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
        }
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