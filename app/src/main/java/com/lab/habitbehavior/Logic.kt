package com.lab.habitbehavior

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Logic thuần Kotlin (không phụ thuộc Android) để kiểm thử đơn vị

data class UsageLogEntity(
    val date: String, val packageName: String, val appName: String,
    val timeSlot: String, val minutes: Int
)

data class DailyScoreEntity(
    val date: String, val totalMinutes: Int, val points: Int,
    val reason: String, val goalMinutes: Int = 220
)

object PointCalculator {
    fun computePoints(totalMinutes: Int, goalMinutes: Int): Int = when {
        goalMinutes <= 0 -> 0
        totalMinutes <= goalMinutes -> 10 + (goalMinutes - totalMinutes) / 10
        else -> 0
    }
}

data class RawEvent(val pkg: String, val resumed: Boolean, val time: Long)

object UsageAggregator {
    fun dateOf(time: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(time))

    fun slotOf(time: Long): String =
        when (Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.HOUR_OF_DAY)) {
            in 6..11 -> "sang"
            in 12..17 -> "chieu"
            in 18..22 -> "toi"
            else -> "khuya"
        }

    /** Ghép cặp resume/pause, cộng dồn theo (ngày, gói, khung giờ), bỏ mục dưới 30 giây. */
    fun aggregate(events: List<RawEvent>, endTime: Long): List<UsageLogEntity> {
        val open = mutableMapOf<String, Long>()
        val total = mutableMapOf<Triple<String, String, String>, Long>()
        fun add(pkg: String, start: Long, ms: Long) {
            val key = Triple(dateOf(start), pkg, slotOf(start))
            total[key] = (total[key] ?: 0L) + ms
        }
        for (e in events) {
            if (e.resumed) {
                if (e.pkg !in open) open[e.pkg] = e.time
            } else {
                val start = open.remove(e.pkg) ?: continue
                if (e.time > start) add(e.pkg, start, e.time - start)
            }
        }
        for ((pkg, start) in open) {
            val ms = endTime - start
            if (ms in 1_000L..(4 * 3_600_000L)) add(pkg, start, ms)
        }
        return total.filter { it.value >= 30_000L }.map { (k, ms) ->
            UsageLogEntity(k.first, k.second, k.second, k.third,
                ((ms + 30_000L) / 60_000L).toInt().coerceAtLeast(1))
        }
    }
}

object SampleData {
    fun parse(csv: String): List<UsageLogEntity> =
        csv.removePrefix("\uFEFF").lineSequence().drop(1).filter { it.isNotBlank() }.map {
            val c = it.trim().split(",")
            UsageLogEntity(c[0], c[1], c[2], c[3], c[4].toInt())
        }.toList()
}

object EdgeDecisionTreeModel {
    const val MODEL_VERSION = "dt-v2.0"
    const val MIN_DAYS_THRESHOLD = 3
    const val NOT_ENOUGH = "Chưa đủ dữ liệu (cần tối thiểu 3 ngày có dữ liệu)."
    val SENTENCES = listOf(
        "Bạn đang giữ thói quen tốt. Tiếp tục nhé!",
        "Bạn hay dùng máy sau 23h. Thử đặt chế độ nghỉ từ 22h30 nhé.",
        "Hơn nửa thời gian là mạng xã hội và video ngắn. Thử giới hạn 30 phút mỗi ứng dụng.",
        "Cuối tuần bạn dùng máy nhiều hơn hẳn. Lên kế hoạch hoạt động ngoài trời?",
        "Ba ngày liền vượt mục tiêu — hạ mục tiêu xuống mức vừa sức hơn?"
    )
    private val SOCIAL = listOf("facebook", "tiktok", "trill", "musically", "aweme",
        "instagram", "youtube", "threads", "social", "video")

    fun generateSuggestion(logs: List<UsageLogEntity>, scores: List<DailyScoreEntity>): String {
        if (logs.map { it.date }.distinct().size < MIN_DAYS_THRESHOLD) return NOT_ENOUGH
        val total = logs.sumOf { it.minutes }.coerceAtLeast(1).toDouble()
        val late = logs.filter { it.timeSlot == "khuya" }.sumOf { it.minutes } / total
        val social = logs.filter { l -> SOCIAL.any { it in l.packageName.lowercase() } }
            .sumOf { it.minutes } / total
        val (weekend, weekday) = scores.partition { isWeekend(it.date) }
        val weekdayAvg = if (weekday.isEmpty()) 0.0 else weekday.map { it.totalMinutes }.average()
        val ratio = if (weekend.isEmpty() || weekdayAvg == 0.0) 0.0
            else weekend.map { it.totalMinutes }.average() / weekdayAvg
        val streak = scores.sortedByDescending { it.date }.takeWhile { it.points == 0 }.size
        return SENTENCES[GeneratedTree.predict(late, social, ratio, streak.toDouble())]
    }

    private fun isWeekend(date: String): Boolean {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: return false
        val day = Calendar.getInstance().apply { time = parsed }.get(Calendar.DAY_OF_WEEK)
        return day == Calendar.SATURDAY || day == Calendar.SUNDAY
    }
}
