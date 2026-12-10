package app.buzzy

internal object NativeButtplug {
    init {
        System.loadLibrary("buzzy_buttplug")
    }

    @JvmStatic
    external fun initialize(): String

    @JvmStatic
    external fun startScanning(): String

    @JvmStatic
    external fun stopScanning(): String

    @JvmStatic
    external fun getDevicesJson(): String

    @JvmStatic
    external fun setVibration(intensity: Double): String

    @JvmStatic
    external fun stopAll(): String

    @JvmStatic
    external fun shutdown(): String
}