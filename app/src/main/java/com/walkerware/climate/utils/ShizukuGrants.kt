package com.walkerware.climate.utils

import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.Manifest
import android.app.AlarmManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import java.util.concurrent.CompletableFuture

/**
 * Shizuku permission flow: ask for Shizuku access, then grant everything
 * Climate needs in one tap (runtime permissions + appops + battery
 * whitelist) through a Shizuku shell. Adapted from Walker Capsule's
 * ShizukuGrants to Climate's permission set.
 */
object ShizukuGrants {
    private const val TAG = "WalkerClimate"
    private const val REQUEST_CODE = 1001
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var listenerRegistered = false

    @Volatile private var appContextRef: Context? = null


    /** Runs on the main thread after a permission-request-triggered auto setup completes. */
    @Volatile var onAutoSetupDone: (() -> Unit)? = null

    private val newProcessMethod by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        ).apply { isAccessible = true }
    }

    fun isInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess

    fun isRunning(): Boolean {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return true
        // The UI runs in a non-provider process that never receives the binder
        // push; fetch it from the provider process (no-op in the provider process).
        val ctx = appContextRef ?: return false
        runCatching { ShizukuProvider.requestBinderForNonProviderProcess(ctx) }
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    /**
     * Recovers a stale binder after the Shizuku server restarted while this
     * process was already running (the server only pushes fresh binders to
     * newly started client processes, so pingBinder stays false until then).
     * Restarts the process once (rate-limited) so it re-receives the binder.
     * Returns true when a restart was scheduled.
     */
    fun recoverBinderByRestart(context: Context): Boolean {
        val prefs = context.getSharedPreferences("shizuku_recovery", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_restart_at", 0L) < 10 * 60 * 1000L) return false
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return false
        prefs.edit().putLong("last_restart_at", now).apply()
        val pi = PendingIntent.getActivity(
            context, 7101,
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        alarms.set(AlarmManager.RTC_WAKEUP, now + 800, pi)
        Handler(Looper.getMainLooper()).postDelayed({ kotlin.system.exitProcess(0) }, 700)
        return true
    }


    fun hasPermission(): Boolean =
        isRunning() && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    /** Registers the grant-result listener once; on grant it runs the full setup. */
    fun ensureListener(context: Context) {
        if (listenerRegistered) return
        synchronized(this) {
            if (listenerRegistered) return
            listenerRegistered = true
        }
        val app = context.applicationContext
        appContextRef = app
        runCatching {
            Shizuku.addRequestPermissionResultListener { _, grantResult ->
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    scope.launch {
                        runCatching { autoGrantSetup(app) }
                        mainHandler.post { onAutoSetupDone?.invoke() }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "could not register Shizuku permission listener: ${it.message}") }
    }

    fun requestPermission(context: Context) {
        ensureListener(context)
        if (!isRunning()) return
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure { Log.w(TAG, "Shizuku permission request failed: ${it.message}") }
    }

    suspend fun runShell(command: String): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        runCatching {
            val process = newProcessMethod.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val stdout = CompletableFuture.supplyAsync { process.inputStream.bufferedReader().use { it.readText() } }
            val stderr = CompletableFuture.supplyAsync { process.errorStream.bufferedReader().use { it.readText() } }
            val exit = process.waitFor()
            val out = stdout.get().trim()
            val err = stderr.get().trim()
            if (exit != 0) throw RuntimeException("shell exit $exit: $err $out".trim())
            out
        }
    }

    /** True when every permission/appop the one-tap setup grants is currently granted. */
    fun allGranted(context: Context): Boolean {
        val pkg = context.packageName
        fun granted(perm: String) = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        if (!granted(Manifest.permission.POST_NOTIFICATIONS)) return false
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION)) return false
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) return false
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarms?.canScheduleExactAlarms() == false) return false
        if (!context.packageManager.canRequestPackageInstalls()) return false
        val power = context.getSystemService(PowerManager::class.java)
        if (power != null && !power.isIgnoringBatteryOptimizations(pkg)) return false
        return true
    }

    /** The one-tap setup: runtime grants, exact-alarm/install appops, standby + battery whitelist. */
    suspend fun autoGrantSetup(context: Context): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        val pkg = context.packageName
        // Grant-all covers every runtime permission declared by all Walker
        // apps (Climate, Capsule com.walker.walkercapsule, FrigDroid
        // com.walker.walkerfrigdroid, Walker Call Answer com.walker.callanswer)
        // — keep in sync with all the manifests.
        // Cross-app grants run mid-chain (`;`-joined): failures for a
        // not-installed app don't abort, and our own grants end the list.
        val commands = listOf(
            "appops set $pkg POST_NOTIFICATION allow",
            "appops set $pkg SCHEDULE_EXACT_ALARM allow",
            "appops set $pkg REQUEST_INSTALL_PACKAGES allow",
            "appops set $pkg RUN_IN_BACKGROUND allow",
            "appops set $pkg RUN_ANY_IN_BACKGROUND allow",
            "am set-standby-bucket $pkg active",
            "dumpsys deviceidle whitelist +$pkg",
            // Capsule (declared runtime perms in its manifest)
            "pm grant com.walker.walkercapsule android.permission.POST_NOTIFICATIONS",
            "pm grant com.walker.walkercapsule android.permission.READ_CALENDAR",
            "pm grant com.walker.walkercapsule android.permission.READ_CONTACTS",
            "pm grant com.walker.walkercapsule android.permission.READ_CALL_LOG",
            "pm grant com.walker.walkercapsule android.permission.WRITE_CALL_LOG",
            "pm grant com.walker.walkercapsule android.permission.BLUETOOTH_CONNECT",
            "pm grant com.walker.walkercapsule android.permission.ACCESS_LOCAL_NETWORK",
            "pm grant com.walker.walkercapsule android.permission.WRITE_SECURE_SETTINGS",
            "pm grant com.walker.walkercapsule com.walker.walkerclimate.permission.READ_WEATHER",
            "appops set com.walker.walkercapsule POST_NOTIFICATION allow",
            // FrigDroid (declared runtime perms in its manifest)
            "pm grant com.walker.walkerfrigdroid android.permission.ACCESS_LOCAL_NETWORK",
            "pm grant com.walker.walkerfrigdroid android.permission.RECORD_AUDIO",
            "appops set com.walker.walkerfrigdroid REQUEST_INSTALL_PACKAGES allow",
            // Walker Call Answer (declared runtime perms in its manifest)
            "pm grant com.walker.callanswer android.permission.POST_NOTIFICATIONS",
            "pm grant com.walker.callanswer android.permission.READ_PHONE_STATE",
            "pm grant com.walker.callanswer android.permission.READ_CALL_LOG",
            "pm grant com.walker.callanswer android.permission.READ_CONTACTS",
            "pm grant com.walker.callanswer android.permission.READ_MEDIA_AUDIO",
            "pm grant com.walker.callanswer android.permission.READ_EXTERNAL_STORAGE",
            "pm grant com.walker.callanswer android.permission.WRITE_EXTERNAL_STORAGE",
            "pm grant com.walker.callanswer android.permission.WRITE_SECURE_SETTINGS",
            "appops set com.walker.callanswer POST_NOTIFICATION allow",
            "appops set com.walker.callanswer REQUEST_INSTALL_PACKAGES allow",
            // Call Valet (declared runtime perms in its manifest)
            "pm grant com.walker.callvalet android.permission.ANSWER_PHONE_CALLS",
            "pm grant com.walker.callvalet android.permission.POST_NOTIFICATIONS",
            "pm grant com.walker.callvalet android.permission.READ_CALENDAR",
            "pm grant com.walker.callvalet android.permission.READ_CALL_LOG",
            "pm grant com.walker.callvalet android.permission.READ_CONTACTS",
            "pm grant com.walker.callvalet android.permission.READ_PHONE_NUMBERS",
            "pm grant com.walker.callvalet android.permission.READ_PHONE_STATE",
            "pm grant com.walker.callvalet android.permission.READ_SMS",
            "pm grant com.walker.callvalet android.permission.RECEIVE_MMS",
            "pm grant com.walker.callvalet android.permission.RECEIVE_SMS",
            "pm grant com.walker.callvalet android.permission.SEND_SMS",
            "appops set com.walker.callvalet REQUEST_INSTALL_PACKAGES allow",
            "appops set com.walker.callvalet SCHEDULE_EXACT_ALARM allow",
            // Walker Info (declared runtime perms in its manifest)
            "pm grant com.walker.walkerinfo android.permission.POST_NOTIFICATIONS",
            "pm grant com.walker.walkerinfo android.permission.READ_CONTACTS",
            "pm grant com.walker.walkerinfo com.walker.walkerclimate.permission.READ_WEATHER",
            "appops set com.walker.walkerinfo REQUEST_INSTALL_PACKAGES allow",
            // Walker PKM (declared runtime perms in its manifest)
            "pm grant com.walker.walkerpkm android.permission.RECORD_AUDIO",
            "appops set com.walker.walkerpkm REQUEST_INSTALL_PACKAGES allow",
            "pm grant $pkg android.permission.POST_NOTIFICATIONS",
            "pm grant $pkg android.permission.ACCESS_COARSE_LOCATION",
            "pm grant $pkg android.permission.ACCESS_FINE_LOCATION",
            "pm grant $pkg android.permission.CAMERA",
            "pm grant $pkg android.permission.ACCESS_BACKGROUND_LOCATION",
            "pm grant $pkg android.permission.ACCESS_NOTIFICATION_POLICY"
        )
        runShell(commands.joinToString("; "))
    }
}
