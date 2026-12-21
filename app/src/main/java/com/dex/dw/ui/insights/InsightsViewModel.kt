package com.dex.dw.ui.insights

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dex.dw.data.local.DexDatabase
import com.dex.dw.data.local.entity.InterventionLogEntity
import com.dex.dw.data.repository.UsageRepository
import com.dex.dw.data.system.InstalledAppsProvider
import com.dex.dw.data.system.PermissionInspector
import com.dex.dw.domain.analytics.AnalyticsSnapshot
import com.dex.dw.domain.analytics.DataExporter
import com.dex.dw.domain.analytics.InsightsAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class InsightsRange(val label: String, val days: Int) {
    WEEK("7 Days", 7),
    MONTH("30 Days", 30)
}

data class TopAppDistributionUi(
    val packageName: String,
    val appName: String,
    val totalMillis: Long,
    val launchCount: Int,
    val shareFraction: Float
)

data class MonthCalendarUi(
    val monthLabel: String = "",
    val year: Int = 0,
    val month: Int = 0,
    val daysInMonth: Int = 0,
    /** 0 = Sunday. */
    val firstWeekday: Int = 0,
    val minutesByDay: Map<Int, Long> = emptyMap(),
    val goalByDay: Map<Int, Int> = emptyMap(),
    val completedFocusSessions: Int = 0
)

data class InsightsUiState(
    val hasUsagePermission: Boolean = false,
    val selectedRange: InsightsRange = InsightsRange.WEEK,
    val snapshot: AnalyticsSnapshot? = null,
    val topApps: List<TopAppDistributionUi> = emptyList(),
    val recentInterventions: List<InterventionLogEntity> = emptyList(),
    val exportMessage: String? = null
)

class InsightsViewModel(
    private val usageRepository: UsageRepository,
    private val database: DexDatabase,
    private val installedAppsProvider: InstalledAppsProvider,
    private val permissionInspector: PermissionInspector
) : ViewModel() {

    private val selectedRange = MutableStateFlow(InsightsRange.WEEK)
    private val exportMessage = MutableStateFlow<String?>(null)
    private val snapshot = MutableStateFlow<AnalyticsSnapshot?>(null)
    private val topApps = MutableStateFlow<List<TopAppDistributionUi>>(emptyList())

    val uiState: StateFlow<InsightsUiState> = combine(
        selectedRange,
        snapshot,
        topApps,
        database.interventionDao().observeRecent(10),
        exportMessage
    ) { range, snap, apps, interventions, msg ->
        InsightsUiState(
            hasUsagePermission = permissionInspector.hasUsageAccess(),
            selectedRange = range,
            snapshot = snap,
            topApps = apps,
            recentInterventions = interventions,
            exportMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    private val calendarState = MutableStateFlow(MonthCalendarUi())
    val calendar: StateFlow<MonthCalendarUi> = calendarState

    init {
        loadAnalytics(InsightsRange.WEEK)
        loadCalendar()
    }

    /** Loads the current month's per-day usage for the Usage Calendar. */
    fun loadCalendar() {
        viewModelScope.launch {
            usageRepository.syncRecentDays(daysBack = 7)
            val ui = withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                val start = today.withDayOfMonth(1)
                val end = start.plusMonths(1).minusDays(1)
                val stats = database.usageDao().getStatsRange(start.toString(), end.toString())
                val sessions = database.focusDao().getAllSessions().count {
                    it.status == "COMPLETED" && it.dateKey >= start.toString() && it.dateKey <= end.toString()
                }
                val minutes = HashMap<Int, Long>()
                val goals = HashMap<Int, Int>()
                stats.forEach { row ->
                    val day = row.dateKey.takeLast(2).toIntOrNull() ?: return@forEach
                    minutes[day] = row.totalForegroundMillis / 60_000L
                    goals[day] = row.dailyGoalMinutes
                }
                val monthName = start.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                MonthCalendarUi(
                    monthLabel = "$monthName, ${start.year}",
                    year = start.year,
                    month = start.monthValue,
                    daysInMonth = start.lengthOfMonth(),
                    firstWeekday = start.dayOfWeek.value % 7,
                    minutesByDay = minutes,
                    goalByDay = goals,
                    completedFocusSessions = sessions
                )
            }
            calendarState.value = ui
        }
    }

    fun selectRange(range: InsightsRange) {
        selectedRange.value = range
        loadAnalytics(range)
    }

    fun clearMessage() {
        exportMessage.value = null
    }

    fun loadAnalytics(range: InsightsRange = selectedRange.value) {
        viewModelScope.launch {
            usageRepository.syncRecentDays(daysBack = range.days.coerceAtMost(7))
            val computed = withContext(Dispatchers.IO) {
                val today = LocalDate.now()
                val currentStart = today.minusDays((range.days - 1).toLong())
                val prevEnd = currentStart.minusDays(1)
                val prevStart = prevEnd.minusDays((range.days - 1).toLong())

                val currentDays = database.usageDao().getStatsRange(currentStart.toString(), today.toString())
                val prevDays = database.usageDao().getStatsRange(prevStart.toString(), prevEnd.toString())
                val appRows = database.usageDao().getAppUsageRange(currentStart.toString(), today.toString())
                val focusSessions = database.focusDao().getAllSessions()
                    .filter { it.dateKey >= currentStart.toString() && it.dateKey <= today.toString() }
                val interventions = database.interventionDao().getAll()
                    .filter { it.dateKey >= currentStart.toString() && it.dateKey <= today.toString() }

                val pkgNames = appRows.map { it.packageName }.toSet()
                val labels = pkgNames.associateWith { installedAppsProvider.getAppName(it) }

                val totalMs = appRows.sumOf { it.foregroundMillis }
                val distribution = if (totalMs <= 0L) {
                    emptyList()
                } else {
                    appRows.groupBy { it.packageName }
                        .map { (pkg, rows) ->
                            val sum = rows.sumOf { it.foregroundMillis }
                            val launches = rows.sumOf { it.launchCount }
                            TopAppDistributionUi(
                                packageName = pkg,
                                appName = labels[pkg] ?: pkg,
                                totalMillis = sum,
                                launchCount = launches,
                                shareFraction = (sum.toDouble() / totalMs.toDouble()).toFloat().coerceIn(0f, 1f)
                            )
                        }
                        .sortedByDescending { it.totalMillis }
                        .take(8)
                }

                val snap = InsightsAnalyzer.analyze(
                    recentDays = currentDays,
                    previousPeriodDays = prevDays,
                    appUsageInRange = appRows,
                    focusSessionsInRange = focusSessions,
                    interventionsInRange = interventions,
                    appLabels = labels
                )
                snap to distribution
            }
            snapshot.value = computed.first
            topApps.value = computed.second
        }
    }

    fun exportCsvToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val daily = database.usageDao().getAllDeviceStats()
                    val apps = database.usageDao().getAllAppUsage()
                    val csv = DataExporter.toCsv(daily, apps)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open destination file")
                }
            }
            exportMessage.value = if (result.isSuccess) {
                "CSV report exported successfully."
            } else {
                "CSV export failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
            }
        }
    }

    fun exportJsonToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val daily = database.usageDao().getAllDeviceStats()
                    val apps = database.usageDao().getAllAppUsage()
                    val focus = database.focusDao().getAllSessions()
                    val challenges = database.challengeDao().getAll()
                    val json = DataExporter.toJson(
                        exportedAtMillis = System.currentTimeMillis(),
                        dailyStats = daily,
                        appUsage = apps,
                        focusSessions = focus,
                        challenges = challenges
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open destination file")
                }
            }
            exportMessage.value = if (result.isSuccess) {
                "JSON report exported successfully."
            } else {
                "JSON export failed: ${result.exceptionOrNull()?.message ?: "Unknown error"}"
            }
        }
    }
}
