package com.lab.habitbehavior

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

// Các thực thể dữ liệu lưu trong SQLite cục bộ
data class UsageLogEntity(
    val date: String,           // Định dạng YYYY-MM-DD
    val packageName: String,    // Mã gói ứng dụng
    val appName: String,        // Tên hiển thị
    val timeSlot: String,       // sang, chieu, toi, khuya
    val minutes: Int
)

data class DailyScoreEntity(
    val date: String,
    val totalMinutes: Int,
    val points: Int,
    val reason: String
)

data class DailySuggestionEntity(
    val date: String,
    val content: String,
    val modelVersion: String
)

// Mô hình tổng hợp thống kê cho Tuần / Tháng / Năm
data class AppSummaryItem(
    val packageName: String,
    val appName: String,
    val totalMinutes: Int
)

data class PeriodReport(
    val periodTitle: String,
    val totalMinutes: Int,
    val activeDays: Int,
    val avgMinutesPerDay: Int,
    val totalPoints: Int,
    val achievedDays: Int,
    val evaluationLabel: String,
    val dailyHistory: List<DailyScoreEntity>,
    val topApps: List<AppSummaryItem>
)

// Cơ sở dữ liệu SQLite cục bộ: habit_behavior_local.db
class LocalBehaviorDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "habit_behavior_local.db"
        const val DB_VERSION = 1
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE usage_logs (
                date TEXT NOT NULL,
                packageName TEXT NOT NULL,
                appName TEXT NOT NULL,
                timeSlot TEXT NOT NULL,
                minutes INTEGER NOT NULL,
                PRIMARY KEY (date, packageName, timeSlot)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE daily_scores (
                date TEXT PRIMARY KEY,
                totalMinutes INTEGER NOT NULL,
                points INTEGER NOT NULL,
                reason TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE daily_suggestions (
                date TEXT PRIMARY KEY,
                content TEXT NOT NULL,
                modelVersion TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS usage_logs")
        db.execSQL("DROP TABLE IF EXISTS daily_scores")
        db.execSQL("DROP TABLE IF EXISTS daily_suggestions")
        onCreate(db)
    }

    fun insertLogs(logs: List<UsageLogEntity>) {
        if (logs.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (item in logs) {
                val cv = ContentValues().apply {
                    put("date", item.date)
                    put("packageName", item.packageName)
                    put("appName", item.appName)
                    put("timeSlot", item.timeSlot)
                    put("minutes", item.minutes)
                }
                db.insertWithOnConflict("usage_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getLogsByDate(date: String): List<UsageLogEntity> {
        val list = mutableListOf<UsageLogEntity>()
        val cursor = readableDatabase.rawQuery(
            "SELECT date, packageName, appName, timeSlot, minutes FROM usage_logs WHERE date = ? ORDER BY minutes DESC",
            arrayOf(date)
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    UsageLogEntity(
                        date = it.getString(0),
                        packageName = it.getString(1),
                        appName = it.getString(2),
                        timeSlot = it.getString(3),
                        minutes = it.getInt(4)
                    )
                )
            }
        }
        return list
    }

    fun getAllLogs(): List<UsageLogEntity> {
        val list = mutableListOf<UsageLogEntity>()
        val cursor = readableDatabase.rawQuery(
            "SELECT date, packageName, appName, timeSlot, minutes FROM usage_logs ORDER BY date DESC",
            null
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    UsageLogEntity(
                        date = it.getString(0),
                        packageName = it.getString(1),
                        appName = it.getString(2),
                        timeSlot = it.getString(3),
                        minutes = it.getInt(4)
                    )
                )
            }
        }
        return list
    }

    fun insertScore(score: DailyScoreEntity) {
        val cv = ContentValues().apply {
            put("date", score.date)
            put("totalMinutes", score.totalMinutes)
            put("points", score.points)
            put("reason", score.reason)
        }
        writableDatabase.insertWithOnConflict("daily_scores", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getScoreByDate(date: String): DailyScoreEntity? {
        val cursor = readableDatabase.rawQuery(
            "SELECT date, totalMinutes, points, reason FROM daily_scores WHERE date = ?",
            arrayOf(date)
        )
        cursor.use {
            if (it.moveToFirst()) {
                return DailyScoreEntity(
                    date = it.getString(0),
                    totalMinutes = it.getInt(1),
                    points = it.getInt(2),
                    reason = it.getString(3)
                )
            }
        }
        return null
    }

    fun insertSuggestion(suggestion: DailySuggestionEntity) {
        val cv = ContentValues().apply {
            put("date", suggestion.date)
            put("content", suggestion.content)
            put("modelVersion", suggestion.modelVersion)
        }
        writableDatabase.insertWithOnConflict("daily_suggestions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getSuggestionByDate(date: String): DailySuggestionEntity? {
        val cursor = readableDatabase.rawQuery(
            "SELECT date, content, modelVersion FROM daily_suggestions WHERE date = ?",
            arrayOf(date)
        )
        cursor.use {
            if (it.moveToFirst()) {
                return DailySuggestionEntity(
                    date = it.getString(0),
                    content = it.getString(1),
                    modelVersion = it.getString(2)
                )
            }
        }
        return null
    }

    // Truy vấn báo cáo tổng hợp theo chu kỳ (Tuần / Tháng / Năm) từ SQLite
    fun getPeriodReport(periodTitle: String, fromDateInclusive: String): PeriodReport {
        val dailyList = mutableListOf<DailyScoreEntity>()
        val scoreCursor = readableDatabase.rawQuery(
            "SELECT date, totalMinutes, points, reason FROM daily_scores WHERE date >= ? ORDER BY date DESC",
            arrayOf(fromDateInclusive)
        )
        scoreCursor.use {
            while (it.moveToNext()) {
                dailyList.add(
                    DailyScoreEntity(
                        date = it.getString(0),
                        totalMinutes = it.getInt(1),
                        points = it.getInt(2),
                        reason = it.getString(3)
                    )
                )
            }
        }

        val topApps = mutableListOf<AppSummaryItem>()
        val appCursor = readableDatabase.rawQuery(
            """
            SELECT packageName, appName, SUM(minutes) as totalMins
            FROM usage_logs
            WHERE date >= ?
            GROUP BY packageName, appName
            ORDER BY totalMins DESC
            """.trimIndent(),
            arrayOf(fromDateInclusive)
        )
        appCursor.use {
            while (it.moveToNext()) {
                topApps.add(
                    AppSummaryItem(
                        packageName = it.getString(0),
                        appName = it.getString(1),
                        totalMinutes = it.getInt(2)
                    )
                )
            }
        }

        val totalMinutes = dailyList.sumOf { it.totalMinutes }
        val activeDays = dailyList.size
        val avgMinutes = if (activeDays > 0) totalMinutes / activeDays else 0
        val totalPoints = dailyList.sumOf { it.points }
        val achievedDays = dailyList.count { it.points > 0 }

        val evaluation = when {
            activeDays == 0 -> "Chưa có dữ liệu ghi nhận trong chu kỳ này"
            achievedDays.toDouble() / activeDays >= 0.8 -> "Rất tốt — Duy trì kỷ luật ổn định"
            achievedDays.toDouble() / activeDays >= 0.5 -> "Khá — Cần chú ý kiểm soát thêm vào cuối ngày"
            else -> "Vượt ngưỡng nhiều — Nên điều chỉnh lại thói quen dùng máy"
        }

        return PeriodReport(
            periodTitle = periodTitle,
            totalMinutes = totalMinutes,
            activeDays = activeDays,
            avgMinutesPerDay = avgMinutes,
            totalPoints = totalPoints,
            achievedDays = achievedDays,
            evaluationLabel = evaluation,
            dailyHistory = dailyList,
            topApps = topApps
        )
    }

    fun getTotalStoredDaysCount(): Int {
        val cursor = readableDatabase.rawQuery("SELECT COUNT(*) FROM daily_scores", null)
        cursor.use {
            if (it.moveToFirst()) return it.getInt(0)
        }
        return 0
    }

    fun clearAllTables() {
        val db = writableDatabase
        db.execSQL("DELETE FROM usage_logs")
        db.execSQL("DELETE FROM daily_scores")
        db.execSQL("DELETE FROM daily_suggestions")
    }
}

// Quản lý mục tiêu sử dụng hằng ngày (áp dụng cho lần mở ứng dụng tiếp theo)
class GoalPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("goal_prefs", Context.MODE_PRIVATE)

    companion object {
        const val KEY_ACTIVE = "active_goal_minutes"
        const val KEY_PENDING = "pending_goal_minutes"
        const val DEFAULT_GOAL = 220
    }

    fun getActiveGoal(): Int = prefs.getInt(KEY_ACTIVE, DEFAULT_GOAL)

    fun getPendingGoal(): Int? =
        if (prefs.contains(KEY_PENDING)) prefs.getInt(KEY_PENDING, DEFAULT_GOAL) else null

    fun savePendingGoal(minutes: Int) {
        prefs.edit().putInt(KEY_PENDING, minutes).apply()
    }

    fun applyPendingGoalOnStartup(): Int {
        if (prefs.contains(KEY_PENDING)) {
            val pending = prefs.getInt(KEY_PENDING, DEFAULT_GOAL)
            if (pending > 0) {
                prefs.edit()
                    .putInt(KEY_ACTIVE, pending)
                    .remove(KEY_PENDING)
                    .apply()
                return pending
            }
        }
        return getActiveGoal()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }
}