package app.sirrak.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import app.sirrak.core.runtime.InstalledModel

/**
 * 1.9 A-4: reads the report's device facts. Every value here is a system fact or a coarse identity
 * hint; nothing reads chats, documents, preferences, model paths or the model file name.
 */
internal class AndroidDiagnosticsFacts(
    private val context: Context,
    private val appVersionName: String,
    private val appVersionCode: Int,
    private val flavour: String,
    private val engineProvider: String,
    private val selectedModel: () -> InstalledModel?,
) : () -> DiagnosticsFacts {

    override fun invoke(): DiagnosticsFacts {
        val activityManager = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { activityManager?.getMemoryInfo(it) }
        val powerManager = context.getSystemService(PowerManager::class.java)
        val batteryManager = context.getSystemService(BatteryManager::class.java)
        val configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val model = selectedModel()

        val (exits, exitsAvailable) = readExits(activityManager)

        return DiagnosticsFacts(
            app = AppFactsDto(
                versionName = appVersionName,
                versionCode = appVersionCode,
                flavour = flavour,
                locale = runCatching { configuration.locales[0].toLanguageTag() }.getOrDefault("unknown"),
            ),
            device = DeviceFactsDto(
                manufacturer = Build.MANUFACTURER.orEmpty(),
                model = Build.MODEL.orEmpty(),
                device = Build.DEVICE.orEmpty(),
                apiLevel = Build.VERSION.SDK_INT,
                abis = Build.SUPPORTED_ABIS.toList(),
                totalRamMb = memory.totalMem / MEGABYTE,
                freeStorageMb = runCatching { context.filesDir.usableSpace }.getOrDefault(0L) / MEGABYTE,
                densityDpi = metrics.densityDpi,
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            ),
            power = PowerFactsDto(
                thermalStatus = thermalStatus(powerManager),
                batteryPercent = batteryPercent(batteryManager),
                charging = runCatching { batteryManager?.isCharging }.getOrNull(),
            ),
            engine = EngineFactsDto(
                provider = engineProvider,
                modelSelected = model != null,
                modelQuantization = model?.quantization,
                modelSizeMb = model?.sizeBytes?.div(MEGABYTE),
            ),
            exits = exits,
            exitsAvailable = exitsAvailable,
        )
    }

    /** API 30+ (the minimum that exposes a history); older devices report "not available", not zero. */
    private fun readExits(activityManager: ActivityManager?): Pair<List<ExitFactsDto>, Boolean> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList<ExitFactsDto>() to false
        val reasons = runCatching {
            activityManager?.getHistoricalProcessExitReasons(context.packageName, 0, 16).orEmpty()
        }.getOrDefault(emptyList())
        return reasons.map { info ->
            ExitFactsDto(
                reason = DiagnosticsExitReason.nameOf(info.reason),
                timestampMs = info.timestamp,
                importance = DiagnosticsExitReason.importanceNameOf(info.importance),
            )
        } to true
    }

    private fun thermalStatus(powerManager: PowerManager?): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "UNAVAILABLE"
        val status = runCatching { powerManager?.currentThermalStatus }.getOrNull() ?: return "UNAVAILABLE"
        return DiagnosticsThermal.nameOf(status)
    }

    private fun batteryPercent(batteryManager: BatteryManager?): Int? =
        runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.getOrNull()?.takeIf { it in 0..100 }

    private companion object {
        const val MEGABYTE = 1024L * 1024L
    }
}
