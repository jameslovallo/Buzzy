package app.buzzy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DeviceForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitoringJob: Job? = null
    private var bleDiagnostics: BleDiagnostics? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasBluetoothPermissions(this)) {
            DeviceHub.update(DeviceState(error = "Nearby-device permission is required before scanning."))
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForegroundService()
        if (bleDiagnostics == null) {
            bleDiagnostics = BleDiagnostics(this).also { it.start() }
        }
        if (monitoringJob?.isActive != true) {
            monitoringJob = serviceScope.launch {
                try {
                    check(hasBluetoothPermissions(this@DeviceForegroundService)) {
                        "Nearby-device permission is required before scanning."
                    }
                    val initResult = NativeButtplug.initialize()
                    Log.i(TAG, "initialize -> $initResult")
                    checkNativeResult(initResult)
                    val scanResult = NativeButtplug.startScanning()
                    Log.i(TAG, "startScanning -> $scanResult")
                    checkNativeResult(scanResult)
                    while (isActive) {
                        val devices = DeviceHub.refreshDevices()
                        Log.d(TAG, "refreshDevices -> ${devices.size} device(s) ${devices.map { it.name }}")
                        DeviceHub.update(
                            DeviceState(
                                active = true,
                                scanning = true,
                                devices = devices,
                            ),
                        )
                        delay(1_500)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.e(TAG, "Device scanning stopped", error)
                    DeviceHub.update(DeviceState(error = error.message ?: "Unable to scan."))
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitoringJob?.cancel()
        serviceScope.cancel()
        bleDiagnostics?.stop()
        bleDiagnostics = null
        PatternPlayer.stop()
        val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        cleanupScope.launch {
            runCatching { NativeButtplug.stopAll() }
            runCatching { NativeButtplug.stopScanning() }
            runCatching { NativeButtplug.shutdown() }
            DeviceHub.update(DeviceState())
            cleanupScope.cancel()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForegroundService() {
        val notification = NotificationCompat.Builder(this, DEVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.device_service_notification))
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            DEVICE_CHANNEL_ID,
            getString(R.string.device_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.device_channel_description)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val DEVICE_CHANNEL_ID = "connected_devices"
        const val NOTIFICATION_ID = 7321
        const val TAG = "BuzzyDevices"
    }
}