package com.walkerware.climate.weather.sky

import android.content.Context
import com.walkerware.climate.weather.provider.ProviderHttp
import org.json.JSONObject
import java.io.File
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

data class NetEclipse(val at: Long, val solar: Boolean, val kind: String)

/**
 * Network sky data merged into the locally computed SkyEvents list.
 * Sources are public-domain / public: CycleCalcs astronomy-data CSVs
 * (eclipses 1700-2200, exact season instants) and NOAA SWPC's OVATION
 * aurora nowcast grid. Catalogs cache 7 days, OVATION 30 minutes;
 * any failure silently falls back to the built-in tables/formulas.
 */
internal object SkyNetwork {
    private const val PREFS = "sky_events_network"
    private const val CATALOG_TTL_MS = 7 * 24 * 60 * 60_000L
    private const val OVAL_TTL_MS = 30 * 60_000L
    private const val SOLAR_URL =
        "https://raw.githubusercontent.com/cyclecalcs/astronomy-data/main/data/eclipses/solar-eclipses.csv"
    private const val LUNAR_URL =
        "https://raw.githubusercontent.com/cyclecalcs/astronomy-data/main/data/eclipses/lunar-eclipses.csv"
    private const val SEASONS_URL =
        "https://raw.githubusercontent.com/cyclecalcs/astronomy-data/main/data/seasons/seasons.csv"
    private const val OVATION_URL = "https://services.swpc.noaa.gov/json/ovation_aurora_latest.json"

    private suspend fun cachedText(context: Context, key: String, url: String, ttlMs: Long): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = prefs.getLong(key + "_ts", 0L)
        val cached = prefs.getString(key, null)
        if (cached != null && System.currentTimeMillis() - ts < ttlMs) return cached
        val fresh = runCatching { ProviderHttp.get(url) }.getOrNull() ?: return cached
        prefs.edit().putString(key, fresh).putLong(key + "_ts", System.currentTimeMillis()).apply()
        return fresh
    }

    suspend fun eclipses(context: Context): List<NetEclipse> {
        val out = mutableListOf<NetEclipse>()
        val solar = cachedText(context, "eclipses_solar", SOLAR_URL, CATALOG_TTL_MS)
        solar?.lines()?.forEach { line ->
            val f = line.split(",")
            if (f.size >= 2 && f[0] != "peak_utc") {
                runCatching {
                    out += NetEclipse(Instant.parse(f[0].trim()).toEpochMilli(), true, f[1].trim())
                }
            }
        }
        val lunar = cachedText(context, "eclipses_lunar", LUNAR_URL, CATALOG_TTL_MS)
        lunar?.lines()?.forEach { line ->
            val f = line.split(",")
            if (f.size >= 2 && f[0] != "peak_utc") {
                runCatching {
                    out += NetEclipse(Instant.parse(f[0].trim()).toEpochMilli(), false, f[1].trim())
                }
            }
        }
        return out
    }

    suspend fun seasons(context: Context): Map<String, Long> {
        val text = cachedText(context, "seasons", SEASONS_URL, CATALOG_TTL_MS) ?: return emptyMap()
        val out = mutableMapOf<String, Long>()
        text.lines().forEach { line ->
            val f = line.split(",")
            if (f.size >= 3 && f[0] != "year") {
                runCatching {
                    out["${f[0].trim()}:${f[1].trim()}"] = Instant.parse(f[2].trim()).toEpochMilli()
                }
            }
        }
        return out
    }

    /** OVATION aurora viewing probability (0-100) at the nearest grid point, or null. */
    suspend fun auroraOval(context: Context, latitude: Double, longitude: Double): Double? {
        val file = File(context.cacheDir, "ovation_aurora_latest.json")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < OVAL_TTL_MS
        val text = if (fresh) {
            runCatching { file.readText() }.getOrNull()
        } else {
            runCatching {
                val t = ProviderHttp.get(OVATION_URL)
                file.writeText(t)
                t
            }.getOrNull() ?: runCatching { file.readText() }.getOrNull()
        } ?: return null
        val coords = runCatching { JSONObject(text).optJSONArray("coordinates") }.getOrNull() ?: return null
        val wantLon = ((longitude.roundToInt() % 360) + 360) % 360
        val wantLat = latitude.roundToInt()
        for (i in 0 until coords.length()) {
            val c = coords.optJSONArray(i) ?: continue
            if (c.optInt(0) == wantLon && c.optInt(1) == wantLat) {
                return abs(c.optDouble(2, -1.0)).takeIf { it >= 0 }
            }
        }
        return null
    }
}
