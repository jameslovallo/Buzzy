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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.buzzy.ui.BuzzyHomeScreen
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
    val snapshot by preferences.snapshot.collectAsStateWithLifecycle(
        initialValue = RuleSnapshot(),
    )
    val deviceState by DeviceHub.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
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

    BuzzyHomeScreen(
        snapshot = snapshot,
        deviceState = deviceState,
        nearbyGranted = nearbyGranted,
        notificationAccessGranted = notificationAccessGranted,
        onPairDevice = { DeviceHub.start(context) },
        onStopDevice = { DeviceHub.stop(context) },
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
        onSetAppPattern = { packageName, pattern ->
            scope.launch { preferences.setAppPattern(packageName, pattern) }
        },
        onSetSenderPattern = { key, pattern ->
            scope.launch { preferences.setSenderPattern(key, pattern) }
        },
    )
}
