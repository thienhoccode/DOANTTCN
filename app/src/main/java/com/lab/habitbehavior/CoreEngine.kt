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

// Tính điểm Gamification hằng ngày
object PointCalculator {
    fun computePoints(totalMinutes: Int, goalMinutes: Int): Int {
        if (goalMinutes <= 0) return 0
        return if (totalMinutes <= goalMinutes) {
            10 + (goalMinutes - totalMinutes) / 10
        } else {
            0
        }
    }
}

// Mô hình suy luận gợi ý chạy ngoại tuyến trên thiết bị
object EdgeDecisionTreeModel {
    const val MODEL_VERSION = "dt-v1.0"
    const val MIN_DAYS_THRESHOLD = 3

    fun generateSuggestion(
        logsLast7Days: List<UsageLogEntity>,
        scoresLast7Days: List<DailyScoreEntity>
    ): String {
        val distinctDays = logsLast7Days.map { it.date }.distinct().size
        if (distinctDays < MIN_DAYS_THRESHOLD) {
            return "Chưa đủ dữ liệu (cần tối thiểu 3 ngày sử dụng thực tế để hệ thống phân tích)."
        }

        val totalMinutes = logsLast7Days.sumOf { it.minutes }.coerceAtLeast(1)
        val lateNightMinutes = logsLast7Days.filter { it.timeSlot == "khuya" }.sumOf { it.minutes }
        val socialVideoMinutes = logsLast7Days
            .filter {
                val pkg = it.packageName.lowercase()
                pkg.contains("facebook") || pkg.contains("tiktok") || pkg.contains("trill") ||
                        pkg.contains("musically") || pkg.contains("aweme") || pkg.contains("instagram") ||
                        pkg.contains("youtube") || pkg.contains("threads") || pkg.contains("social") || pkg.contains("video")
            }
            .sumOf { it.minutes }

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        var weekendMins = 0
        var weekendDays = 0
        var weekdayMins = 0
        var weekdayDays = 0

        scoresLast7Days.forEach { score ->
            val parsed = runCatching { sdf.parse(score.date) }.getOrNull()
            if (parsed != null) {
                val cal = Calendar.getInstance().apply { time = parsed }
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                    weekendMins += score.totalMinutes
                    weekendDays++
                } else {
                    weekdayMins += score.totalMinutes
                    weekdayDays++
                }
            }
        }
        val avgWeekend = if (weekendDays > 0) weekendMins.toDouble() / weekendDays else 0.0
        val avgWeekday = if (weekdayDays > 0) weekdayMins.toDouble() / weekdayDays else 0.0

        val consecutiveOverGoal = scoresLast7Days
            .sortedByDescending { it.date }
            .take(3)
            .count { it.points == 0 }

        return when {
            lateNightMinutes.toDouble() / totalMinutes > 0.20 ->
                "Bạn hay dùng máy sau 23h. Thử đặt chế độ nghỉ từ 22h30 nhé."
            socialVideoMinutes.toDouble() / totalMinutes > 0.50 ->
                "Hơn nửa thời gian là mạng xã hội và video ngắn. Thử giới hạn 30 phút mỗi ứng dụng."
            avgWeekday > 0 && avgWeekend > avgWeekday * 1.30 ->
                "Cuối tuần bạn dùng máy nhiều hơn hẳn. Lên kế hoạch hoạt động ngoài trời?"
            consecutiveOverGoal >= 3 ->
                "Ba ngày liền vượt mục tiêu — hạ mục tiêu xuống mức vừa sức hơn?"
            else ->
                "Bạn đang giữ thói quen tốt. Tiếp tục nhé!"
        }
    }
}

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

    private fun resolveTimeSlot(timestampMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        return when (cal.get(Calendar.HOUR_OF_DAY)) {
            in 6..11 -> "sang"
            in 12..17 -> "chieu"
            in 18..22 -> "toi"
            else -> "khuya"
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

        val usageEvents = usageStatsManager.queryEvents(startCal.timeInMillis, endTime)
            ?: return emptyList()

        val activeStartMap = mutableMapOf<String, Long>()
        val durationMsMap = mutableMapOf<Triple<String, String, String>, Long>()
        val event = UsageEvents.Event()

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg == context.packageName || pkg in ignoredSystemPackages) continue

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!activeStartMap.containsKey(pkg)) {
                        activeStartMap[pkg] = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val startTs = activeStartMap.remove(pkg)
                    if (startTs != null && event.timeStamp > startTs) {
                        val delta = event.timeStamp - startTs
                        val dateStr = formatDate(Date(startTs))
                        val slot = resolveTimeSlot(startTs)
                        val key = Triple(dateStr, pkg, slot)
                        durationMsMap[key] = (durationMsMap[key] ?: 0L) + delta
                    }
                }
            }
        }

        for ((pkg, startTs) in activeStartMap) {
            val delta = endTime - startTs
            if (delta in 1_000L..(4 * 3600_000L)) {
                val dateStr = formatDate(Date(startTs))
                val slot = resolveTimeSlot(startTs)
                val key = Triple(dateStr, pkg, slot)
                durationMsMap[key] = (durationMsMap[key] ?: 0L) + delta
            }
        }

        return durationMsMap
            .filter { (_, totalMillis) -> totalMillis >= 30_000L }
            .map { (key, totalMillis) ->
                val (dateStr, pkg, slot) = key
                val roundedMinutes = ((totalMillis + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
                UsageLogEntity(
                    date = dateStr,
                    packageName = pkg,
                    appName = resolveAppName(pm, pkg),
                    timeSlot = slot,
                    minutes = roundedMinutes
                )
            }
    }
}