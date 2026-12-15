package app.buzzy

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ConnectedDevice(
    val id: Int,
    val name: String,
    val canVibrate: Boolean,
)

data class DeviceState(
    val active: Boolean = false,
    val scanning: Boolean = false,
    val devices: List<ConnectedDevice> = emptyList(),
    val error: String? = null,
)

object DeviceHub {
    private val mutableState = kotlinx.coroutines.flow.MutableStateFlow(DeviceState())
    val state: kotlinx.coroutines.flow.StateFlow<DeviceState> = mutableState

    fun start(context: Context) {
        val intent = Intent(context, DeviceForegroundService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, DeviceForegroundService::class.java))
    }

    internal fun update(state: DeviceState) {
        mutableState.value = state
    }

    suspend fun refreshDevices(): List<ConnectedDevice> = withContext(Dispatchers.IO) {
        val raw = NativeButtplug.getDevicesJson()
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    ConnectedDevice(
                        id = item.optInt("id"),
                        name = item.optString("name", "Buttplug device"),
                        canVibrate = item.optBoolean("canVibrate"),
                    ),
                )
            }
        }
    }
}

object PatternPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playbackMutex = Mutex()
    private var currentJob: Job? = null
    private val lock = Any()

    fun play(pattern: PatternId) {
        if (pattern == PatternId.OFF ||
            !DeviceHub.state.value.active ||
            DeviceHub.state.value.devices.none(ConnectedDevice::canVibrate)
        ) {
            return
        }
        synchronized(lock) {
            currentJob?.cancel()
            currentJob = scope.launch {
                playbackMutex.withLock {
                    try {
                        checkNativeResult(NativeButtplug.initialize())
                        val samples = PatternCatalog.samples(pattern)
                        for (index in 0 until samples.lastIndex) {
                            val sample = samples[index]
                            val intensity = sample.position / 100f
                            checkNativeResult(NativeButtplug.setVibration(intensity.toDouble()))
                            delay(samples[index + 1].atMillis - sample.atMillis)
                        }
                    } catch (_: Exception) {
                        // A missing connection or a rejected device command should not crash the listener.
                    } finally {
                        runCatching { NativeButtplug.stopAll() }
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            currentJob?.cancel()
            currentJob = null
        }
        scope.launch {
            runCatching { NativeButtplug.stopAll() }
        }
    }
}

internal fun checkNativeResult(raw: String) {
    val result = JSONObject(raw)
    if (result.has("error")) error(result.optString("error"))
}