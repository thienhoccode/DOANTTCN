# Thiết kế (giao diện chung Thiện - Cung)
UsageStatsManager -> UsageAggregator -> SQLite usage_logs -> PointCalculator -> daily_scores
                                              \-> EdgeDecisionTreeModel -> daily_suggestions
- usage_logs(date yyyy-MM-dd, packageName, appName, timeSlot sang|chieu|toi|khuya, minutes); PK(date, packageName, timeSlot)
- daily_scores(date PK, totalMinutes, points, reason, goalMinutes)
- daily_suggestions(date PK, content, modelVersion)
## Khác với hướng dẫn
- SQLiteOpenHelper thay Room: 3 bảng, truy vấn đơn giản, không cần xử lý chú thích.
- SharedPreferences thay DataStore.
- Đồng bộ khi mở/quay lại ứng dụng, chưa dùng WorkManager (hạn chế).
