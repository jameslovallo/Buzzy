package app.buzzy

import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Temporary diagnostic scanner. Logs every distinct advertisement the platform reports under
 * the `BuzzyScan` tag so we can compare what Android sees with what Buttplug identifies.
 */
internal class BleDiagnostics(context: Context) {
    private val scanner = context.getSystemService(BluetoothManager::class.java)
        ?.adapter
        ?.bluetoothLeScanner
    private val seen = ConcurrentHashMap.newKeySet<String>()

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val record = result.scanRecord
            val advertisedName = record?.deviceName
            val systemName = runCatching { result.device.name }.getOrNull()
            val services = record?.serviceUuids
                ?.joinToString(",") { it.uuid.toString() }
                .orEmpty()
            val manufacturers = record?.manufacturerSpecificData?.let { data ->
                (0 until data.size()).joinToString(",") { index -> "%04x".format(data.keyAt(index)) }
            }.orEmpty()
            val key = "${result.device.address}|$advertisedName|$systemName|$services"
            if (!seen.add(key)) return
            Log.i(
                TAG,
                "addr=${result.device.address} advName=$advertisedName name=$systemName " +
                    "rssi=${result.rssi} services=[$services] manufacturers=[$manufacturers]",
            )
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "BLE diagnostic scan failed: $errorCode")
        }
    }

    fun start() {
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        runCatching { scanner?.startScan(null, settings, callback) }
            .onFailure { Log.e(TAG, "Unable to start BLE diagnostic scan", it) }
        Log.i(TAG, "BLE diagnostic scan started")
    }

    fun stop() {
        runCatching { scanner?.stopScan(callback) }
        Log.i(TAG, "BLE diagnostic scan stopped")
    }

    private companion object {
        const val TAG = "BuzzyScan"
    }
}
