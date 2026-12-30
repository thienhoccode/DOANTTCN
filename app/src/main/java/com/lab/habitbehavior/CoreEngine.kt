package com.lab.habitbehavior

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Đọc dữ liệu thống kê sử dụng thực tế theo thời gian thực từ hệ điều hành Android
object AndroidUsageHelper {
    private val ignoredSystemPackages = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.miui.home"
    )

    private fun formatDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)

    fun getTodayString(): String = formatDate(Date())

    fun getDateDaysAgo(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return formatDate(cal.time)
    }

    fun getCurrentTimeFormatted(): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    @Suppress("DEPRECATION")
    fun hasUsagePermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    private fun resolveAppName(pm: PackageManager, packageName: String): String {
        val lower = packageName.lowercase()
        if (lower.contains("trill") || lower.contains("musically") || lower.contains("aweme")) {
            return "TikTok"
        }
        return try {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    fun readRecentRealUsage(context: Context, daysBack: Int = 7): List<UsageLogEntity> {
        if (!hasUsagePermission(context)) return emptyList()

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val pm = context.packageManager

        val startCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(daysBack - 1))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endTime = System.currentTimeMillis()
        // FR-08: không đọc lại dữ liệu phát sinh trước lần xóa gần nhất
        val startTime = maxOf(startCal.timeInMillis, AppMeta(context).clearedAt)

        val usageEvents = usageStatsManager.queryEvents(startTime, endTime)
            ?: return emptyList()

        val raw = mutableListOf<RawEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg == context.packageName || pkg in ignoredSystemPackages) continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> raw.add(RawEvent(pkg, true, event.timeStamp))
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> raw.add(RawEvent(pkg, false, event.timeStamp))
            }
        }
        return UsageAggregator.aggregate(raw, endTime)
            .map { it.copy(appName = resolveAppName(pm, it.packageName)) }
    }
}