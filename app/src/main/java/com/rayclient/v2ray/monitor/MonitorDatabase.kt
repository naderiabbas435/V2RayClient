package com.rayclient.v2ray.monitor

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MonitorDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {
    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SAMPLES (
                ts INTEGER PRIMARY KEY,
                ram_total_mb REAL NOT NULL,
                ram_used_mb REAL NOT NULL,
                ram_avail_mb REAL NOT NULL,
                app_pss_mb REAL NOT NULL,
                battery_pct INTEGER NOT NULL,
                battery_charging INTEGER NOT NULL,
                battery_temp_c REAL NOT NULL,
                battery_voltage_mv INTEGER NOT NULL,
                battery_health TEXT NOT NULL,
                battery_tech TEXT NOT NULL,
                battery_plugged TEXT NOT NULL,
                cpu_system_pct REAL,
                cpu_app_pct REAL NOT NULL,
                cpu_freq_avg_mhz INTEGER,
                thermal_status INTEGER NOT NULL,
                rx_bps INTEGER NOT NULL,
                tx_bps INTEGER NOT NULL,
                ping_ms INTEGER,
                jitter_ms REAL,
                loss_pct REAL,
                storage_total_gb REAL NOT NULL,
                storage_used_gb REAL NOT NULL,
                app_internal_mb REAL NOT NULL,
                db_size_kb INTEGER NOT NULL,
                vpn_connected INTEGER NOT NULL,
                engine_name TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_samples_ts ON $TABLE_SAMPLES(ts)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SESSIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                config_name TEXT NOT NULL,
                engine_name TEXT NOT NULL,
                start_ts INTEGER NOT NULL,
                end_ts INTEGER NOT NULL,
                duration_sec INTEGER NOT NULL,
                rx_bytes INTEGER NOT NULL,
                tx_bytes INTEGER NOT NULL,
                avg_ping_ms INTEGER,
                avg_jitter_ms REAL,
                avg_loss_pct REAL,
                final_status TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sessions_start ON $TABLE_SESSIONS(start_ts DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema v1 — future migrations go here cleanly without dropping user data.
    }

    fun insertSample(sample: MonitorSample) {
        runCatching {
            val cv = ContentValues().apply {
                put("ts", sample.ts)
                put("ram_total_mb", sample.ramTotalMb)
                put("ram_used_mb", sample.ramUsedMb)
                put("ram_avail_mb", sample.ramAvailMb)
                put("app_pss_mb", sample.appPssMb)
                put("battery_pct", sample.batteryPct)
                put("battery_charging", if (sample.batteryCharging) 1 else 0)
                put("battery_temp_c", sample.batteryTempC)
                put("battery_voltage_mv", sample.batteryVoltageMv)
                put("battery_health", sample.batteryHealth)
                put("battery_tech", sample.batteryTech)
                put("battery_plugged", sample.batteryPlugged)
                if (sample.cpuSystemPct != null) put("cpu_system_pct", sample.cpuSystemPct) else putNull("cpu_system_pct")
                put("cpu_app_pct", sample.cpuAppPct)
                if (sample.cpuFreqAvgMhz != null) put("cpu_freq_avg_mhz", sample.cpuFreqAvgMhz) else putNull("cpu_freq_avg_mhz")
                put("thermal_status", sample.thermalStatus)
                put("rx_bps", sample.rxBytesPerSec)
                put("tx_bps", sample.txBytesPerSec)
                if (sample.pingMs != null) put("ping_ms", sample.pingMs) else putNull("ping_ms")
                if (sample.jitterMs != null) put("jitter_ms", sample.jitterMs) else putNull("jitter_ms")
                if (sample.packetLossPct != null) put("loss_pct", sample.packetLossPct) else putNull("loss_pct")
                put("storage_total_gb", sample.storageTotalGb)
                put("storage_used_gb", sample.storageUsedGb)
                put("app_internal_mb", sample.appInternalMb)
                put("db_size_kb", sample.dbSizeKb)
                put("vpn_connected", if (sample.vpnConnected) 1 else 0)
                put("engine_name", sample.engineName)
            }
            writableDatabase.insertWithOnConflict(TABLE_SAMPLES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun querySamplesSince(sinceMs: Long, maxPoints: Int = 180): List<MonitorSample> {
        val raw = mutableListOf<MonitorSample>()
        runCatching {
            readableDatabase.rawQuery(
                "SELECT * FROM $TABLE_SAMPLES WHERE ts >= ? ORDER BY ts ASC",
                arrayOf(sinceMs.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val cpuSysIdx = c.getColumnIndexOrThrow("cpu_system_pct")
                    val cpuFreqIdx = c.getColumnIndexOrThrow("cpu_freq_avg_mhz")
                    val pingIdx = c.getColumnIndexOrThrow("ping_ms")
                    val jitterIdx = c.getColumnIndexOrThrow("jitter_ms")
                    val lossIdx = c.getColumnIndexOrThrow("loss_pct")
                    raw.add(
                        MonitorSample(
                            ts = c.getLong(c.getColumnIndexOrThrow("ts")),
                            ramTotalMb = c.getDouble(c.getColumnIndexOrThrow("ram_total_mb")),
                            ramUsedMb = c.getDouble(c.getColumnIndexOrThrow("ram_used_mb")),
                            ramAvailMb = c.getDouble(c.getColumnIndexOrThrow("ram_avail_mb")),
                            appPssMb = c.getDouble(c.getColumnIndexOrThrow("app_pss_mb")),
                            batteryPct = c.getInt(c.getColumnIndexOrThrow("battery_pct")),
                            batteryCharging = c.getInt(c.getColumnIndexOrThrow("battery_charging")) == 1,
                            batteryTempC = c.getFloat(c.getColumnIndexOrThrow("battery_temp_c")),
                            batteryVoltageMv = c.getInt(c.getColumnIndexOrThrow("battery_voltage_mv")),
                            batteryHealth = c.getString(c.getColumnIndexOrThrow("battery_health")),
                            batteryTech = c.getString(c.getColumnIndexOrThrow("battery_tech")),
                            batteryPlugged = c.getString(c.getColumnIndexOrThrow("battery_plugged")),
                            cpuSystemPct = if (c.isNull(cpuSysIdx)) null else c.getDouble(cpuSysIdx),
                            cpuAppPct = c.getDouble(c.getColumnIndexOrThrow("cpu_app_pct")),
                            cpuFreqAvgMhz = if (c.isNull(cpuFreqIdx)) null else c.getInt(cpuFreqIdx),
                            thermalStatus = c.getInt(c.getColumnIndexOrThrow("thermal_status")),
                            rxBytesPerSec = c.getLong(c.getColumnIndexOrThrow("rx_bps")),
                            txBytesPerSec = c.getLong(c.getColumnIndexOrThrow("tx_bps")),
                            pingMs = if (c.isNull(pingIdx)) null else c.getLong(pingIdx),
                            jitterMs = if (c.isNull(jitterIdx)) null else c.getDouble(jitterIdx),
                            packetLossPct = if (c.isNull(lossIdx)) null else c.getDouble(lossIdx),
                            storageTotalGb = c.getDouble(c.getColumnIndexOrThrow("storage_total_gb")),
                            storageUsedGb = c.getDouble(c.getColumnIndexOrThrow("storage_used_gb")),
                            appInternalMb = c.getDouble(c.getColumnIndexOrThrow("app_internal_mb")),
                            dbSizeKb = c.getLong(c.getColumnIndexOrThrow("db_size_kb")),
                            vpnConnected = c.getInt(c.getColumnIndexOrThrow("vpn_connected")) == 1,
                            engineName = c.getString(c.getColumnIndexOrThrow("engine_name"))
                        )
                    )
                }
            }
        }
        if (raw.size <= maxPoints || maxPoints <= 0) return raw
        val step = raw.size.toDouble() / maxPoints.toDouble()
        val downsampled = ArrayList<MonitorSample>(maxPoints)
        var i = 0.0
        while (i.toInt() < raw.size && downsampled.size < maxPoints) {
            downsampled.add(raw[i.toInt()])
            i += step
        }
        if (downsampled.lastOrNull()?.ts != raw.last().ts) {
            downsampled.add(raw.last())
        }
        return downsampled
    }

    fun getSampleCount(): Int = runCatching {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_SAMPLES", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }.getOrDefault(0)

    fun insertSession(session: VpnSessionRecord) {
        runCatching {
            val cv = ContentValues().apply {
                put("config_name", session.configName)
                put("engine_name", session.engineName)
                put("start_ts", session.startTimeMs)
                put("end_ts", session.endTimeMs)
                put("duration_sec", session.durationSec)
                put("rx_bytes", session.rxBytes)
                put("tx_bytes", session.txBytes)
                if (session.avgPingMs != null) put("avg_ping_ms", session.avgPingMs) else putNull("avg_ping_ms")
                if (session.avgJitterMs != null) put("avg_jitter_ms", session.avgJitterMs) else putNull("avg_jitter_ms")
                if (session.avgLossPct != null) put("avg_loss_pct", session.avgLossPct) else putNull("avg_loss_pct")
                put("final_status", session.finalStatus)
            }
            writableDatabase.insert(TABLE_SESSIONS, null, cv)
        }
    }

    fun querySessions(limit: Int = 60): List<VpnSessionRecord> {
        val list = mutableListOf<VpnSessionRecord>()
        runCatching {
            readableDatabase.rawQuery(
                "SELECT * FROM $TABLE_SESSIONS ORDER BY start_ts DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val pingIdx = c.getColumnIndexOrThrow("avg_ping_ms")
                    val jitterIdx = c.getColumnIndexOrThrow("avg_jitter_ms")
                    val lossIdx = c.getColumnIndexOrThrow("avg_loss_pct")
                    list.add(
                        VpnSessionRecord(
                            id = c.getLong(c.getColumnIndexOrThrow("id")),
                            configName = c.getString(c.getColumnIndexOrThrow("config_name")),
                            engineName = c.getString(c.getColumnIndexOrThrow("engine_name")),
                            startTimeMs = c.getLong(c.getColumnIndexOrThrow("start_ts")),
                            endTimeMs = c.getLong(c.getColumnIndexOrThrow("end_ts")),
                            durationSec = c.getLong(c.getColumnIndexOrThrow("duration_sec")),
                            rxBytes = c.getLong(c.getColumnIndexOrThrow("rx_bytes")),
                            txBytes = c.getLong(c.getColumnIndexOrThrow("tx_bytes")),
                            avgPingMs = if (c.isNull(pingIdx)) null else c.getLong(pingIdx),
                            avgJitterMs = if (c.isNull(jitterIdx)) null else c.getDouble(jitterIdx),
                            avgLossPct = if (c.isNull(lossIdx)) null else c.getDouble(lossIdx),
                            finalStatus = c.getString(c.getColumnIndexOrThrow("final_status"))
                        )
                    )
                }
            }
        }
        return list
    }

    fun queryEngineComparison(sinceMs: Long): List<EngineComparisonRow> {
        val sampleStats = mutableMapOf<String, Triple<Int, Double, Pair<Double, Double>>>()
        runCatching {
            readableDatabase.rawQuery(
                """
                SELECT engine_name, COUNT(*), AVG(app_pss_mb), AVG(cpu_app_pct), AVG(battery_temp_c)
                FROM $TABLE_SAMPLES
                WHERE vpn_connected = 1 AND ts >= ?
                GROUP BY engine_name
                """.trimIndent(),
                arrayOf(sinceMs.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val engine = c.getString(0).ifBlank { "Unknown" }
                    sampleStats[engine] = Triple(
                        c.getInt(1),
                        c.getDouble(2),
                        Pair(c.getDouble(3), c.getDouble(4))
                    )
                }
            }
        }
        val sessionStats = mutableMapOf<String, Pair<Int, Long>>()
        runCatching {
            readableDatabase.rawQuery(
                """
                SELECT engine_name, COUNT(*), COALESCE(SUM(duration_sec), 0)
                FROM $TABLE_SESSIONS
                WHERE start_ts >= ?
                GROUP BY engine_name
                """.trimIndent(),
                arrayOf(sinceMs.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val engine = c.getString(0).ifBlank { "Unknown" }
                    sessionStats[engine] = Pair(c.getInt(1), c.getLong(2))
                }
            }
        }
        val allEngines = (sampleStats.keys + sessionStats.keys).distinct().sorted()
        return allEngines.map { eng ->
            val st = sampleStats[eng]
            val ss = sessionStats[eng]
            EngineComparisonRow(
                engineName = eng,
                sampleCount = st?.first ?: 0,
                avgAppPssMb = st?.second ?: 0.0,
                avgAppCpuPct = st?.third?.first ?: 0.0,
                avgBatteryTempC = st?.third?.second ?: 0.0,
                sessionCount = ss?.first ?: 0,
                totalDurationSec = ss?.second ?: 0L
            )
        }
    }

    fun pruneOlderThan(cutoffMs: Long) {
        runCatching {
            writableDatabase.delete(TABLE_SAMPLES, "ts < ?", arrayOf(cutoffMs.toString()))
            writableDatabase.delete(TABLE_SESSIONS, "end_ts < ?", arrayOf(cutoffMs.toString()))
        }
    }

    fun clearAll() {
        runCatching {
            writableDatabase.delete(TABLE_SAMPLES, null, null)
            writableDatabase.delete(TABLE_SESSIONS, null, null)
        }
    }

    fun getDatabaseSizeBytes(): Long = runCatching {
        val f = appContext.getDatabasePath(DB_NAME)
        if (f.exists()) f.length() else 0L
    }.getOrDefault(0L)

    companion object {
        const val DB_NAME = "nuvix_monitor.db"
        const val DB_VERSION = 1
        private const val TABLE_SAMPLES = "monitor_samples"
        private const val TABLE_SESSIONS = "vpn_sessions"
    }
}
