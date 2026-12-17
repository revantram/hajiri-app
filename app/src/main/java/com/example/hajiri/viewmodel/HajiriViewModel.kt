package com.example.hajiri.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hajiri.data.HajiriRepository
import com.example.hajiri.model.AdvanceRecord
import com.example.hajiri.model.AppThemeStyle
import com.example.hajiri.model.AttendanceRecord
import com.example.hajiri.model.AttendanceStatus
import com.example.hajiri.model.CategoryExpenseBreakdown
import com.example.hajiri.model.ExpenseCategory
import com.example.hajiri.model.ExpenseMonthSummary
import com.example.hajiri.model.ExpenseRecord
import com.example.hajiri.model.MonthlyStats
import com.example.hajiri.model.OvertimeRecord
import com.example.hajiri.model.PersonLedgerSummary
import com.example.hajiri.model.SiteMonthlyBreakdown
import com.example.hajiri.model.TransactionRecord
import com.example.hajiri.model.TransactionType
import com.example.hajiri.model.TransactionsOverview
import com.example.hajiri.model.UserProfile
import com.example.hajiri.model.UserSettings
import com.example.hajiri.model.WageMode
import com.example.hajiri.model.WorkSite
import android.content.Context
import com.example.hajiri.util.AppReleaseInfo
import com.example.hajiri.util.AppUpdateChecker
import com.example.hajiri.util.DailyReminderScheduler
import com.example.hajiri.util.DateUtils
import com.example.hajiri.util.ExpenseReportPdfData
import com.example.hajiri.util.MonthlySlipDailyRow
import com.example.hajiri.util.MonthlySlipData
import com.example.hajiri.util.UpdateCheckState
import com.example.hajiri.util.UpdateDownloadState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.cancellation.CancellationException

enum class HajiriTab(val label: String, val iconText: String) {
    HOME("होम", "🏠"),
    EXPENSE("खर्च", "💸"),
    TRANSACTIONS("लेनदेन", "🤝"),
    REPORTS("रिपोर्ट", "📊"),
    SETTINGS("सेटिंग्स", "⚙️")
}

data class MonthTrend(
    val monthKey: String,
    val labelShort: String,
    val workedDays: Float,
    val isSelected: Boolean
)

data class PreviousMonthBalanceItem(
    val monthKey: String,
    val monthTitle: String,
    val earnedAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double,
    val isReceived: Boolean,
    val siteBalances: List<com.example.hajiri.model.PreviousMonthSiteBalance> = emptyList()
)

enum class SyncStatus(val badgeText: String) {
    OFFLINE_SAVED("ऑफ़लाइन मोड (डेटा फोन में सेव है)"),
    SYNCING_PENDING("क्लाउड पर सिंक हो रहा है..."),
    SYNCED("क्लाउड सिंक हो गया ✓")
}

class HajiriViewModel(
    private val repository: HajiriRepository,
    private val currentUserId: String,
    isOnlineFlow: Flow<Boolean> = flowOf(true)
) : ViewModel() {

    private val _currentTab = MutableStateFlow(HajiriTab.HOME)
    val currentTab: StateFlow<HajiriTab> = _currentTab.asStateFlow()

    private val _showHistoryScreen = MutableStateFlow(false)
    val showHistoryScreen: StateFlow<Boolean> = _showHistoryScreen.asStateFlow()

    private val _toastEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    val isOnline: StateFlow<Boolean> = isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    private val hasPendingWrites: StateFlow<Boolean> =
        repository.observeHasPendingWrites(currentUserId)
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val syncStatus: StateFlow<SyncStatus> = combine(isOnline, hasPendingWrites) { online, pending ->
        when {
            !online -> SyncStatus.OFFLINE_SAVED
            pending -> SyncStatus.SYNCING_PENDING
            else -> SyncStatus.SYNCED
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SyncStatus.SYNCED)

    private fun <T> Flow<T>.guardStream(fallback: T, label: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        _syncError.value = rootError.message ?: "क्लाउड डेटा सिंक करने में समस्या"
        emit(fallback)
    }

    val attendance: StateFlow<Map<String, AttendanceRecord>> =
        repository.observeAttendance(currentUserId)
            .guardStream(emptyMap(), "attendance")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val overtimeRecords: StateFlow<Map<String, OvertimeRecord>> =
        repository.observeOvertimeRecords(currentUserId)
            .guardStream(emptyMap(), "overtime")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val otHours: StateFlow<Map<String, Float>> = overtimeRecords
        .map { records -> records.mapValues { it.value.hours.toFloat() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val advances: StateFlow<List<AdvanceRecord>> =
        repository.observeAdvances(currentUserId)
            .guardStream(emptyList(), "advances")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val expenses: StateFlow<List<ExpenseRecord>> =
        repository.observeExpenses(currentUserId)
            .guardStream(emptyList(), "expenses")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val transactions: StateFlow<List<TransactionRecord>> =
        repository.observeTransactions(currentUserId)
            .guardStream(emptyList(), "transactions")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val transactionsOverview: StateFlow<TransactionsOverview> = transactions
        .map { entries -> buildTransactionsOverview(entries) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), TransactionsOverview())

    val settings: StateFlow<UserSettings> =
        repository.observeSettings(currentUserId)
            .guardStream(UserSettings(), "settings")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UserSettings())

    val currentUser: StateFlow<UserProfile?> =
        repository.observeProfile(currentUserId)
            .guardStream(null, "profile")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _todayKey = MutableStateFlow(DateUtils.getTodayKey())
    val todayKeyState: StateFlow<String> = _todayKey.asStateFlow()
    val todayKey: String
        get() = _todayKey.value

    private val _todayMonthKey = MutableStateFlow(DateUtils.getTodayMonthKey())
    val todayMonthKeyState: StateFlow<String> = _todayMonthKey.asStateFlow()
    val todayMonthKey: String
        get() = _todayMonthKey.value

    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()

    private val _selectedReportMonth = MutableStateFlow(_todayMonthKey.value)
    val selectedReportMonth: StateFlow<String> = _selectedReportMonth.asStateFlow()

    private val _selectedHistoryMonth = MutableStateFlow(_todayMonthKey.value)
    val selectedHistoryMonth: StateFlow<String> = _selectedHistoryMonth.asStateFlow()

    private val _selectedExpenseMonth = MutableStateFlow(_todayMonthKey.value)
    val selectedExpenseMonth: StateFlow<String> = _selectedExpenseMonth.asStateFlow()

    // Selected date key for Calendar day popup dialog
    private val _selectedCalendarDateKey = MutableStateFlow<String?>(null)
    val selectedCalendarDateKey: StateFlow<String?> = _selectedCalendarDateKey.asStateFlow()

    // Dialog state holders
    var showSalaryDialog = MutableStateFlow(false)
    var showWorkDaysDialog = MutableStateFlow(false)
    var showAdvanceDialog = MutableStateFlow(false)
    var showClearMonthDialog = MutableStateFlow(false)
    var showClearAllDialog = MutableStateFlow(false)
    var showProfileDialog = MutableStateFlow(false)
    var showThemeDialog = MutableStateFlow(false)
    var showUpdateDialog = MutableStateFlow(false)
    var showPrevBalanceDialog = MutableStateFlow(false)
    var prevBalanceOpenAddForm = MutableStateFlow(false)
    var showSitesDialog = MutableStateFlow(false)

    // Daily reminder state
    private val _reminderEnabled = MutableStateFlow(false)
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled.asStateFlow()

    private val _reminderHour = MutableStateFlow(DailyReminderScheduler.DEFAULT_HOUR)
    val reminderHour: StateFlow<Int> = _reminderHour.asStateFlow()

    private val _reminderMinute = MutableStateFlow(DailyReminderScheduler.DEFAULT_MINUTE)
    val reminderMinute: StateFlow<Int> = _reminderMinute.asStateFlow()

    private val _reminderScheduleMode = MutableStateFlow(DailyReminderScheduler.ScheduleMode.DISABLED)
    val reminderScheduleMode: StateFlow<DailyReminderScheduler.ScheduleMode> = _reminderScheduleMode.asStateFlow()

    // Auto-update state
    private val _autoUpdateCheckEnabled = MutableStateFlow(true)
    val autoUpdateCheckEnabled: StateFlow<Boolean> = _autoUpdateCheckEnabled.asStateFlow()

    private val _updateRepoSlug = MutableStateFlow(AppUpdateChecker.DEFAULT_GITHUB_REPO)
    val updateRepoSlug: StateFlow<String> = _updateRepoSlug.asStateFlow()

    private val _installedVersionName = MutableStateFlow("1.19")
    val installedVersionName: StateFlow<String> = _installedVersionName.asStateFlow()

    private val _updateCheckState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateCheckState: StateFlow<UpdateCheckState> = _updateCheckState.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var lastUpdateCheckSuccessMs = 0L
    private var lastAutoPromptedUpdateTag: String? = null
    private var pendingInstallAfterPermissionGrant = false

    // Current Month Stats for Home (reacts automatically when todayMonthKey rolls over)
    val homeStats: StateFlow<MonthlyStats> = combine(
        todayMonthKeyState, attendance, overtimeRecords, advances, settings
    ) { mKey, att, otRecs, adv, sett ->
        calculateMonthlyStats(mKey, att, otRecs, adv, sett)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthlyStats(_todayMonthKey.value))

    // Selected Report Month Stats
    val reportStats: StateFlow<MonthlyStats> = combine(
        selectedReportMonth, attendance, overtimeRecords, advances, settings
    ) { mKey, att, otRecs, adv, sett ->
        calculateMonthlyStats(mKey, att, otRecs, adv, sett)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthlyStats(_todayMonthKey.value))

    // Selected Expense Month Stats & Breakdown
    private val expenseMonthStats: StateFlow<MonthlyStats> = combine(
        selectedExpenseMonth, attendance, overtimeRecords, advances, settings
    ) { mKey, att, otRecs, adv, sett ->
        calculateMonthlyStats(mKey, att, otRecs, adv, sett)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthlyStats(_todayMonthKey.value))

    val expenseMonthSummary: StateFlow<ExpenseMonthSummary> = combine(
        selectedExpenseMonth, expenses, expenseMonthStats
    ) { mKey, allExpenses, stats ->
        calculateExpenseSummary(mKey, allExpenses, stats)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        ExpenseMonthSummary(
            monthKey = _todayMonthKey.value,
            monthTitle = DateUtils.formatHindiMonthYear(_todayMonthKey.value)
        )
    )

    // 6-Month trends for report screen (anchors on selected older month if > 6 months back)
    val sixMonthTrends: StateFlow<List<MonthTrend>> = combine(
        selectedReportMonth, todayMonthKeyState, attendance
    ) { selMonth, tMonthKey, att ->
        val nowYm = runCatching { YearMonth.parse(tMonthKey) }.getOrNull() ?: YearMonth.now()
        val selYm = runCatching { YearMonth.parse(selMonth) }.getOrNull()
        val anchorYm = if (selYm != null && selYm.isBefore(nowYm.minusMonths(5))) selYm else nowYm
        val list = mutableListOf<MonthTrend>()
        for (i in 5 downTo 0) {
            val ym = anchorYm.minusMonths(i.toLong())
            val mKey = ym.toString()
            var p = 0
            var h = 0
            att.forEach { (k, v) ->
                if (k.startsWith(mKey)) {
                    if (v.status == AttendanceStatus.PRESENT) p++
                    else if (v.status == AttendanceStatus.HALF) h++
                }
            }
            val worked = p + (h * 0.5f)
            val monthIdx = ym.monthValue - 1
            val shortLabel = DateUtils.HINDI_MONTHS[monthIdx].take(3)
            list.add(MonthTrend(mKey, shortLabel, worked, mKey == selMonth))
        }
        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // Streak stats
    val streakPair: StateFlow<Pair<Int, Int>> = combine(todayKeyState, attendance, settings) { tKey, att, _ ->
        DateUtils.calculateStreak(att, tKey)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), Pair(0, 0))

    // Previous completed months' remaining balance & per-site partial payment summary (past 24 months)
    val previousMonthsSummary: StateFlow<List<PreviousMonthBalanceItem>> = combine(
        todayMonthKeyState, attendance, overtimeRecords, advances, settings
    ) { tMonthKey, att, otRecs, adv, sett ->
        val now = runCatching { YearMonth.parse(tMonthKey) }.getOrNull() ?: YearMonth.now()
        (1..24).mapNotNull { offset ->
            val ym = now.minusMonths(offset.toLong())
            val mKey = ym.toString()
            val breakdown = computePreviousMonthBreakdown(mKey, att, otRecs, adv, sett)
            if (offset <= 6 || breakdown.earned > 0.0 || breakdown.paid > 0.0) {
                PreviousMonthBalanceItem(
                    monthKey = mKey,
                    monthTitle = DateUtils.formatHindiMonthYear(ym),
                    earnedAmount = breakdown.earned,
                    paidAmount = breakdown.paid,
                    remainingAmount = breakdown.remaining,
                    isReceived = breakdown.isReceived,
                    siteBalances = breakdown.siteBalances
                )
            } else null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // Earliest year recorded in user's data so Month-Year Picker covers full history
    val earliestDataYear: StateFlow<Int> = combine(
        todayMonthKeyState, attendance, overtimeRecords, advances, expenses
    ) { tMonthKey, att, otRecs, adv, exp ->
        val currentYear = runCatching { YearMonth.parse(tMonthKey).year }.getOrNull() ?: LocalDate.now().year
        val minRecorded = (att.keys + otRecs.keys + adv.map { it.dateKey } + exp.map { it.dateKey })
            .mapNotNull { it.takeIf { s -> s.length >= 4 }?.substring(0, 4)?.toIntOrNull() }
            .minOrNull()
        minOf(currentYear - 4, minRecorded ?: (currentYear - 4)).coerceAtLeast(2020)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalDate.now().year - 4)

    fun refreshTodayDate(newDate: LocalDate = LocalDate.now()): Boolean {
        val newTodayKey = DateUtils.toDateKey(newDate)
        val newMonthKey = DateUtils.toMonthKey(newDate)
        val previousTodayKey = _todayKey.value
        val previousMonthKey = _todayMonthKey.value
        if (newTodayKey == previousTodayKey && newMonthKey == previousMonthKey) {
            return false
        }
        _todayKey.value = newTodayKey
        _todayMonthKey.value = newMonthKey
        if (newMonthKey != previousMonthKey) {
            val newYm = YearMonth.from(newDate)
            val prevYm = runCatching { YearMonth.parse(previousMonthKey) }.getOrNull()
            if (prevYm != null && _calendarMonth.value == prevYm) {
                _calendarMonth.value = newYm
            }
            if (_selectedReportMonth.value == previousMonthKey) {
                _selectedReportMonth.value = newMonthKey
            }
            if (_selectedHistoryMonth.value == previousMonthKey) {
                _selectedHistoryMonth.value = newMonthKey
            }
            if (_selectedExpenseMonth.value == previousMonthKey) {
                _selectedExpenseMonth.value = newMonthKey
            }
        }
        return true
    }

    fun syncGoogleProfileIfNeeded(name: String, email: String) {
        viewModelScope.launch {
            try {
                repository.ensureUserProfile(name = name, email = email)
                _syncError.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Profile sync warning", e)
            }
        }
    }

    fun updateProfileDetails(name: String, phone: String) {
        viewModelScope.launch {
            try {
                repository.updateProfileDetails(name, phone)
                showProfileDialog.value = false
                _toastEvent.emit("✅ प्रोफ़ाइल अपडेट हो गई!")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ प्रोफ़ाइल सेव नहीं हो सकी")
            }
        }
    }

    fun dismissSyncError() {
        _syncError.value = null
    }

    fun setTab(tab: HajiriTab) {
        _showHistoryScreen.value = false
        _currentTab.value = tab
    }

    fun openHistoryScreen() {
        _showHistoryScreen.value = true
    }

    fun closeHistoryScreen() {
        _showHistoryScreen.value = false
    }

    fun markToday(status: AttendanceStatus) {
        viewModelScope.launch {
            try {
                val activeSiteId = settings.value.activeSiteId.ifBlank { "default" }
                val current = attendance.value[todayKey]?.status
                if (current == status) {
                    repository.removeAttendance(todayKey)
                    _toastEvent.emit("हाजिरी हटाई")
                } else {
                    repository.setAttendance(todayKey, status, siteId = activeSiteId)
                    _toastEvent.emit("${status.labelHindi} दर्ज ✓")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ क्लाउड सिंक में त्रुटि")
            }
        }
    }

    fun saveTodayNote(note: String) {
        viewModelScope.launch {
            try {
                repository.saveNote(todayKey, note)
                _toastEvent.emit("📝 नोट क्लाउड में सेव!")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ नोट सेव नहीं हो सका")
            }
        }
    }

    fun addTodayOvertime(hours: Float) {
        viewModelScope.launch {
            if (hours <= 0f) {
                _toastEvent.emit("⚠️ सही घंटे डालें")
                return@launch
            }
            try {
                val activeSiteId = settings.value.activeSiteId.ifBlank { "default" }
                repository.addOvertime(todayKey, hours, siteId = activeSiteId)
                _toastEvent.emit("⏰ ${hours}h OT जोड़ा")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ OT सेव नहीं हो सका")
            }
        }
    }

    fun openCalendarDayDialog(dateKey: String) {
        viewModelScope.launch {
            val date = DateUtils.parseDateKey(dateKey)
            if (date != null && date.isAfter(LocalDate.now())) {
                _toastEvent.emit("⏳ भविष्य की तारीख नहीं")
                return@launch
            }
            _selectedCalendarDateKey.value = dateKey
        }
    }

    fun closeCalendarDayDialog() {
        _selectedCalendarDateKey.value = null
    }

    fun saveCalendarDayAttendance(
        dateKey: String,
        status: AttendanceStatus?,
        note: String,
        otHoursValue: Float? = null,
        siteId: String? = null
    ) {
        viewModelScope.launch {
            try {
                val sitesList = resolveSitesList(settings.value)
                val targetSiteId = siteId?.trim()?.takeIf { it.isNotBlank() }
                    ?: settings.value.activeSiteId.ifBlank { sitesList.first().id }
                when {
                    status != null -> {
                        repository.setAttendance(dateKey, status, note, siteId = targetSiteId)
                    }
                    note.isNotBlank() -> {
                        repository.saveNote(dateKey, note)
                    }
                    else -> {
                        repository.removeAttendance(dateKey)
                    }
                }
                if (otHoursValue != null) {
                    repository.setOvertime(dateKey, otHoursValue, siteId = targetSiteId)
                }
                // Remember chosen site as the active site so subsequent attendance fills there automatically
                if (sitesList.size > 1 &&
                    targetSiteId != settings.value.activeSiteId &&
                    sitesList.any { it.id == targetSiteId }
                ) {
                    repository.saveSitesAndActiveSite(sitesList, targetSiteId)
                }
                val chosenSiteName = sitesList.firstOrNull { it.id == targetSiteId }?.name.orEmpty()
                val siteSuffix = if (sitesList.size > 1 && chosenSiteName.isNotBlank()) " • $chosenSiteName" else ""
                val msg = when {
                    status != null && (otHoursValue ?: 0f) > 0f -> "${status.shortCode} + ${otHoursValue}h OT सेव$siteSuffix ✓"
                    status != null -> "${status.shortCode} (${status.labelHindi}) दर्ज$siteSuffix ✓"
                    (otHoursValue ?: 0f) > 0f -> "⏰ ${otHoursValue}h OT सेव$siteSuffix ✓"
                    otHoursValue == 0f && otHours.value.containsKey(dateKey) -> "🗑️ OT हटाया गया"
                    else -> "हाजिरी अपडेट ✓"
                }
                _toastEvent.emit(msg)
                _selectedCalendarDateKey.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ हाजिरी सेव नहीं हो सकी")
            }
        }
    }

    fun clearCalendarDayAttendance(dateKey: String) {
        viewModelScope.launch {
            try {
                repository.removeAttendance(dateKey)
                repository.setOvertime(dateKey, 0f)
                _selectedCalendarDateKey.value = null
                _toastEvent.emit("हाजिरी व OT हटाया गया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ हाजिरी हटाई नहीं जा सकी")
            }
        }
    }

    fun toggleCalendarDay(dateKey: String) {
        openCalendarDayDialog(dateKey)
    }

    fun changeCalendarMonth(offset: Int) {
        _calendarMonth.value = _calendarMonth.value.plusMonths(offset.toLong())
    }

    fun setReportMonth(monthKey: String) {
        _selectedReportMonth.value = monthKey
    }

    fun setHistoryMonth(monthKey: String) {
        _selectedHistoryMonth.value = monthKey
    }

    fun setExpenseMonth(monthKey: String) {
        _selectedExpenseMonth.value = monthKey
    }

    fun addExpense(
        amount: Double,
        category: ExpenseCategory,
        note: String,
        dateKey: String = todayKey
    ) {
        viewModelScope.launch {
            if (amount <= 0.0) {
                _toastEvent.emit("⚠️ सही खर्च राशि डालें")
                return@launch
            }
            val safeDateKey = dateKey.takeIf { DateUtils.parseDateKey(it) != null } ?: todayKey
            try {
                val activeSiteId = settings.value.activeSiteId.ifBlank { "default" }
                repository.addExpense(
                    amount = amount,
                    category = category,
                    note = note,
                    dateKey = safeDateKey,
                    siteId = activeSiteId
                )
                val targetMonth = safeDateKey.take(7)
                if (targetMonth.length == 7 && targetMonth != _selectedExpenseMonth.value) {
                    _selectedExpenseMonth.value = targetMonth
                }
                _toastEvent.emit("💸 ₹${DateUtils.formatInr(amount)} खर्च सेव हो गया ✓")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ खर्च सेव नहीं हो सका")
            }
        }
    }

    fun updateExpense(
        id: String,
        amount: Double,
        category: ExpenseCategory,
        note: String,
        dateKey: String
    ) {
        if (id.isBlank()) return
        viewModelScope.launch {
            if (amount <= 0.0) {
                _toastEvent.emit("⚠️ सही खर्च राशि डालें")
                return@launch
            }
            val safeDateKey = dateKey.takeIf { DateUtils.parseDateKey(it) != null } ?: todayKey
            try {
                val activeSiteId = settings.value.activeSiteId.ifBlank { "default" }
                repository.updateExpense(
                    id = id,
                    amount = amount,
                    category = category,
                    note = note,
                    dateKey = safeDateKey,
                    siteId = activeSiteId
                )
                val targetMonth = safeDateKey.take(7)
                if (targetMonth.length == 7 && targetMonth != _selectedExpenseMonth.value) {
                    _selectedExpenseMonth.value = targetMonth
                }
                _toastEvent.emit("✏️ खर्च अपडेट हो गया ✓")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ खर्च अपडेट नहीं हो सका")
            }
        }
    }

    fun deleteExpense(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch {
            try {
                repository.deleteExpense(id)
                _toastEvent.emit("🗑️ खर्च हटाया गया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ खर्च हटाया नहीं जा सका")
            }
        }
    }

    fun addTransaction(
        personName: String,
        amount: Double,
        type: TransactionType,
        dateKey: String = todayKey,
        note: String = ""
    ) {
        viewModelScope.launch {
            val cleanName = personName.trim()
            if (cleanName.isBlank()) {
                _toastEvent.emit("⚠️ कृपया व्यक्ति का नाम लिखें")
                return@launch
            }
            if (amount <= 0.0) {
                _toastEvent.emit("⚠️ सही राशि डालें")
                return@launch
            }
            val safeDateKey = dateKey.takeIf { DateUtils.parseDateKey(it) != null } ?: todayKey
            try {
                repository.addTransaction(
                    personName = cleanName,
                    amount = amount,
                    type = type,
                    dateKey = safeDateKey,
                    note = note
                )
                val actionLabel = if (type == TransactionType.GIVEN) "दिए" else "लिए"
                _toastEvent.emit("🤝 $cleanName — ₹${DateUtils.formatInr(amount)} ($actionLabel) सेव ✓")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ लेनदेन सेव नहीं हो सका")
            }
        }
    }

    fun updateTransaction(
        id: String,
        personName: String,
        amount: Double,
        type: TransactionType,
        dateKey: String,
        note: String
    ) {
        if (id.isBlank()) return
        viewModelScope.launch {
            val cleanName = personName.trim()
            if (cleanName.isBlank()) {
                _toastEvent.emit("⚠️ कृपया व्यक्ति का नाम लिखें")
                return@launch
            }
            if (amount <= 0.0) {
                _toastEvent.emit("⚠️ सही राशि डालें")
                return@launch
            }
            val safeDateKey = dateKey.takeIf { DateUtils.parseDateKey(it) != null } ?: todayKey
            try {
                repository.updateTransaction(
                    id = id,
                    personName = cleanName,
                    amount = amount,
                    type = type,
                    dateKey = safeDateKey,
                    note = note
                )
                _toastEvent.emit("✏️ लेनदेन अपडेट हो गया ✓")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ लेनदेन अपडेट नहीं हो सका")
            }
        }
    }

    fun deleteTransaction(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch {
            try {
                repository.deleteTransaction(id)
                _toastEvent.emit("🗑️ लेनदेन हटाया गया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ लेनदेन हटाया नहीं जा सका")
            }
        }
    }

    private fun buildTransactionsOverview(entries: List<TransactionRecord>): TransactionsOverview {
        var totalGiven = 0.0
        var totalReceived = 0.0
        val grouped = linkedMapOf<String, MutableList<TransactionRecord>>()
        entries.forEach { tx ->
            val t = TransactionType.fromId(tx.type)
            if (t == TransactionType.GIVEN) totalGiven += tx.amount else totalReceived += tx.amount
            val key = tx.personName.trim().lowercase()
            if (key.isNotEmpty()) {
                grouped.getOrPut(key) { mutableListOf() }.add(tx)
            }
        }
        val personSummaries = grouped.map { (key, list) ->
            var given = 0.0
            var received = 0.0
            list.forEach { item ->
                if (TransactionType.fromId(item.type) == TransactionType.GIVEN) {
                    given += item.amount
                } else {
                    received += item.amount
                }
            }
            val latest = list.first()
            PersonLedgerSummary(
                personKey = key,
                displayName = latest.personName.trim(),
                totalGiven = given,
                totalReceived = received,
                netBalance = given - received,
                entryCount = list.size,
                lastDateKey = latest.dateKey
            )
        }.sortedWith(
            compareByDescending<PersonLedgerSummary> { kotlin.math.abs(it.netBalance) > 0.01 }
                .thenByDescending { it.lastDateKey }
                .thenBy { it.displayName.lowercase() }
        )

        return TransactionsOverview(
            totalGiven = totalGiven,
            totalReceived = totalReceived,
            netBalance = totalGiven - totalReceived,
            entries = entries,
            personSummaries = personSummaries
        )
    }

    fun addAdvance(
        amount: Double,
        reason: String,
        dateKey: String = todayKey,
        siteId: String? = null
    ) {
        viewModelScope.launch {
            if (amount <= 0.0) {
                _toastEvent.emit("⚠️ रकम डालें")
                return@launch
            }
            val safeDateKey = dateKey.takeIf { DateUtils.parseDateKey(it) != null } ?: todayKey
            try {
                val sites = resolveSitesList(settings.value)
                val targetSiteId = siteId?.takeIf { id -> sites.any { it.id == id } }
                    ?: settings.value.activeSiteId.ifBlank { "default" }
                val targetSiteName = sites.firstOrNull { it.id == targetSiteId }?.name.orEmpty()
                repository.addAdvance(amount, reason, safeDateKey, siteId = targetSiteId)
                val msg = if (sites.size > 1 && targetSiteName.isNotBlank()) {
                    "💳 ₹${DateUtils.formatInr(amount)} ($targetSiteName) एडवांस दर्ज"
                } else {
                    "💳 ₹${DateUtils.formatInr(amount)} एडवांस दर्ज"
                }
                _toastEvent.emit(msg)
                showAdvanceDialog.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ एडवांस सेव नहीं हो सका")
            }
        }
    }

    fun deleteAdvance(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteAdvance(id)
                _toastEvent.emit("🗑️ एडवांस मिटाया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ एडवांस हटाने में त्रुटि")
            }
        }
    }

    fun updateSalarySettings(
        salary: Double,
        dailyWage: Double,
        wageMode: WageMode,
        otRate: Double
    ) {
        viewModelScope.launch {
            try {
                val cur = settings.value
                val currentSites = resolveSitesList(cur)
                val updatedSites = currentSites.map { site ->
                    if (site.id == (cur.activeSiteId.ifBlank { "default" })) {
                        site.copy(
                            wageMode = wageMode.id,
                            salary = salary,
                            dailyWage = dailyWage,
                            otRate = otRate
                        )
                    } else site
                }
                if (cur.sites.isNotEmpty()) {
                    repository.saveSitesAndActiveSite(
                        sites = updatedSites,
                        activeSiteId = cur.activeSiteId.ifBlank { "default" }
                    )
                } else {
                    repository.saveSettings(
                        salary = salary,
                        dailyWage = dailyWage,
                        wageMode = wageMode.id,
                        otRate = otRate,
                        workDays = cur.workDays,
                        themeStyle = cur.themeStyle
                    )
                }
                _toastEvent.emit("💰 ${wageMode.labelHindi} सेटिंग सेव!")
                showSalaryDialog.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ सेटिंग सेव नहीं हो सकी")
            }
        }
    }

    fun updateWorkDays(workDays: Int) {
        viewModelScope.launch {
            try {
                val cur = settings.value
                if (cur.sites.isNotEmpty()) {
                    val activeId = cur.activeSiteId.ifBlank { "default" }
                    val updatedSites = cur.sites.map { site ->
                        if (site.id == activeId) site.copy(workDays = workDays) else site
                    }
                    repository.saveSitesAndActiveSite(updatedSites, activeId)
                } else {
                    repository.saveSettings(
                        salary = cur.salary,
                        dailyWage = cur.dailyWage,
                        wageMode = cur.wageMode,
                        otRate = cur.otRate,
                        workDays = workDays,
                        themeStyle = cur.themeStyle
                    )
                }
                _toastEvent.emit("✅ कार्यदिवस सेव!")
                showWorkDaysDialog.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ कार्यदिवस सेव नहीं हो सका")
            }
        }
    }

    fun resolveSitesList(sett: UserSettings = settings.value): List<WorkSite> {
        return resolveSitesListStatic(sett)
    }

    fun getActiveSite(sett: UserSettings = settings.value): WorkSite {
        val sitesList = resolveSitesList(sett)
        val activeId = sett.activeSiteId.ifBlank { "default" }
        return sitesList.firstOrNull { it.id == activeId } ?: sitesList.first()
    }

    fun resolveSiteForRecord(rawSiteId: String, sites: List<WorkSite> = resolveSitesList()): WorkSite {
        val defaultSite = sites.firstOrNull { it.id == "default" } ?: sites.first()
        if (rawSiteId.isBlank()) return defaultSite
        return sites.firstOrNull { it.id == rawSiteId } ?: defaultSite
    }

    fun siteColorIndexFor(rawSiteId: String, sites: List<WorkSite> = resolveSitesList()): Int {
        val site = resolveSiteForRecord(rawSiteId, sites)
        return sites.indexOfFirst { it.id == site.id }.coerceAtLeast(0)
    }

    fun switchActiveSite(siteId: String) {
        viewModelScope.launch {
            try {
                val curList = resolveSitesList(settings.value)
                val target = curList.firstOrNull { it.id == siteId } ?: return@launch
                repository.saveSitesAndActiveSite(curList, target.id)
                _toastEvent.emit("🏗️ सक्रिय साइट: ${target.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ साइट बदलने में त्रुटि")
            }
        }
    }

    fun addOrUpdateWorkSite(site: WorkSite) {
        viewModelScope.launch {
            try {
                val curList = resolveSitesList(settings.value).toMutableList()
                val idx = curList.indexOfFirst { it.id == site.id }
                if (idx >= 0) {
                    curList[idx] = site
                } else {
                    curList.add(site)
                }
                repository.saveSitesAndActiveSite(curList, site.id)
                _toastEvent.emit("🏗️ साइट सेव: ${site.name}")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ साइट सेव नहीं हो सकी")
            }
        }
    }

    fun deleteWorkSite(siteId: String) {
        viewModelScope.launch {
            val curList = resolveSitesList(settings.value).toMutableList()
            if (curList.size <= 1) {
                _toastEvent.emit("⚠️ कम से कम 1 साइट रहना जरूरी है")
                return@launch
            }
            try {
                curList.removeAll { it.id == siteId }
                val nextActiveId = if (settings.value.activeSiteId == siteId) {
                    curList.first().id
                } else settings.value.activeSiteId
                repository.saveSitesAndActiveSite(curList, nextActiveId)
                _toastEvent.emit("🗑️ साइट हटाई गई")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ साइट हटाई नहीं जा सकी")
            }
        }
    }

    fun updateThemeStyle(themeStyle: AppThemeStyle) {
        viewModelScope.launch {
            try {
                repository.saveThemeStyle(themeStyle)
                showThemeDialog.value = false
                _toastEvent.emit("🎨 थीम सेट: ${themeStyle.labelHindi}")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ थीम सेव नहीं हो सकी")
            }
        }
    }

    fun clearMonthData() {
        viewModelScope.launch {
            try {
                repository.clearMonth(todayMonthKey)
                showClearMonthDialog.value = false
                _toastEvent.emit("🗑️ इस महीने का डेटा मिटाया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ डेटा मिटाने में त्रुटि")
            }
        }
    }

    fun exportBackupJson(): String {
        val sett = settings.value
        val sites = resolveSitesList(sett)
        val root = org.json.JSONObject()
        root.put("version", 1)
        root.put("updatedAtMs", System.currentTimeMillis())

        val settJson = org.json.JSONObject().apply {
            put("salary", sett.salary)
            put("dailyWage", sett.dailyWage)
            put("wageMode", sett.wageMode)
            put("otRate", sett.otRate)
            put("workDays", sett.workDays)
            put("themeStyle", sett.themeStyle)
            put("activeSiteId", sett.activeSiteId)
            put("settledMonths", org.json.JSONArray(sett.settledMonths))
            put("monthPayments", org.json.JSONObject().apply {
                sett.monthPayments.forEach { (k, v) -> put(k, v) }
            })
            put("sites", org.json.JSONArray().apply {
                sites.forEach { site ->
                    put(org.json.JSONObject().apply {
                        put("id", site.id)
                        put("name", site.name)
                        put("wageMode", site.wageMode)
                        put("salary", site.salary)
                        put("dailyWage", site.dailyWage)
                        put("otRate", site.otRate)
                        put("workDays", site.workDays)
                    })
                }
            })
        }
        root.put("settings", settJson)

        root.put("attendance", org.json.JSONObject().apply {
            attendance.value.forEach { (dk, rec) ->
                put(dk, org.json.JSONObject().apply {
                    put("status", rec.status.id)
                    put("note", rec.note)
                    put("siteId", rec.siteId.ifBlank { "default" })
                })
            }
        })

        root.put("overtime", org.json.JSONObject().apply {
            overtimeRecords.value.forEach { (dk, rec) ->
                put(dk, org.json.JSONObject().apply {
                    put("dateKey", dk)
                    put("hours", rec.hours)
                    put("siteId", rec.siteId.ifBlank { "default" })
                })
            }
        })

        root.put("advances", org.json.JSONArray().apply {
            advances.value.forEach { adv ->
                put(org.json.JSONObject().apply {
                    put("id", adv.id)
                    put("amount", adv.amount)
                    put("reason", adv.reason)
                    put("dateKey", adv.dateKey)
                    put("siteId", adv.siteId.ifBlank { "default" })
                })
            }
        })

        root.put("expenses", org.json.JSONArray().apply {
            expenses.value.forEach { exp ->
                put(org.json.JSONObject().apply {
                    put("id", exp.id)
                    put("amount", exp.amount)
                    put("category", exp.category)
                    put("note", exp.note)
                    put("dateKey", exp.dateKey)
                    put("siteId", exp.siteId.ifBlank { "default" })
                })
            }
        })

        root.put("transactions", org.json.JSONArray().apply {
            transactions.value.forEach { tx ->
                put(org.json.JSONObject().apply {
                    put("id", tx.id)
                    put("personName", tx.personName)
                    put("amount", tx.amount)
                    put("type", tx.type)
                    put("dateKey", tx.dateKey)
                    put("note", tx.note)
                })
            }
        })
        return root.toString(2)
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            try {
                val root = org.json.JSONObject(rawJson)
                val sj = root.optJSONObject("settings") ?: org.json.JSONObject()

                val parsedSites = mutableListOf<WorkSite>()
                val sitesArr = sj.optJSONArray("sites")
                if (sitesArr != null) {
                    for (i in 0 until sitesArr.length()) {
                        val o = sitesArr.optJSONObject(i) ?: continue
                        parsedSites.add(
                            WorkSite(
                                id = o.optString("id", "default").ifBlank { "default" },
                                name = o.optString("name", "मुख्य काम").ifBlank { "मुख्य काम" },
                                wageMode = WageMode.fromId(o.optString("wageMode")).id,
                                salary = o.optDouble("salary", 0.0),
                                dailyWage = o.optDouble("dailyWage", 0.0),
                                otRate = o.optDouble("otRate", 50.0),
                                workDays = o.optInt("workDays", 26).coerceIn(1, 31)
                            )
                        )
                    }
                }
                val settledList = mutableListOf<String>()
                val settledArr = sj.optJSONArray("settledMonths")
                if (settledArr != null) {
                    for (i in 0 until settledArr.length()) {
                        val mk = settledArr.optString(i).trim()
                        if (mk.isNotBlank()) settledList.add(mk)
                    }
                }
                val paymentsMap = mutableMapOf<String, Double>()
                val payObj = sj.optJSONObject("monthPayments")
                if (payObj != null) {
                    payObj.keys().forEach { k ->
                        val v = payObj.optDouble(k, 0.0)
                        if (v > 0.0) paymentsMap[k] = v
                    }
                }
                val parsedSettings = UserSettings(
                    salary = sj.optDouble("salary", 0.0),
                    dailyWage = sj.optDouble("dailyWage", 0.0),
                    wageMode = WageMode.fromId(sj.optString("wageMode")).id,
                    otRate = sj.optDouble("otRate", 50.0),
                    workDays = sj.optInt("workDays", 26).coerceIn(1, 31),
                    themeStyle = AppThemeStyle.fromId(sj.optString("themeStyle")).id,
                    settledMonths = settledList,
                    monthPayments = paymentsMap,
                    activeSiteId = sj.optString("activeSiteId", "default").ifBlank { "default" },
                    sites = parsedSites
                )

                val parsedAttendance = mutableMapOf<String, AttendanceRecord>()
                val attObj = root.optJSONObject("attendance")
                attObj?.keys()?.forEach { dk ->
                    val o = attObj.optJSONObject(dk) ?: return@forEach
                    val st = AttendanceStatus.fromId(o.optString("status")) ?: AttendanceStatus.PRESENT
                    parsedAttendance[dk] = AttendanceRecord(
                        status = st,
                        note = o.optString("note", ""),
                        siteId = o.optString("siteId", "")
                    )
                }

                val parsedOvertime = mutableMapOf<String, OvertimeRecord>()
                val otObj = root.optJSONObject("overtime")
                otObj?.keys()?.forEach { dk ->
                    val o = otObj.optJSONObject(dk) ?: return@forEach
                    val hrs = o.optDouble("hours", 0.0)
                    if (hrs > 0.0) {
                        parsedOvertime[dk] = OvertimeRecord(
                            dateKey = dk,
                            hours = hrs,
                            siteId = o.optString("siteId", "")
                        )
                    }
                }

                val parsedAdvances = mutableListOf<AdvanceRecord>()
                val advArr = root.optJSONArray("advances")
                if (advArr != null) {
                    for (i in 0 until advArr.length()) {
                        val o = advArr.optJSONObject(i) ?: continue
                        parsedAdvances.add(
                            AdvanceRecord(
                                id = o.optString("id", ""),
                                amount = o.optDouble("amount", 0.0),
                                reason = o.optString("reason", "एडवांस"),
                                dateKey = o.optString("dateKey", ""),
                                siteId = o.optString("siteId", "")
                            )
                        )
                    }
                }

                val parsedExpenses = mutableListOf<ExpenseRecord>()
                val expArr = root.optJSONArray("expenses")
                if (expArr != null) {
                    for (i in 0 until expArr.length()) {
                        val o = expArr.optJSONObject(i) ?: continue
                        parsedExpenses.add(
                            ExpenseRecord(
                                id = o.optString("id", ""),
                                amount = o.optDouble("amount", 0.0),
                                category = ExpenseCategory.fromId(o.optString("category")).id,
                                note = o.optString("note", ""),
                                dateKey = o.optString("dateKey", ""),
                                siteId = o.optString("siteId", "")
                            )
                        )
                    }
                }

                val parsedTransactions = mutableListOf<TransactionRecord>()
                val txArr = root.optJSONArray("transactions")
                if (txArr != null) {
                    for (i in 0 until txArr.length()) {
                        val o = txArr.optJSONObject(i) ?: continue
                        parsedTransactions.add(
                            TransactionRecord(
                                id = o.optString("id", ""),
                                personName = o.optString("personName", ""),
                                amount = o.optDouble("amount", 0.0),
                                type = TransactionType.fromId(o.optString("type")).id,
                                dateKey = o.optString("dateKey", ""),
                                note = o.optString("note", "")
                            )
                        )
                    }
                }

                repository.restoreBackupData(
                    newSettings = parsedSettings,
                    newAttendance = parsedAttendance,
                    newOvertime = parsedOvertime,
                    newAdvances = parsedAdvances,
                    newExpenses = parsedExpenses,
                    newTransactions = parsedTransactions
                )
                _toastEvent.emit("✅ बैकअप डेटा सफलतापूर्वक लोड हो गया!")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ बैकअप फ़ाइल सही नहीं है")
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            try {
                repository.clearAllData()
                showClearAllDialog.value = false
                _toastEvent.emit("⛔ सारा डेटा मिटाया")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ डेटा मिटाने में त्रुटि")
            }
        }
    }

    fun getReportText(monthKey: String): String {
        val stats = calculateMonthlyStats(
            monthKey,
            attendance.value,
            overtimeRecords.value,
            advances.value,
            settings.value
        )
        val name = currentUser.value?.name ?: ""
        val hindiMonth = DateUtils.formatHindiMonthYear(monthKey)

        return buildString {
            append("📋 हाजिरी रिपोर्ट")
            if (name.isNotBlank()) append(" — $name")
            append("\n$hindiMonth\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("✅ हाजिर: ${stats.presentDays} दिन\n")
            append("❌ गैरहाजिर: ${stats.absentDays} दिन\n")
            append("🌓 आधा दिन: ${stats.halfDays} दिन\n")
            append("✈️ छुट्टी: ${stats.leaveDays} दिन\n")
            append("⏰ ओवरटाइम: ${stats.totalOtHours} घंटे\n")
            append("💳 एडवांस: ₹${DateUtils.formatInr(stats.totalAdvance)}\n")
            if (stats.carryForwardAdded > 0.0 || stats.previousMonthRawBalance > 0.0) {
                val prevStatus = if (stats.carryForwardAdded <= 0.0) {
                    "ले लिया गया (₹0 जोड़ा)"
                } else {
                    "+₹${DateUtils.formatInr(stats.carryForwardAdded)}"
                }
                append("💼 पिछला बाकी (${stats.previousMonthsPendingCount} माह): $prevStatus\n")
                stats.previousPendingSiteBalances.forEach { psb ->
                    append("   • ${psb.siteName}: ₹${DateUtils.formatInr(psb.remainingAmount)} बाकी\n")
                }
            }
            if (stats.siteBreakdowns.size > 1) {
                append("━━━━━━━━━━━━━━━━━\n")
                append("🏗️ साइटवार हिसाब:\n")
                stats.siteBreakdowns.forEach { sb ->
                    val daysLabel = if (sb.workedDays % 1f == 0f) {
                        sb.workedDays.toInt().toString()
                    } else {
                        sb.workedDays.toString()
                    }
                    val detailParts = buildList {
                        if (sb.advanceAmount > 0.0 || sb.previousPendingAmount > 0.0) {
                            add("कमाई ₹${DateUtils.formatInr(sb.totalEarnings)}")
                        }
                        if (sb.advanceAmount > 0.0) {
                            add("-₹${DateUtils.formatInr(sb.advanceAmount)} एडवांस")
                        }
                        if (sb.previousPendingAmount > 0.0) {
                            add("+₹${DateUtils.formatInr(sb.previousPendingAmount)} पिछला बाकी")
                        }
                    }
                    val advSuffix = if (detailParts.isNotEmpty()) {
                        " (${detailParts.joinToString(" • ")})"
                    } else ""
                    append("• ${sb.siteName}: $daysLabel दिन — ₹${DateUtils.formatInr(sb.netEarnings)}$advSuffix\n")
                }
            }
            append("━━━━━━━━━━━━━━━━━\n")
            append("📊 उपस्थिति: ${stats.attendancePercentage}%\n")
            append("💰 कुल कमाई: ₹${DateUtils.formatInr(stats.baseEarnings + stats.otEarnings)}\n")
            append("🤑 हाथ में: ₹${DateUtils.formatInr(stats.netTakeHome)}\n")
            append("━━━━━━━━━━━━━━━━━\n")
            append("📱 हाजिरी ऐप")
        }
    }

    fun openPreviousBalanceAddSite() {
        prevBalanceOpenAddForm.value = true
        showPrevBalanceDialog.value = true
    }

    fun toggleMonthSettled(monthKey: String, isSettled: Boolean) {
        if (monthKey.isBlank()) return
        viewModelScope.launch {
            try {
                val breakdown = computePreviousMonthBreakdown(
                    monthKey = monthKey,
                    att = attendance.value,
                    ot = overtimeRecords.value,
                    adv = advances.value,
                    sett = settings.value
                )
                repository.setMonthPayment(
                    monthKey = monthKey,
                    paidAmount = if (isSettled) breakdown.earned else 0.0,
                    isSettled = isSettled
                )
                val title = DateUtils.formatHindiMonthYear(monthKey)
                _toastEvent.emit(
                    if (isSettled) "✅ $title की सैलरी 'ले लिया गया' मार्क की गई"
                    else "💼 $title का बाकी पैसा कुल सैलरी में जोड़ा गया"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ पिछला हिसाब अपडेट नहीं हो सका")
            }
        }
    }

    fun recordMonthPartialPayment(monthKey: String, paidAmount: Double) {
        if (monthKey.isBlank()) return
        viewModelScope.launch {
            try {
                val breakdown = computePreviousMonthBreakdown(
                    monthKey = monthKey,
                    att = attendance.value,
                    ot = overtimeRecords.value,
                    adv = advances.value,
                    sett = settings.value
                )
                val earned = breakdown.earned
                val cleanPaid = paidAmount.coerceIn(0.0, maxOf(earned, paidAmount))
                val isFullySettled = earned > 0.0 && cleanPaid >= earned
                repository.setMonthPayment(
                    monthKey = monthKey,
                    paidAmount = cleanPaid,
                    isSettled = isFullySettled
                )
                val title = DateUtils.formatHindiMonthYear(monthKey)
                val remaining = maxOf(0.0, earned - cleanPaid)
                _toastEvent.emit(
                    when {
                        isFullySettled -> "✅ $title पूरा भुगतान (₹${DateUtils.formatInr(cleanPaid)}) दर्ज"
                        cleanPaid <= 0.0 -> "💼 $title पूरा बाकी सैलरी में जोड़ा गया"
                        else -> "💵 $title: ₹${DateUtils.formatInr(cleanPaid)} मिला • ₹${DateUtils.formatInr(remaining)} बाकी"
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ आंशिक भुगतान सेव नहीं हो सका")
            }
        }
    }

    fun savePreviousMonthSitePending(monthKey: String, siteId: String, pendingAmount: Double) {
        if (monthKey.isBlank()) return
        viewModelScope.launch {
            try {
                val sett = settings.value
                val resolvedSite = resolveSiteForRecord(siteId, resolveSitesList(sett))
                repository.setPreviousMonthSitePending(
                    monthKey = monthKey,
                    siteId = resolvedSite.id,
                    pendingAmount = pendingAmount
                )
                val title = DateUtils.formatHindiMonthYear(monthKey)
                if (pendingAmount > 0.0) {
                    _toastEvent.emit("💼 $title • ${resolvedSite.name}: ₹${DateUtils.formatInr(pendingAmount)} बाकी सेव ✓")
                } else {
                    _toastEvent.emit("🗑️ $title • ${resolvedSite.name} का अतिरिक्त बाकी हटाया गया")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ पिछला बाकी सेव नहीं हो सका")
            }
        }
    }

    fun togglePreviousMonthSiteSettled(monthKey: String, siteId: String, isSettled: Boolean) {
        if (monthKey.isBlank()) return
        viewModelScope.launch {
            try {
                val sett = settings.value
                val resolvedSite = resolveSiteForRecord(siteId, resolveSitesList(sett))
                val breakdown = computePreviousMonthBreakdown(
                    monthKey = monthKey,
                    att = attendance.value,
                    ot = overtimeRecords.value,
                    adv = advances.value,
                    sett = sett
                )
                val siteEarned = breakdown.siteBalances.firstOrNull { it.siteId == resolvedSite.id }?.totalAmount ?: 0.0
                repository.setPreviousMonthSitePayment(
                    monthKey = monthKey,
                    siteId = resolvedSite.id,
                    paidAmount = if (isSettled) siteEarned else 0.0,
                    isSettled = isSettled
                )
                val title = DateUtils.formatHindiMonthYear(monthKey)
                _toastEvent.emit(
                    if (isSettled) "✅ $title • ${resolvedSite.name} का हिसाब चुकता हुआ"
                    else "💼 $title • ${resolvedSite.name} का बाकी फिर से जोड़ा गया"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ साइट का पिछला हिसाब अपडेट नहीं हो सका")
            }
        }
    }

    fun recordPreviousMonthSitePartialPayment(monthKey: String, siteId: String, paidAmount: Double) {
        if (monthKey.isBlank()) return
        viewModelScope.launch {
            try {
                val sett = settings.value
                val resolvedSite = resolveSiteForRecord(siteId, resolveSitesList(sett))
                val breakdown = computePreviousMonthBreakdown(
                    monthKey = monthKey,
                    att = attendance.value,
                    ot = overtimeRecords.value,
                    adv = advances.value,
                    sett = sett
                )
                val siteEarned = breakdown.siteBalances.firstOrNull { it.siteId == resolvedSite.id }?.totalAmount ?: 0.0
                val cleanPaid = paidAmount.coerceIn(0.0, maxOf(siteEarned, paidAmount))
                val isFullySettled = siteEarned > 0.0 && cleanPaid >= siteEarned
                repository.setPreviousMonthSitePayment(
                    monthKey = monthKey,
                    siteId = resolvedSite.id,
                    paidAmount = cleanPaid,
                    isSettled = isFullySettled
                )
                val remaining = maxOf(0.0, siteEarned - cleanPaid)
                _toastEvent.emit(
                    when {
                        isFullySettled -> "✅ ${resolvedSite.name}: पूरा भुगतान (₹${DateUtils.formatInr(cleanPaid)}) दर्ज"
                        cleanPaid <= 0.0 -> "💼 ${resolvedSite.name} पूरा बाकी में जोड़ा गया"
                        else -> "💵 ${resolvedSite.name}: ₹${DateUtils.formatInr(cleanPaid)} मिला • ₹${DateUtils.formatInr(remaining)} बाकी"
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _toastEvent.emit("⚠️ साइट भुगतान सेव नहीं हो सका")
            }
        }
    }

    fun showMessage(message: String) {
        viewModelScope.launch {
            _toastEvent.emit(message)
        }
    }

    fun initReminderState(context: Context) {
        val appContext = context.applicationContext
        val enabled = DailyReminderScheduler.isEnabled(appContext)
        _reminderEnabled.value = enabled
        _reminderHour.value = DailyReminderScheduler.getReminderHour(appContext)
        _reminderMinute.value = DailyReminderScheduler.getReminderMinute(appContext)
        _reminderScheduleMode.value = if (enabled) {
            DailyReminderScheduler.rescheduleIfEnabled(appContext)
        } else {
            DailyReminderScheduler.ScheduleMode.DISABLED
        }
    }

    fun saveReminderPreferredHour(context: Context, hourOfDay: Int) {
        val appContext = context.applicationContext
        val safeHour = DailyReminderScheduler.normalizeHour(hourOfDay)
        DailyReminderScheduler.savePreferredTimeOnly(appContext, safeHour)
        _reminderHour.value = safeHour
        _reminderMinute.value = DailyReminderScheduler.DEFAULT_MINUTE
    }

    fun refreshReminderSchedule(context: Context) {
        val appContext = context.applicationContext
        val enabled = DailyReminderScheduler.isEnabled(appContext)
        _reminderEnabled.value = enabled
        _reminderHour.value = DailyReminderScheduler.getReminderHour(appContext)
        _reminderMinute.value = DailyReminderScheduler.getReminderMinute(appContext)
        _reminderScheduleMode.value = if (enabled) {
            DailyReminderScheduler.rescheduleIfEnabled(appContext)
        } else {
            DailyReminderScheduler.ScheduleMode.DISABLED
        }
    }

    fun setDailyReminder(
        context: Context,
        enabled: Boolean,
        hourOfDay: Int = _reminderHour.value,
        silent: Boolean = false
    ) {
        val appContext = context.applicationContext
        val safeHour = DailyReminderScheduler.normalizeHour(hourOfDay)
        val mode = DailyReminderScheduler.setReminder(
            context = appContext,
            enabled = enabled,
            hourOfDay = safeHour,
            minute = DailyReminderScheduler.DEFAULT_MINUTE
        )
        _reminderEnabled.value = enabled
        _reminderHour.value = safeHour
        _reminderMinute.value = DailyReminderScheduler.DEFAULT_MINUTE
        _reminderScheduleMode.value = mode

        if (!silent) {
            val timeLabel = if (safeHour == 21) "रात 9:00 बजे" else "रात 8:00 बजे"
            showMessage(
                when {
                    !enabled -> "🔕 दैनिक रिमाइंडर बंद किया गया"
                    mode == DailyReminderScheduler.ScheduleMode.INEXACT_FALLBACK ->
                        "🔔 दैनिक रिमाइंडर चालू ($timeLabel) • सटीक समय के लिए अलार्म अनुमति दें"
                    else -> "🔔 दैनिक रिमाइंडर चालू ($timeLabel)"
                }
            )
        }
    }

    fun initUpdateState(context: Context) {
        val appContext = context.applicationContext
        _autoUpdateCheckEnabled.value = AppUpdateChecker.isAutoCheckEnabled(appContext)
        _updateRepoSlug.value = AppUpdateChecker.getSavedRepoSlug(appContext)
        _installedVersionName.value = AppUpdateChecker.getInstalledVersionName(appContext)
        checkForAppUpdateIfNeeded(appContext)
    }

    fun onAppResumed(context: Context) {
        val appContext = context.applicationContext
        refreshTodayDate()
        if (pendingInstallAfterPermissionGrant && AppUpdateChecker.canRequestPackageInstalls(appContext)) {
            pendingInstallAfterPermissionGrant = false
            installDownloadedUpdate(appContext)
        }
        checkForAppUpdateIfNeeded(appContext)
    }

    fun onNetworkAvailable(context: Context) {
        if (lastUpdateCheckSuccessMs == 0L) {
            checkForAppUpdateIfNeeded(context.applicationContext)
        }
    }

    fun checkForAppUpdateIfNeeded(context: Context) {
        if (!_autoUpdateCheckEnabled.value) return
        if (updateCheckJob?.isActive == true) return
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return

        val now = System.currentTimeMillis()
        val cooldownMs = if (_updateCheckState.value is UpdateCheckState.UpdateAvailable) {
            AUTO_UPDATE_AVAILABLE_RECHECK_MS
        } else {
            AUTO_UPDATE_COOLDOWN_MS
        }
        val shouldCheck = lastUpdateCheckSuccessMs == 0L || (now - lastUpdateCheckSuccessMs) >= cooldownMs
        if (shouldCheck) {
            checkForAppUpdate(context.applicationContext, userInitiated = false)
        }
    }

    fun setAutoUpdateCheckEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        AppUpdateChecker.setAutoCheckEnabled(appContext, enabled)
        _autoUpdateCheckEnabled.value = enabled
        if (enabled) {
            checkForAppUpdateIfNeeded(appContext)
        }
        showMessage(
            if (enabled) "🔄 ऑटो अपडेट चेक चालू किया गया"
            else "⏸️ ऑटो अपडेट चेक बंद किया गया"
        )
    }

    fun saveUpdateRepoSlug(context: Context, rawSlug: String) {
        val appContext = context.applicationContext
        val saved = AppUpdateChecker.saveRepoSlug(appContext, rawSlug)
        _updateRepoSlug.value = saved
        lastUpdateCheckSuccessMs = 0L
        lastAutoPromptedUpdateTag = null
        checkForAppUpdate(appContext, userInitiated = true)
    }

    fun checkForAppUpdate(context: Context, userInitiated: Boolean = true) {
        val appContext = context.applicationContext
        if (!userInitiated && updateCheckJob?.isActive == true) return
        _installedVersionName.value = AppUpdateChecker.getInstalledVersionName(appContext)
        val repoSlug = _updateRepoSlug.value.ifBlank { AppUpdateChecker.getSavedRepoSlug(appContext) }
        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            val previousState = _updateCheckState.value
            if (userInitiated || previousState !is UpdateCheckState.UpdateAvailable) {
                _updateCheckState.value = UpdateCheckState.Checking
            }
            val result = AppUpdateChecker.checkForUpdate(appContext, repoSlug)
            when (result) {
                is UpdateCheckState.UpdateAvailable -> {
                    lastUpdateCheckSuccessMs = System.currentTimeMillis()
                    _updateCheckState.value = result
                    val info = result.releaseInfo
                    val cachedApk = AppUpdateChecker.findCachedApk(
                        context = appContext,
                        versionTag = info.latestTag,
                        expectedSizeBytes = info.apkSizeBytes
                    )
                    if (cachedApk != null && _updateDownloadState.value !is UpdateDownloadState.Downloading) {
                        _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(
                            apkFile = cachedApk,
                            versionTag = info.latestTag
                        )
                    }
                    if (userInitiated || lastAutoPromptedUpdateTag != info.latestTag) {
                        lastAutoPromptedUpdateTag = info.latestTag
                        showUpdateDialog.value = true
                    }
                }
                is UpdateCheckState.UpToDate -> {
                    lastUpdateCheckSuccessMs = System.currentTimeMillis()
                    _updateCheckState.value = result
                    if (userInitiated) {
                        _toastEvent.emit("✅ आपका ऐप पहले से अपडेट है (v${result.currentVersion})")
                    }
                }
                is UpdateCheckState.Error -> {
                    if (previousState is UpdateCheckState.UpdateAvailable && !userInitiated) {
                        _updateCheckState.value = previousState
                    } else {
                        _updateCheckState.value = result
                    }
                    if (userInitiated) {
                        _toastEvent.emit("⚠️ ${result.message}")
                    }
                }
                else -> Unit
            }
        }
    }

    fun startInAppUpdateDownload(context: Context, releaseInfo: AppReleaseInfo) {
        val appContext = context.applicationContext
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        if (!releaseInfo.hasDirectApk) {
            _updateDownloadState.value = UpdateDownloadState.Error("इस रिलीज़ में सीधा APK फ़ाइल लिंक नहीं मिला")
            showMessage("⚠️ इस रिलीज़ में APK फ़ाइल नहीं मिली")
            return
        }

        // If this exact version APK is already cached, jump straight to 1-click install
        val cachedApk = AppUpdateChecker.findCachedApk(
            context = appContext,
            versionTag = releaseInfo.latestTag,
            expectedSizeBytes = releaseInfo.apkSizeBytes
        )
        if (cachedApk != null) {
            _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(
                apkFile = cachedApk,
                versionTag = releaseInfo.latestTag
            )
            installDownloadedUpdate(appContext)
            return
        }

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateDownloadState.value = UpdateDownloadState.Downloading(0, 0L, releaseInfo.apkSizeBytes)
            val result = AppUpdateChecker.downloadApkWithProgress(
                context = appContext,
                downloadUrl = releaseInfo.downloadUrl,
                versionTag = releaseInfo.latestTag
            ) { percent, downloadedBytes, totalBytes ->
                _updateDownloadState.value = UpdateDownloadState.Downloading(
                    percent = percent,
                    downloadedBytes = downloadedBytes,
                    totalBytes = if (totalBytes > 0L) totalBytes else releaseInfo.apkSizeBytes
                )
            }
            result.onSuccess { apkFile ->
                _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(
                    apkFile = apkFile,
                    versionTag = releaseInfo.latestTag
                )
                installDownloadedUpdate(appContext)
            }.onFailure { err ->
                if (err is CancellationException) {
                    _updateDownloadState.value = UpdateDownloadState.Idle
                    throw err
                }
                val msg = err.message?.ifBlank { "डाउनलोड विफल रहा" } ?: "डाउनलोड विफल रहा"
                _updateDownloadState.value = UpdateDownloadState.Error(msg)
                showMessage("⚠️ अपडेट डाउनलोड नहीं हो सका: $msg")
            }
        }
    }

    fun cancelInAppUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        pendingInstallAfterPermissionGrant = false
        _updateDownloadState.value = UpdateDownloadState.Idle
        showMessage("अपडेट डाउनलोड रद्द किया गया")
    }

    fun installDownloadedUpdate(context: Context) {
        val ready = _updateDownloadState.value as? UpdateDownloadState.ReadyToInstall ?: return
        if (!ready.apkFile.exists()) {
            pendingInstallAfterPermissionGrant = false
            _updateDownloadState.value = UpdateDownloadState.Error("डाउनलोड की गई APK फ़ाइल नहीं मिली, दोबारा डाउनलोड करें")
            return
        }
        try {
            val started = AppUpdateChecker.launchApkInstaller(context.applicationContext, ready.apkFile)
            if (!started) {
                pendingInstallAfterPermissionGrant = true
                showMessage("📲 'Install unknown apps' चालू करें — वापस आते ही इंस्टॉल अपने आप शुरू हो जाएगा")
            } else {
                pendingInstallAfterPermissionGrant = false
            }
        } catch (_: Exception) {
            pendingInstallAfterPermissionGrant = false
            showMessage("⚠️ इंस्टॉलर खुल नहीं सका, कृपया फिर से प्रयास करें")
        }
    }

    fun buildMonthlySlipData(
        monthKey: String,
        siteOrCompany: String = "",
        extraWorkBonus: Double = 0.0,
        extraWorkNote: String = ""
    ): MonthlySlipData {
        val currentAtt = attendance.value
        val currentOtRecs = overtimeRecords.value
        val currentOt = otHours.value
        val currentAdv = advances.value
        val currentSett = settings.value
        val profile = currentUser.value

        val stats = calculateMonthlyStats(
            monthKey = monthKey,
            att = currentAtt,
            ot = currentOtRecs,
            adv = currentAdv,
            sett = currentSett
        )

        val monthAdvances = currentAdv.filter { it.dateKey.startsWith(monthKey) }
        val allDates = (currentAtt.keys + currentOt.keys)
            .filter { it.startsWith(monthKey) }
            .distinct()
            .sorted()

        val dailyRows = allDates.map { dateKey ->
            val rec = currentAtt[dateKey]
            val ot = currentOt[dateKey] ?: 0f
            val parsedDate = DateUtils.parseDateKey(dateKey)
            val dateFormatted = if (parsedDate != null) DateUtils.formatHindiDate(parsedDate) else dateKey
            val dayShort = if (parsedDate != null) {
                DateUtils.HINDI_DAYS[parsedDate.dayOfWeek.value - 1]
            } else ""
            MonthlySlipDailyRow(
                dateKey = dateKey,
                dateFormatted = dateFormatted,
                dayShort = dayShort,
                statusCode = rec?.status?.shortCode ?: "-",
                statusLabel = rec?.status?.labelHindi ?: "",
                otHours = ot,
                note = rec?.note ?: ""
            )
        }

        val resolvedSite = siteOrCompany.trim().ifBlank {
            if (currentSett.sites.isNotEmpty()) getActiveSite(currentSett).name else ""
        }

        return MonthlySlipData(
            monthKey = monthKey,
            monthTitle = DateUtils.formatHindiMonthYear(monthKey),
            employeeName = profile?.name?.ifBlank { "हाजिरी यूजर" } ?: "हाजिरी यूजर",
            employeePhone = profile?.phone ?: "",
            employeeEmail = profile?.email ?: "",
            siteOrCompany = resolvedSite,
            extraWorkBonus = maxOf(0.0, extraWorkBonus),
            extraWorkNote = extraWorkNote.trim(),
            settings = currentSett,
            stats = stats,
            advances = monthAdvances,
            dailyRows = dailyRows
        )
    }

    fun buildExpenseReportData(monthKey: String): ExpenseReportPdfData {
        val profile = currentUser.value
        val stats = calculateMonthlyStats(
            monthKey = monthKey,
            att = attendance.value,
            ot = overtimeRecords.value,
            adv = advances.value,
            sett = settings.value
        )
        val summary = calculateExpenseSummary(
            monthKey = monthKey,
            allExpenses = expenses.value,
            monthStats = stats
        )
        return ExpenseReportPdfData(
            userName = profile?.name?.ifBlank { "हाजिरी यूजर" } ?: "हाजिरी यूजर",
            userPhone = profile?.phone ?: "",
            userEmail = profile?.email ?: "",
            summary = summary
        )
    }

    companion object {
        private const val TAG = "HajiriVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        private const val AUTO_UPDATE_COOLDOWN_MS = 15L * 60L * 1000L
        private const val AUTO_UPDATE_AVAILABLE_RECHECK_MS = 30L * 60L * 1000L

        fun calculateExpenseSummary(
            monthKey: String,
            allExpenses: List<ExpenseRecord>,
            monthStats: MonthlyStats
        ): ExpenseMonthSummary {
            val monthEntries = allExpenses
                .filter { it.dateKey.startsWith(monthKey) }
                .sortedWith(
                    compareByDescending<ExpenseRecord> { it.dateKey }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
            val totalExpense = monthEntries.sumOf { maxOf(0.0, it.amount) }
            val monthlyIncome = maxOf(0.0, monthStats.baseEarnings + monthStats.otEarnings)
            val netSavings = monthlyIncome - totalExpense

            val grouped = monthEntries.groupBy { ExpenseCategory.fromId(it.category) }
            val breakdowns = ExpenseCategory.entries.map { cat ->
                val list = grouped[cat].orEmpty()
                val catTotal = list.sumOf { maxOf(0.0, it.amount) }
                val pct = if (totalExpense > 0.0) (catTotal / totalExpense).toFloat().coerceIn(0f, 1f) else 0f
                CategoryExpenseBreakdown(
                    category = cat,
                    totalAmount = catTotal,
                    count = list.size,
                    percentage = pct
                )
            }.sortedByDescending { it.totalAmount }

            return ExpenseMonthSummary(
                monthKey = monthKey,
                monthTitle = DateUtils.formatHindiMonthYear(monthKey),
                totalExpense = totalExpense,
                monthlyIncome = monthlyIncome,
                netSavings = netSavings,
                entries = monthEntries,
                categoryBreakdowns = breakdowns
            )
        }

        fun resolveSitesListStatic(sett: UserSettings): List<WorkSite> {
            return if (sett.sites.isNotEmpty()) {
                sett.sites
            } else {
                listOf(
                    WorkSite(
                        id = "default",
                        name = "मुख्य काम",
                        wageMode = sett.wageMode,
                        salary = sett.salary,
                        dailyWage = sett.dailyWage,
                        otRate = sett.otRate,
                        workDays = sett.workDays
                    )
                )
            }
        }

        private fun matchSite(siteId: String, sett: UserSettings): WorkSite? {
            if (sett.sites.isEmpty()) return null
            if (siteId.isNotBlank()) {
                sett.sites.firstOrNull { it.id == siteId }?.let { return it }
            }
            return sett.sites.firstOrNull { it.id == "default" } ?: sett.sites.firstOrNull()
        }

        private fun effectiveWorkDaysFor(monthKey: String, siteId: String, sett: UserSettings): Int {
            val daysInMonth = runCatching { YearMonth.parse(monthKey).lengthOfMonth() }.getOrDefault(30)
            val matched = matchSite(siteId, sett)
            val configuredWorkDays = matched?.workDays ?: sett.workDays
            return if (configuredWorkDays in 1..31 && configuredWorkDays != 26) {
                configuredWorkDays
            } else {
                daysInMonth
            }
        }

        private fun perDayForSite(monthKey: String, siteId: String, sett: UserSettings): Double {
            val matched = matchSite(siteId, sett)
            val workDays = effectiveWorkDaysFor(monthKey, siteId, sett)
            val mode = WageMode.fromId(matched?.wageMode ?: sett.wageMode)
            val daily = matched?.dailyWage ?: sett.dailyWage
            val monthly = matched?.salary ?: sett.salary
            return when (mode) {
                WageMode.DAILY -> daily
                WageMode.MONTHLY -> if (monthly > 0) monthly / workDays else 0.0
            }
        }

        private fun otRateForSite(siteId: String, sett: UserSettings): Double {
            val matched = matchSite(siteId, sett)
            return matched?.otRate ?: sett.otRate
        }

        fun calculateSingleMonthRawNet(
            monthKey: String,
            att: Map<String, AttendanceRecord>,
            ot: Map<String, OvertimeRecord>,
            adv: List<AdvanceRecord>,
            sett: UserSettings
        ): Double {
            var baseEarnings = 0.0
            var otEarnings = 0.0
            var totalAdv = 0.0

            att.forEach { (k, v) ->
                if (k.startsWith(monthKey)) {
                    val dayRate = perDayForSite(monthKey, v.siteId, sett)
                    when (v.status) {
                        AttendanceStatus.PRESENT -> baseEarnings += dayRate
                        AttendanceStatus.HALF -> baseEarnings += (dayRate / 2.0)
                        else -> Unit
                    }
                }
            }
            ot.forEach { (k, rec) ->
                if (k.startsWith(monthKey)) {
                    otEarnings += rec.hours * otRateForSite(rec.siteId, sett)
                }
            }
            adv.forEach {
                if (it.dateKey.startsWith(monthKey)) totalAdv += it.amount
            }

            return maxOf(0.0, baseEarnings + otEarnings - totalAdv)
        }

        fun calculateMonthlyStats(
            monthKey: String,
            att: Map<String, AttendanceRecord>,
            ot: Map<String, OvertimeRecord>,
            adv: List<AdvanceRecord>,
            sett: UserSettings
        ): MonthlyStats {
            val sitesList = resolveSitesListStatic(sett)
            val defaultSiteId = sitesList.firstOrNull { it.id == "default" }?.id ?: sitesList.first().id

            class SiteMutableAcc {
                var p = 0
                var a = 0
                var h = 0
                var l = 0
                var otHours = 0f
                var baseEarnings = 0.0
                var otEarnings = 0.0
                var advance = 0.0
            }

            val siteAccMap = linkedMapOf<String, SiteMutableAcc>().apply {
                sitesList.forEach { put(it.id, SiteMutableAcc()) }
            }

            fun accFor(rawSiteId: String): Pair<String, SiteMutableAcc> {
                val resolvedId = if (rawSiteId.isNotBlank() && siteAccMap.containsKey(rawSiteId)) {
                    rawSiteId
                } else {
                    defaultSiteId
                }
                return resolvedId to siteAccMap.getOrPut(resolvedId) { SiteMutableAcc() }
            }

            var p = 0
            var a = 0
            var h = 0
            var l = 0
            var baseEarnings = 0.0
            var totalOt = 0f
            var otEarnings = 0.0
            var totalAdv = 0.0

            att.forEach { (k, v) ->
                if (k.startsWith(monthKey)) {
                    val (resolvedSiteId, siteAcc) = accFor(v.siteId)
                    val dayRate = perDayForSite(monthKey, resolvedSiteId, sett)
                    when (v.status) {
                        AttendanceStatus.PRESENT -> {
                            p++
                            siteAcc.p++
                            baseEarnings += dayRate
                            siteAcc.baseEarnings += dayRate
                        }
                        AttendanceStatus.ABSENT -> {
                            a++
                            siteAcc.a++
                        }
                        AttendanceStatus.HALF -> {
                            h++
                            siteAcc.h++
                            baseEarnings += (dayRate / 2.0)
                            siteAcc.baseEarnings += (dayRate / 2.0)
                        }
                        AttendanceStatus.LEAVE -> {
                            l++
                            siteAcc.l++
                        }
                    }
                }
            }

            ot.forEach { (k, rec) ->
                if (k.startsWith(monthKey)) {
                    val (resolvedSiteId, siteAcc) = accFor(rec.siteId)
                    val earned = rec.hours * otRateForSite(resolvedSiteId, sett)
                    totalOt += rec.hours.toFloat()
                    otEarnings += earned
                    siteAcc.otHours += rec.hours.toFloat()
                    siteAcc.otEarnings += earned
                }
            }

            adv.forEach {
                if (it.dateKey.startsWith(monthKey)) {
                    totalAdv += it.amount
                    val (_, siteAcc) = accFor(it.siteId)
                    siteAcc.advance += it.amount
                }
            }

            // Cumulative unpaid balance chain across all prior months (< monthKey)
            val targetYm = runCatching { YearMonth.parse(monthKey) }.getOrNull()
            val candidateMonths = mutableSetOf<String>()
            if (targetYm != null) {
                for (offset in 1..24) {
                    candidateMonths.add(targetYm.minusMonths(offset.toLong()).toString())
                }
            }
            att.keys.mapNotNull { it.takeIf { k -> k.length >= 7 }?.substring(0, 7) }
                .filter { it < monthKey }
                .forEach { candidateMonths.add(it) }
            ot.keys.mapNotNull { it.takeIf { k -> k.length >= 7 }?.substring(0, 7) }
                .filter { it < monthKey }
                .forEach { candidateMonths.add(it) }
            adv.mapNotNull { it.dateKey.takeIf { k -> k.length >= 7 }?.substring(0, 7) }
                .filter { it < monthKey }
                .forEach { candidateMonths.add(it) }
            sett.monthPayments.keys.forEach { key ->
                val extracted = extractMonthKeyFromPaymentKey(key)
                if (extracted != null && extracted < monthKey) {
                    candidateMonths.add(extracted)
                }
            }

            var cumulativeCarryForward = 0.0
            var pendingMonthsCount = 0
            val pendingBySiteId = linkedMapOf<String, Double>()
            candidateMonths.forEach { priorMonth ->
                val bd = computePreviousMonthBreakdown(priorMonth, att, ot, adv, sett)
                if (bd.remaining > 0.01) {
                    cumulativeCarryForward += bd.remaining
                    pendingMonthsCount++
                    bd.siteBalances.forEach { sb ->
                        if (sb.remainingAmount > 0.01) {
                            pendingBySiteId[sb.siteId] = (pendingBySiteId[sb.siteId] ?: 0.0) + sb.remainingAmount
                        }
                    }
                }
            }

            val siteBreakdowns = sitesList.mapIndexed { idx, site ->
                val acc = siteAccMap[site.id] ?: SiteMutableAcc()
                val grossSiteEarnings = acc.baseEarnings + acc.otEarnings
                val sitePrevPending = pendingBySiteId[site.id] ?: 0.0
                SiteMonthlyBreakdown(
                    siteId = site.id,
                    siteName = site.name,
                    colorIndex = idx,
                    presentDays = acc.p,
                    absentDays = acc.a,
                    halfDays = acc.h,
                    leaveDays = acc.l,
                    otHours = acc.otHours,
                    baseEarnings = acc.baseEarnings,
                    otEarnings = acc.otEarnings,
                    totalEarnings = grossSiteEarnings,
                    advanceAmount = acc.advance,
                    previousPendingAmount = sitePrevPending,
                    netEarnings = maxOf(0.0, grossSiteEarnings - acc.advance + sitePrevPending),
                    workedDays = acc.p + (acc.h * 0.5f)
                )
            }

            val perDayRate = perDayForSite(monthKey, sett.activeSiteId, sett)
            val effectiveWorkDays = effectiveWorkDaysFor(monthKey, sett.activeSiteId, sett)

            val aggregatedSitePendingList = sitesList.mapIndexedNotNull { idx, site ->
                val rem = pendingBySiteId[site.id] ?: 0.0
                if (rem > 0.01) {
                    com.example.hajiri.model.PreviousMonthSiteBalance(
                        siteId = site.id,
                        siteName = site.name,
                        colorIndex = idx,
                        remainingAmount = rem
                    )
                } else null
            }

            val prevYearMonth = targetYm?.minusMonths(1)
            val prevMonthKey = prevYearMonth?.toString() ?: ""
            val prevMonthTitle = if (prevYearMonth != null) DateUtils.formatHindiMonthYear(prevYearMonth) else ""
            val prevBd = if (prevMonthKey.isNotBlank()) {
                computePreviousMonthBreakdown(prevMonthKey, att, ot, adv, sett)
            } else null

            val prevEarnedBalance = prevBd?.earned ?: 0.0
            val prevPaidAmount = prevBd?.paid ?: 0.0
            val prevRemaining = prevBd?.remaining ?: 0.0
            val isPrevSettled = prevBd?.isReceived ?: false

            val netTakeHome = maxOf(0.0, baseEarnings + otEarnings - totalAdv + cumulativeCarryForward)
            val workedDays = p + (h * 0.5f)

            // महीने के कुल दिनों (28/29/30/31 या कस्टम कार्यदिवस) के आधार पर सटीक उपस्थिति प्रतिशत
            val pct = if (effectiveWorkDays > 0) {
                ((workedDays / effectiveWorkDays) * 100).toInt().coerceIn(0, 100)
            } else 0

            return MonthlyStats(
                yearMonth = monthKey,
                presentDays = p,
                absentDays = a,
                halfDays = h,
                leaveDays = l,
                totalOtHours = totalOt,
                totalAdvance = totalAdv,
                baseEarnings = baseEarnings,
                otEarnings = otEarnings,
                perDayRate = perDayRate,
                previousMonthKey = prevMonthKey,
                previousMonthTitle = prevMonthTitle,
                previousMonthRawBalance = prevRemaining,
                previousMonthPaidAmount = prevPaidAmount,
                previousMonthsPendingCount = pendingMonthsCount,
                isPreviousMonthReceived = if (prevEarnedBalance > 0.0) isPrevSettled else cumulativeCarryForward <= 0.01,
                carryForwardAdded = cumulativeCarryForward,
                netTakeHome = netTakeHome,
                attendancePercentage = pct,
                workedDays = workedDays,
                siteBreakdowns = siteBreakdowns,
                previousPendingSiteBalances = aggregatedSitePendingList
            )
        }

        private data class MonthBalanceBreakdownResult(
            val earned: Double,
            val paid: Double,
            val remaining: Double,
            val isReceived: Boolean,
            val siteBalances: List<com.example.hajiri.model.PreviousMonthSiteBalance>
        )

        private val MONTH_KEY_REGEX = Regex("""^\d{4}-\d{2}$""")

        private fun extractMonthKeyFromPaymentKey(key: String): String? {
            return when {
                key.startsWith("due@") -> {
                    val m = key.removePrefix("due@").take(7)
                    m.takeIf { MONTH_KEY_REGEX.matches(it) }
                }
                key.length >= 7 -> {
                    val m = key.take(7)
                    m.takeIf { MONTH_KEY_REGEX.matches(it) && (key.length == 7 || key[7] == '@') }
                }
                else -> null
            }
        }

        private fun computePreviousMonthBreakdown(
            monthKey: String,
            att: Map<String, AttendanceRecord>,
            ot: Map<String, OvertimeRecord>,
            adv: List<AdvanceRecord>,
            sett: UserSettings
        ): MonthBalanceBreakdownResult {
            val sitesList = resolveSitesListStatic(sett)
            val defaultSiteId = sitesList.firstOrNull { it.id == "default" }?.id ?: sitesList.first().id

            fun resolveSid(rawId: String): String {
                return if (rawId.isNotBlank() && sitesList.any { it.id == rawId }) rawId else defaultSiteId
            }

            val siteBaseMap = linkedMapOf<String, Double>()
            val siteOtMap = linkedMapOf<String, Double>()
            val siteAdvMap = linkedMapOf<String, Double>()
            val manualDueMap = linkedMapOf<String, Double>()
            sitesList.forEach {
                siteBaseMap[it.id] = 0.0
                siteOtMap[it.id] = 0.0
                siteAdvMap[it.id] = 0.0
                manualDueMap[it.id] = 0.0
            }

            att.forEach { (k, v) ->
                if (k.startsWith(monthKey)) {
                    val sid = resolveSid(v.siteId)
                    val dayRate = perDayForSite(monthKey, sid, sett)
                    when (v.status) {
                        AttendanceStatus.PRESENT -> siteBaseMap[sid] = (siteBaseMap[sid] ?: 0.0) + dayRate
                        AttendanceStatus.HALF -> siteBaseMap[sid] = (siteBaseMap[sid] ?: 0.0) + (dayRate / 2.0)
                        else -> Unit
                    }
                }
            }
            ot.forEach { (k, rec) ->
                if (k.startsWith(monthKey)) {
                    val sid = resolveSid(rec.siteId)
                    val earnedOt = rec.hours * otRateForSite(sid, sett)
                    siteOtMap[sid] = (siteOtMap[sid] ?: 0.0) + earnedOt
                }
            }
            adv.forEach {
                if (it.dateKey.startsWith(monthKey)) {
                    val sid = resolveSid(it.siteId)
                    siteAdvMap[sid] = (siteAdvMap[sid] ?: 0.0) + it.amount
                }
            }

            sett.monthPayments.forEach { (k, v) ->
                if (k.startsWith("due@$monthKey@") && v > 0.0) {
                    val sid = resolveSid(k.removePrefix("due@$monthKey@"))
                    manualDueMap[sid] = (manualDueMap[sid] ?: 0.0) + v
                }
            }

            val autoRawTotal = maxOf(
                0.0,
                siteBaseMap.values.sum() + siteOtMap.values.sum() - siteAdvMap.values.sum()
            )
            val siteAutoMap = sitesList.associate { s ->
                s.id to maxOf(0.0, (siteBaseMap[s.id] ?: 0.0) + (siteOtMap[s.id] ?: 0.0) - (siteAdvMap[s.id] ?: 0.0))
            }
            val siteTotalsMap = sitesList.associate { s ->
                s.id to ((siteAutoMap[s.id] ?: 0.0) + (manualDueMap[s.id] ?: 0.0))
            }
            val manualSum = manualDueMap.values.sum()
            val totalEarned = autoRawTotal + manualSum

            val isMonthSettled = monthKey in sett.settledMonths
            val hasPerSitePaymentOverrides = !isMonthSettled && (
                sett.settledMonths.any { it.startsWith("$monthKey@") } ||
                    sett.monthPayments.keys.any { it.startsWith("$monthKey@") }
                )

            if (isMonthSettled) {
                val siteRows = sitesList.mapIndexedNotNull { idx, site ->
                    val autoEarn = siteAutoMap[site.id] ?: 0.0
                    val manualAmt = manualDueMap[site.id] ?: 0.0
                    val sTotal = autoEarn + manualAmt
                    if (sTotal > 0.0) {
                        com.example.hajiri.model.PreviousMonthSiteBalance(
                            siteId = site.id,
                            siteName = site.name,
                            colorIndex = idx,
                            autoEarnings = autoEarn,
                            manualPendingAmount = manualAmt,
                            totalAmount = sTotal,
                            paidAmount = sTotal,
                            remainingAmount = 0.0,
                            isSettled = true
                        )
                    } else null
                }
                return MonthBalanceBreakdownResult(
                    earned = totalEarned,
                    paid = totalEarned,
                    remaining = 0.0,
                    isReceived = totalEarned > 0.0,
                    siteBalances = siteRows
                )
            }

            if (hasPerSitePaymentOverrides) {
                val siteRows = sitesList.mapIndexedNotNull { idx, site ->
                    val autoEarn = siteAutoMap[site.id] ?: 0.0
                    val manualAmt = manualDueMap[site.id] ?: 0.0
                    val sTotal = autoEarn + manualAmt
                    if (sTotal > 0.0) {
                        val spKey = "$monthKey@${site.id}"
                        val isSiteSettled = spKey in sett.settledMonths
                        val sPaid = if (isSiteSettled) sTotal else (sett.monthPayments[spKey] ?: 0.0).coerceIn(0.0, sTotal)
                        val sRem = maxOf(0.0, sTotal - sPaid)
                        com.example.hajiri.model.PreviousMonthSiteBalance(
                            siteId = site.id,
                            siteName = site.name,
                            colorIndex = idx,
                            autoEarnings = autoEarn,
                            manualPendingAmount = manualAmt,
                            totalAmount = sTotal,
                            paidAmount = sPaid,
                            remainingAmount = sRem,
                            isSettled = sTotal > 0.0 && sRem <= 0.01
                        )
                    } else null
                }
                val sumEarned = siteRows.sumOf { it.totalAmount }
                val sumPaid = siteRows.sumOf { it.paidAmount }
                val sumRem = siteRows.sumOf { it.remainingAmount }
                return MonthBalanceBreakdownResult(
                    earned = sumEarned,
                    paid = sumPaid,
                    remaining = sumRem,
                    isReceived = sumEarned > 0.0 && sumRem <= 0.01,
                    siteBalances = siteRows
                )
            }

            // Standard month-level partial or unpaid balance
            val monthPaid = (sett.monthPayments[monthKey] ?: 0.0).coerceIn(0.0, totalEarned)
            val monthRem = maxOf(0.0, totalEarned - monthPaid)
            val sumSiteTotals = siteTotalsMap.values.sum()
            val siteRows = sitesList.mapIndexedNotNull { idx, site ->
                val autoEarn = siteAutoMap[site.id] ?: 0.0
                val manualAmt = manualDueMap[site.id] ?: 0.0
                val sTotal = autoEarn + manualAmt
                if (sTotal > 0.0) {
                    val sPaid = if (sumSiteTotals > 0.0 && monthPaid > 0.0) {
                        ((sTotal / sumSiteTotals) * monthPaid).coerceIn(0.0, sTotal)
                    } else 0.0
                    val sRem = maxOf(0.0, sTotal - sPaid)
                    com.example.hajiri.model.PreviousMonthSiteBalance(
                        siteId = site.id,
                        siteName = site.name,
                        colorIndex = idx,
                        autoEarnings = autoEarn,
                        manualPendingAmount = manualAmt,
                        totalAmount = sTotal,
                        paidAmount = sPaid,
                        remainingAmount = sRem,
                        isSettled = sTotal > 0.0 && sRem <= 0.01
                    )
                } else null
            }

            return MonthBalanceBreakdownResult(
                earned = totalEarned,
                paid = monthPaid,
                remaining = monthRem,
                isReceived = totalEarned > 0.0 && monthRem <= 0.01,
                siteBalances = siteRows
            )
        }
    }
}
