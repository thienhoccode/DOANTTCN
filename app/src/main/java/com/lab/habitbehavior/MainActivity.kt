package com.lab.habitbehavior

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dbHelper = LocalBehaviorDbHelper(this)
        val goalPrefs = GoalPreferences(this)

        // FR-03: chỉ áp dụng mục tiêu chờ khi mở mới, không áp dụng khi xoay màn hình
        if (savedInstanceState == null) goalPrefs.applyPendingGoalOnStartup()

        setContent {
            MaterialTheme {
                HabitBehaviorApp(dbHelper = dbHelper, goalPrefs = goalPrefs)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitBehaviorApp(dbHelper: LocalBehaviorDbHelper, goalPrefs: GoalPreferences) {
    val context = LocalContext.current
    val todayStr = remember { AndroidUsageHelper.getTodayString() }

    var hasPermission by remember { mutableStateOf(AndroidUsageHelper.hasUsagePermission(context)) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPeriod by remember { mutableIntStateOf(0) } // 0: Ngày, 1: Tuần, 2: Tháng, 3: Năm
    var showDeleteDialog by remember { mutableStateOf(false) }
    var lastSyncTime by remember { mutableStateOf(AndroidUsageHelper.getCurrentTimeFormatted()) }

    var activeGoal by remember { mutableIntStateOf(goalPrefs.getActiveGoal()) }
    var pendingGoal by remember { mutableStateOf(goalPrefs.getPendingGoal()) }

    var todayLogs by remember { mutableStateOf(dbHelper.getLogsByDate(todayStr)) }
    var todayScore by remember { mutableStateOf(dbHelper.getScoreByDate(todayStr)) }
    var todaySuggestion by remember { mutableStateOf(dbHelper.getSuggestionByDate(todayStr)) }
    var storedDaysCount by remember { mutableIntStateOf(dbHelper.getTotalStoredDaysCount()) }

    val meta = remember { AppMeta(context) }
    var sampleMode by remember { mutableStateOf(meta.sampleMode) }

    fun syncAndRefreshData() {
        hasPermission = AndroidUsageHelper.hasUsagePermission(context)
        if (hasPermission && !meta.sampleMode) {
            val realLogs = AndroidUsageHelper.readRecentRealUsage(context, daysBack = 7)
            if (realLogs.isNotEmpty()) {
                dbHelper.insertLogs(realLogs)
            }
        }
        if (hasPermission || meta.sampleMode) {
            recalculateAllScoresAndSuggestion(dbHelper, activeGoal, todayStr)
        }
        todayLogs = dbHelper.getLogsByDate(todayStr)
        todayScore = dbHelper.getScoreByDate(todayStr)
        todaySuggestion = dbHelper.getSuggestionByDate(todayStr)
        storedDaysCount = dbHelper.getTotalStoredDaysCount()
        lastSyncTime = AndroidUsageHelper.getCurrentTimeFormatted()
    }

    // NFR-03: nạp dữ liệu mẫu (chỉ bản debug), dời ngày để ngày cuối là hôm nay
    fun loadSample(file: String) {
        val rows = SampleData.parse(context.assets.open(file).bufferedReader().use { it.readText() })
        val dates = rows.map { it.date }.distinct().sorted()
        val shifted = dates.mapIndexed { i, d -> d to AndroidUsageHelper.getDateDaysAgo(dates.size - 1 - i) }.toMap()
        dbHelper.clearAllTables()
        meta.sampleMode = true
        sampleMode = true
        dbHelper.insertLogs(rows.map { it.copy(date = shifted.getValue(it.date)) })
        syncAndRefreshData()
    }

    DisposableEffect(context) {
        val lifecycleOwner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncAndRefreshData()
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        syncAndRefreshData()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Theo dõi Thói quen Số", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Tự động đồng bộ lúc $lastSyncTime",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.DarkGray
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFE8F4F8))
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0; syncAndRefreshData() },
                    icon = { Text("📊") },
                    label = { Text("Thống kê") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("🎯") },
                    label = { Text("Mục tiêu") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2; syncAndRefreshData() },
                    icon = { Text("💡") },
                    label = { Text("Gợi ý") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3; storedDaysCount = dbHelper.getTotalStoredDaysCount() },
                    icon = { Text("ℹ️") },
                    label = { Text("Giới thiệu") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            if (!hasPermission) {
                PermissionCard(
                    onGrantClick = { AndroidUsageHelper.openUsageAccessSettings(context) }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (sampleMode) {
                Text("ĐANG XEM DỮ LIỆU MẪU (giả lập) - bấm Xóa dữ liệu để thoát", color = Color(0xFFD97706))
                Spacer(modifier = Modifier.height(8.dp))
            }

            when (selectedTab) {
                0 -> StatisticsScreen(
                    hasPermission = hasPermission,
                    selectedPeriod = selectedPeriod,
                    onSelectPeriod = { selectedPeriod = it },
                    todayLogs = todayLogs,
                    todayScore = todayScore,
                    activeGoal = activeGoal,
                    dbHelper = dbHelper
                )
                1 -> GoalScreen(
                    activeGoal = activeGoal,
                    pendingGoal = pendingGoal,
                    onSaveGoal = { newGoal ->
                        goalPrefs.savePendingGoal(newGoal)
                        pendingGoal = newGoal
                    }
                )
                2 -> SuggestionScreen(suggestion = todaySuggestion)
                3 -> AboutScreen(
                    storedDaysCount = storedDaysCount,
                    onRequestDelete = { showDeleteDialog = true },
                    onLoadSample = { loadSample(it) }
                )
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("Xác nhận xóa dữ liệu") },
                text = {
                    Text("Toàn bộ lịch sử sử dụng theo ngày/tuần/tháng/năm, điểm thưởng và mục tiêu lưu trong cơ sở dữ liệu trên thiết bị sẽ bị xóa vĩnh viễn.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            dbHelper.clearAllTables()
                            goalPrefs.clearAll()
                            meta.clearedAt = System.currentTimeMillis()
                            meta.sampleMode = false
                            sampleMode = false
                            activeGoal = GoalPreferences.DEFAULT_GOAL
                            pendingGoal = null
                            todayLogs = emptyList()
                            todayScore = null
                            todaySuggestion = null
                            storedDaysCount = 0
                            showDeleteDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC0392B))
                    ) { Text("Xóa toàn bộ") }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) { Text("Hủy") }
                }
            )
        }
    }
}

fun recalculateAllScoresAndSuggestion(dbHelper: LocalBehaviorDbHelper, goal: Int, todayStr: String) {
    val allLogs = dbHelper.getAllLogs()
    if (allLogs.isEmpty()) return

    val oldGoals = dbHelper.getGoalsByDate()
    val scoresList = allLogs.groupBy { it.date }.map { (date, logs) ->
        val total = logs.sumOf { it.minutes }
        // Ngày cũ giữ mục tiêu đã áp dụng lúc đó; chỉ hôm nay dùng mục tiêu hiện hành
        val g = if (date == todayStr) goal else oldGoals[date] ?: goal
        val reason = if (total <= g) "Đạt mục tiêu" else "Vượt mục tiêu"
        DailyScoreEntity(date, total, PointCalculator.computePoints(total, g), reason, g)
            .also { dbHelper.insertScore(it) }
    }

    val recent7Logs = allLogs.filter { it.date >= AndroidUsageHelper.getDateDaysAgo(6) }
    val recent7Scores = scoresList.filter { it.date >= AndroidUsageHelper.getDateDaysAgo(6) }
    val suggestionText = EdgeDecisionTreeModel.generateSuggestion(recent7Logs, recent7Scores)

    dbHelper.insertSuggestion(
        DailySuggestionEntity(
            date = todayStr,
            content = suggestionText,
            modelVersion = EdgeDecisionTreeModel.MODEL_VERSION
        )
    )
}

@Composable
fun PermissionCard(onGrantClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFDEEEB)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Cần cấp quyền truy cập dữ liệu sử dụng",
                fontWeight = FontWeight.Bold,
                color = Color(0xFFC0392B)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Ứng dụng chỉ đọc thời lượng mở ứng dụng trên thiết bị này để thống kê và đưa ra gợi ý. Dữ liệu không bao giờ gửi ra ngoài."
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(onClick = onGrantClick) {
                Text("Mở Cài đặt cấp quyền")
            }
        }
    }
}

@Composable
fun StatisticsScreen(
    hasPermission: Boolean,
    selectedPeriod: Int,
    onSelectPeriod: (Int) -> Unit,
    todayLogs: List<UsageLogEntity>,
    todayScore: DailyScoreEntity?,
    activeGoal: Int,
    dbHelper: LocalBehaviorDbHelper
) {
    val periodOptions = listOf(
        "Ngày (Hôm nay)",
        "Tuần (7 ngày qua)",
        "Tháng (30 ngày qua)",
        "Năm (365 ngày qua)"
    )
    var dropdownExpanded by remember { mutableStateOf(false) }

    Column {
        // Drop-down list chọn chu kỳ: Ngày / Tuần / Tháng / Năm
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Chu kỳ xem:", fontWeight = FontWeight.SemiBold)
            Box {
                OutlinedButton(onClick = { dropdownExpanded = true }) {
                    Text("${periodOptions[selectedPeriod]}  ▼")
                }
                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    periodOptions.forEachIndexed { index, label ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (selectedPeriod == index) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelectPeriod(index)
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!hasPermission && todayLogs.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Trạng thái: Chưa cấp quyền thống kê sử dụng.",
                    modifier = Modifier.padding(16.dp),
                    color = Color.Gray
                )
            }
            return
        }

        if (selectedPeriod == 0) {
            val totalMinutes = todayLogs.sumOf { it.minutes }
            val points = todayScore?.points
                ?: if (todayLogs.isNotEmpty()) PointCalculator.computePoints(totalMinutes, activeGoal) else 0
            val progress = (totalMinutes.toFloat() / activeGoal.coerceAtLeast(1)).coerceIn(0f, 1f)

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF7ED)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Thời lượng hôm nay: $totalMinutes / $activeGoal phút", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Điểm thưởng hôm nay: $points điểm",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2B5B84)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("Chi tiết theo ứng dụng hôm nay:", fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))

            if (todayLogs.isEmpty()) {
                Text("Chưa ghi nhận ứng dụng nào sử dụng trên 1 phút hôm nay.", color = Color.Gray)
            } else {
                LazyColumn {
                    items(todayLogs) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${item.appName} (${translateSlot(item.timeSlot)})")
                            Text("${item.minutes} phút", fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider()
                    }
                }
            }
        } else {
            val (title, fromDate) = when (selectedPeriod) {
                1 -> "Đánh giá 7 ngày qua (Tuần)" to AndroidUsageHelper.getDateDaysAgo(6)
                2 -> "Đánh giá 30 ngày qua (Tháng)" to AndroidUsageHelper.getDateDaysAgo(29)
                else -> "Đánh giá 365 ngày qua (Năm)" to AndroidUsageHelper.getDateDaysAgo(364)
            }
            val report = remember(selectedPeriod, todayLogs) {
                dbHelper.getPeriodReport(title, fromDate)
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEBF3FA)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(report.periodTitle, fontWeight = FontWeight.Bold, color = Color(0xFF1A2B3C))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("• Tổng thời gian sử dụng: ${formatMinutesToHours(report.totalMinutes)}")
                            Text("• Trung bình mỗi ngày: ${report.avgMinutesPerDay} phút/ngày")
                            Text("• Số ngày đạt mục tiêu: ${report.achievedDays} / ${report.activeDays} ngày")
                            Text(
                                "• Tổng điểm tích lũy: ${report.totalPoints} điểm",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF3B7A57)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Đánh giá chung: ${report.evaluationLabel}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item {
                    Text("Ứng dụng sử dụng nhiều nhất trong kỳ:", fontWeight = FontWeight.SemiBold)
                }

                if (report.topApps.isEmpty()) {
                    item { Text("Chưa có dữ liệu lưu trong kỳ này.", color = Color.Gray) }
                } else {
                    items(report.topApps.take(5)) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(app.appName)
                            Text(formatMinutesToHours(app.totalMinutes), fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider()
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Lịch sử từng ngày đã lưu trong cơ sở dữ liệu:", fontWeight = FontWeight.SemiBold)
                }

                items(report.dailyHistory) { day ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${day.date} (${day.reason})")
                        Text("${day.totalMinutes}p · ${day.points}đ", fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
fun GoalScreen(
    activeGoal: Int,
    pendingGoal: Int?,
    onSaveGoal: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(activeGoal.toString()) }
    var message by remember { mutableStateOf("") }

    Column {
        Text("Thiết lập mục tiêu hằng ngày", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Mục tiêu đang áp dụng hôm nay: $activeGoal phút/ngày")
        if (pendingGoal != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Mục tiêu mới đang chờ áp dụng từ lần mở tiếp theo: $pendingGoal phút/ngày",
                color = Color(0xFFD97706),
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Nhập số phút mục tiêu mới") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(onClick = {
            val value = inputText.toIntOrNull() ?: 0
            if (value > 0) {
                onSaveGoal(value)
                message = "Đã lưu mục tiêu $value phút. Giá trị này sẽ tự động có hiệu lực từ lần mở ứng dụng tiếp theo."
            } else {
                message = "Vui lòng nhập số phút lớn hơn 0."
            }
        }) {
            Text("Lưu mục tiêu")
        }
        if (message.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(message, color = Color(0xFF3B7A57))
        }
    }
}

@Composable
fun SuggestionScreen(suggestion: DailySuggestionEntity?) {
    Column {
        Text("Gợi ý điều chỉnh thói quen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8E7)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Phân tích hành vi trên thiết bị:", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = suggestion?.content ?: EdgeDecisionTreeModel.NOT_ENOUGH,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Toàn bộ quá trình phân tích diễn ra ngoại tuyến ngay trên điện thoại.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
fun AboutScreen(
    storedDaysCount: Int,
    onRequestDelete: () -> Unit,
    onLoadSample: (String) -> Unit
) {
    val debuggable = LocalContext.current.applicationInfo.flags and
        android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("Thông tin ứng dụng", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Ứng dụng điều chỉnh hành vi dùng thiết bị di động bằng gamification và học máy tại biên",
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Lưu trữ cục bộ: Toàn bộ lịch sử ngày/tuần/tháng/năm được lưu trong cơ sở dữ liệu SQLite (habit_behavior_local.db) ngay trên máy, không gửi lên đám mây."
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Số ngày dữ liệu đang lưu trữ: $storedDaysCount ngày",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2B5B84)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text("Quản lý dữ liệu cá nhân", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onRequestDelete,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC0392B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Xóa toàn bộ dữ liệu trên thiết bị")
        }
        if (debuggable) {
            OutlinedButton(onClick = { onLoadSample("su_dung_14_ngay.csv") }) { Text("Nạp dữ liệu mẫu 14 ngày") }
            OutlinedButton(onClick = { onLoadSample("su_dung_2_ngay_chua_du.csv") }) { Text("Nạp mẫu 2 ngày (chưa đủ)") }
        }
    }
}

fun translateSlot(slot: String): String = when (slot) {
    "sang" -> "Buổi sáng"
    "chieu" -> "Buổi chiều"
    "toi" -> "Buổi tối"
    else -> "Đêm khuya"
}

fun formatMinutesToHours(totalMinutes: Int): String {
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) "${hours}g ${mins}p ($totalMinutes phút)" else "$totalMinutes phút"
}
