package com.rayclient.v2ray.monitor

enum class MonitorSection(val title: String) {
    DASHBOARD("Monitor"),
    RAM("RAM Monitor"),
    BATTERY("Battery Monitor"),
    CPU("CPU Monitor"),
    NETWORK("Network Monitor"),
    STORAGE("Storage Monitor"),
    APP_USAGE("App Resource Usage"),
    THERMAL("Thermal Monitor"),
    DEVICE_INFO("Device Information"),
    SETTINGS("Monitor Settings")
}

enum class MonitorTimeRange(val label: String, val durationMs: Long) {
    H1("1H", 3_600_000L),
    H6("6H", 6L * 3_600_000L),
    H24("24H", 24L * 3_600_000L),
    D7("7D", 7L * 24L * 3_600_000L),
    D30("30D", 30L * 24L * 3_600_000L)
}

data class MonitorConfig(
    val historyEnabled: Boolean = true,
    val liveChartsEnabled: Boolean = true,
    val sampleIntervalSec: Int = 10,
    val retentionDays: Int = 14,
    val alertsEnabled: Boolean = false,
    val ramAlertThresholdPct: Int = 90,
    val cpuAlertThresholdPct: Int = 85,
    val batteryTempAlertC: Float = 43.0f
)

data class MonitorSample(
    val ts: Long = System.currentTimeMillis(),
    val ramTotalMb: Double = 0.0,
    val ramUsedMb: Double = 0.0,
    val ramAvailMb: Double = 0.0,
    val appPssMb: Double = 0.0,
    val batteryPct: Int = 0,
    val batteryCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batteryHealth: String = "Unknown",
    val batteryTech: String = "Unknown",
    val batteryPlugged: String = "None",
    val cpuSystemPct: Double? = null,
    val cpuAppPct: Double = 0.0,
    val cpuFreqAvgMhz: Int? = null,
    val thermalStatus: Int = -1,
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val pingMs: Long? = null,
    val jitterMs: Double? = null,
    val packetLossPct: Double? = null,
    val storageTotalGb: Double = 0.0,
    val storageUsedGb: Double = 0.0,
    val appInternalMb: Double = 0.0,
    val dbSizeKb: Long = 0L,
    val vpnConnected: Boolean = false,
    val engineName: String = "None"
) {
    val ramUsedPct: Double
        get() = if (ramTotalMb > 0) (ramUsedMb / ramTotalMb * 100.0).coerceIn(0.0, 100.0) else 0.0

    val storageUsedPct: Double
        get() = if (storageTotalGb > 0) (storageUsedGb / storageTotalGb * 100.0).coerceIn(0.0, 100.0) else 0.0

    val storageFreeGb: Double
        get() = (storageTotalGb - storageUsedGb).coerceAtLeast(0.0)
}

data class VpnSessionRecord(
    val id: Long = 0L,
    val configName: String,
    val engineName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSec: Long,
    val rxBytes: Long,
    val txBytes: Long,
    val avgPingMs: Long?,
    val avgJitterMs: Double?,
    val avgLossPct: Double?,
    val finalStatus: String
)

data class MetricStats(
    val min: Double,
    val max: Double,
    val avg: Double
)

data class EngineComparisonRow(
    val engineName: String,
    val sampleCount: Int,
    val avgAppPssMb: Double,
    val avgAppCpuPct: Double,
    val avgBatteryTempC: Double,
    val sessionCount: Int,
    val totalDurationSec: Long
)

data class ComparisonPair(
    val connectedCount: Int = 0,
    val disconnectedCount: Int = 0,
    val connectedAvgPssMb: Double? = null,
    val disconnectedAvgPssMb: Double? = null,
    val connectedAvgAppCpuPct: Double? = null,
    val disconnectedAvgAppCpuPct: Double? = null,
    val connectedAvgTempC: Double? = null,
    val disconnectedAvgTempC: Double? = null,
    val connectedBatteryDropPerHr: Double? = null,
    val disconnectedBatteryDropPerHr: Double? = null
)

data class DeviceInfoSnapshot(
    val manufacturer: String,
    val model: String,
    val brand: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val kernelVersion: String,
    val abiList: String,
    val cpuCores: Int,
    val maxCpuFreqMhz: Int?,
    val totalRamMb: Double,
    val totalStorageGb: Double,
    val screenResolution: String,
    val densityDpi: Int,
    val batterySummary: String,
    val networkSummary: String
)

data class MonitorLiveSnapshot(
    val latest: MonitorSample = MonitorSample(),
    val cpuCoreFreqsMhz: List<Int?> = emptyList(),
    val cpuRestrictedReason: String? = null,
    val thermalLabel: String = "Unavailable",
    val isThrottling: Boolean = false,
    val activeAlertSummary: String? = null,
    val dbSizeBytes: Long = 0L,
    val sampleCount: Int = 0,
    val dailyRxBytes: Long = 0L,
    val dailyTxBytes: Long = 0L,
    val hourlyRxBytes: Long = 0L,
    val hourlyTxBytes: Long = 0L,
    val todayConnectCount: Int = 0,
    val todayDisconnectCount: Int = 0,
    val totalVpnDurationSec: Long = 0L,
    val comparison: ComparisonPair = ComparisonPair()
)
