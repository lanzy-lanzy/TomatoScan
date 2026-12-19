package com.ml.tomatoscan.ai

import android.app.ActivityManager
import android.content.Context

/**
 * Hardware profile snapshot used to evaluate whether a device can safely run
 * local quantized Llama models without starving Android memory.
 */
data class DeviceHardwareProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val cpuCores: Int,
    val isLowRamDevice: Boolean
) {
    /**
     * Minimum practical threshold for a 1B–3B Q4_K_M quantized Llama model on Android:
     * >= 4 GB total RAM and >= 1.2 GB currently available RAM, and not flagged as a low-RAM device.
     */
    val isSuitableForLocalLlama: Boolean
        get() = !isLowRamDevice && totalRamMb >= MIN_TOTAL_RAM_MB && availableRamMb >= MIN_AVAILABLE_RAM_MB

    fun summary(): String {
        val totalGb = String.format(java.util.Locale.US, "%.1f", totalRamMb / 1024.0)
        val availGb = String.format(java.util.Locale.US, "%.1f", availableRamMb / 1024.0)
        val readiness = if (isSuitableForLocalLlama) "Ready for 1B–3B Q4 local LLM" else "Limited RAM for local LLM"
        return "$cpuCores cores • ${availGb}/${totalGb} GB RAM free ($readiness)"
    }

    companion object {
        const val MIN_TOTAL_RAM_MB = 3800L // ~4 GB device class
        const val MIN_AVAILABLE_RAM_MB = 1200L
    }
}

fun interface HardwareProfileProvider {
    fun getProfile(): DeviceHardwareProfile
}

class AndroidHardwareChecker(private val context: Context) : HardwareProfileProvider {
    override fun getProfile(): DeviceHardwareProfile {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            val totalMb = memInfo.totalMem / (1024L * 1024L)
            val availMb = memInfo.availMem / (1024L * 1024L)
            val isLowRam = am?.isLowRamDevice ?: false
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            DeviceHardwareProfile(
                totalRamMb = totalMb,
                availableRamMb = availMb,
                cpuCores = cores,
                isLowRamDevice = isLowRam
            )
        } catch (_: Exception) {
            DeviceHardwareProfile(
                totalRamMb = 0L,
                availableRamMb = 0L,
                cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
                isLowRamDevice = true
            )
        }
    }
}
