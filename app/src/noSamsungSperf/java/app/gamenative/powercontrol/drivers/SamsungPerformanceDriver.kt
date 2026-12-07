package app.gamenative.powercontrol.drivers

import android.content.Context

/**
 * Stand-in used when the Samsung Performance SDK jar is not present at build time.
 *
 * The SDK is proprietary to Samsung and is not redistributed in this repository. To build
 * the real driver, download the SDK from Samsung and place it at
 * `app/src/main/lib/perfsdk-v1.0.0.jar`; Gradle then compiles `src/samsungSperf` instead.
 */
@Suppress("UNUSED_PARAMETER")
class SamsungPerformanceDriver(context: Context) : NoOpPerformanceDriver() {
    companion object {
        fun isSamsungDevice(): Boolean =
            android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    }

    override fun isDriverSupported(): Boolean = false
}
