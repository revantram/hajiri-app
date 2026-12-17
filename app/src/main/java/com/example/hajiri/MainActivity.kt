package com.example.hajiri

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hajiri.data.HajiriRepository
import com.example.hajiri.data.authStateFlow
import com.example.hajiri.data.signOutFromGoogle
import com.example.hajiri.model.AppThemeStyle
import com.example.hajiri.model.WageMode
import com.example.hajiri.ui.components.AddAdvanceDialog
import com.example.hajiri.ui.components.AppUpdateDialog
import com.example.hajiri.ui.components.CalendarDayDialog
import com.example.hajiri.ui.components.LiquidGlassAmbientBackdrop
import com.example.hajiri.ui.components.PreviousBalanceDialog
import com.example.hajiri.ui.components.PhoneProfileDialog
import com.example.hajiri.ui.components.SalaryDialog
import com.example.hajiri.ui.components.ThemePickerDialog
import com.example.hajiri.ui.components.WorkDaysDialog
import com.example.hajiri.ui.components.WorkSitesDialog
import com.example.hajiri.ui.screens.AuthScreen
import com.example.hajiri.ui.screens.ExpenseScreen
import com.example.hajiri.ui.screens.HistoryScreen
import com.example.hajiri.ui.screens.HomeScreen
import com.example.hajiri.ui.screens.ReportsScreen
import com.example.hajiri.ui.screens.SettingsScreen
import com.example.hajiri.ui.screens.TransactionsScreen
import com.example.hajiri.ui.theme.HajiriTheme
import com.example.hajiri.ui.theme.LocalHajiriPalette
import com.example.hajiri.util.DailyReminderScheduler
import com.example.hajiri.util.NetworkConnectivityObserver
import com.example.hajiri.util.ThemePreferences
import com.example.hajiri.viewmodel.HajiriTab
import com.example.hajiri.viewmodel.HajiriViewModel
import com.example.hajiri.widget.HajiriWidgetManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings

class MainActivity : ComponentActivity() {
    private val openHomeTrigger = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeReminderIntent(intent)

        val initialTheme = ThemePreferences.getSavedTheme(this)
        if (initialTheme == AppThemeStyle.OLED_BLACK) {
            window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        }

        setContent {
            AppContent(
                initialTheme = initialTheme,
                openHomeTrigger = openHomeTrigger.intValue
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeReminderIntent(intent)
    }

    private fun consumeReminderIntent(launchIntent: Intent?) {
        if (launchIntent?.getBooleanExtra(DailyReminderScheduler.EXTRA_OPEN_HOME_ATTENDANCE, false) == true) {
            launchIntent.removeExtra(DailyReminderScheduler.EXTRA_OPEN_HOME_ATTENDANCE)
            openHomeTrigger.intValue += 1
        }
    }
}

@Composable
fun AppContent(
    initialTheme: AppThemeStyle = AppThemeStyle.LIQUID_LIGHT,
    openHomeTrigger: Int = 0
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var activeTheme by remember { mutableStateOf(initialTheme) }

    val user = currentUser
    if (user == null) {
        HajiriTheme(themeStyle = activeTheme) {
            AuthScreen(
                onAuthSuccess = { /* authStateFlow updates automatically */ }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: HajiriViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId).apply {
                            runCatching {
                                firestoreSettings = firestoreSettings {
                                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                                }
                            }
                        }
                        val connectivityObserver = NetworkConnectivityObserver(app)
                        HajiriViewModel(
                            repository = HajiriRepository(db, auth),
                            currentUserId = uid,
                            isOnlineFlow = connectivityObserver.isOnlineFlow
                        )
                    }
                }
            )

            LaunchedEffect(uid) {
                viewModel.syncGoogleProfileIfNeeded(
                    name = user.displayName ?: "हाजिरी यूजर",
                    email = user.email ?: ""
                )
                viewModel.initUpdateState(context)
                viewModel.initReminderState(context)
            }

            val settings by viewModel.settings.collectAsState()
            LaunchedEffect(settings.id, settings.themeStyle) {
                if (settings.id.isNotBlank()) {
                    val remoteTheme = AppThemeStyle.fromId(settings.themeStyle)
                    if (activeTheme != remoteTheme) {
                        activeTheme = remoteTheme
                        ThemePreferences.saveTheme(context, remoteTheme)
                    }
                }
            }

            HajiriTheme(themeStyle = activeTheme) {
                MainApp(
                    viewModel = viewModel,
                    googleEmail = user.email ?: "",
                    activeTheme = activeTheme,
                    onSelectTheme = { chosen ->
                        activeTheme = chosen
                        ThemePreferences.saveTheme(context, chosen)
                        viewModel.updateThemeStyle(chosen)
                    },
                    openHomeTrigger = openHomeTrigger,
                    onSignOut = {
                        DailyReminderScheduler.clearTodayAttendanceStatus(context)
                        signOutFromGoogle(credentialManager, scope)
                    }
                )
            }
        }
    }
}

@Composable
fun MainApp(
    viewModel: HajiriViewModel,
    googleEmail: String,
    activeTheme: AppThemeStyle,
    onSelectTheme: (AppThemeStyle) -> Unit,
    openHomeTrigger: Int = 0,
    onSignOut: () -> Unit
) {
    val palette = LocalHajiriPalette.current
    val currentTab by viewModel.currentTab.collectAsState()
    val showHistoryScreen by viewModel.showHistoryScreen.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val attendance by viewModel.attendance.collectAsState()
    val otHours by viewModel.otHours.collectAsState()
    val homeStats by viewModel.homeStats.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val syncError by viewModel.syncError.collectAsState()
    val selectedCalendarDateKey by viewModel.selectedCalendarDateKey.collectAsState()

    val showSalary by viewModel.showSalaryDialog.collectAsState()
    val showWorkDays by viewModel.showWorkDaysDialog.collectAsState()
    val showAdvance by viewModel.showAdvanceDialog.collectAsState()
    val showProfile by viewModel.showProfileDialog.collectAsState()
    val showTheme by viewModel.showThemeDialog.collectAsState()
    val showUpdate by viewModel.showUpdateDialog.collectAsState()
    val showPrevBalance by viewModel.showPrevBalanceDialog.collectAsState()
    val prevBalanceOpenAddForm by viewModel.prevBalanceOpenAddForm.collectAsState()
    val showSites by viewModel.showSitesDialog.collectAsState()
    val previousMonthsSummary by viewModel.previousMonthsSummary.collectAsState()
    val autoUpdateEnabled by viewModel.autoUpdateCheckEnabled.collectAsState()
    val installedVersion by viewModel.installedVersionName.collectAsState()
    val updateRepoSlug by viewModel.updateRepoSlug.collectAsState()
    val updateState by viewModel.updateCheckState.collectAsState()
    val updateDownloadState by viewModel.updateDownloadState.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val activeSite = viewModel.getActiveSite(settings)
    val todayKey by viewModel.todayKeyState.collectAsState()
    val todayRecord = attendance[todayKey]

    val isOnline by viewModel.isOnline.collectAsState()

    DisposableEffect(lifecycleOwner, viewModel, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isOnline) {
        if (isOnline) {
            viewModel.onNetworkAvailable(context)
        }
    }

    LaunchedEffect(openHomeTrigger) {
        if (openHomeTrigger > 0) {
            viewModel.closeHistoryScreen()
            viewModel.setTab(HajiriTab.HOME)
            viewModel.refreshTodayDate()
        }
    }

    LaunchedEffect(todayKey, homeStats, todayRecord, activeSite.id, activeSite.name) {
        DailyReminderScheduler.recordTodayAttendanceStatus(context, todayKey, todayRecord != null)
        HajiriWidgetManager.syncFromApp(
            context = context,
            todayKey = todayKey,
            todayStatus = todayRecord?.status,
            totalMonthlyEarnings = homeStats.baseEarnings + homeStats.otEarnings,
            workedDays = homeStats.workedDays,
            activeSiteId = activeSite.id,
            activeSiteName = activeSite.name,
            isSignedIn = true
        )
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(syncError) {
        if (!syncError.isNullOrBlank()) {
            snackbarHostState.showSnackbar("⚠️ $syncError")
            viewModel.dismissSyncError()
        }
    }

    // Android back navigation: close History overlay first, or return to Home tab
    BackHandler(enabled = showHistoryScreen || currentTab != HajiriTab.HOME) {
        if (showHistoryScreen) {
            viewModel.closeHistoryScreen()
        } else {
            viewModel.setTab(HajiriTab.HOME)
        }
    }

    // Ethereal iPhone Liquid Glass Iridescent Ambient Backdrop with Soft Blurred Orbs
    LiquidGlassAmbientBackdrop {
        Scaffold(
            contentWindowInsets = WindowInsets.systemBars,
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 95.dp)
                )
            },
            bottomBar = {
                FloatingLiquidDock(
                    selectedTab = currentTab,
                    onTabSelected = { viewModel.setTab(it) }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                if (showHistoryScreen) {
                    HistoryScreen(viewModel = viewModel)
                } else {
                    when (currentTab) {
                        HajiriTab.HOME -> HomeScreen(viewModel = viewModel)
                        HajiriTab.EXPENSE -> ExpenseScreen(viewModel = viewModel)
                        HajiriTab.TRANSACTIONS -> TransactionsScreen(viewModel = viewModel)
                        HajiriTab.REPORTS -> ReportsScreen(viewModel = viewModel)
                        HajiriTab.SETTINGS -> SettingsScreen(
                            viewModel = viewModel,
                            googleEmail = googleEmail,
                            activeTheme = activeTheme,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }

        // Modals & Dialogs
        val calDate = selectedCalendarDateKey
        if (calDate != null) {
            val sitesList = viewModel.resolveSitesList(settings)
            val existingRecord = attendance[calDate]
            val existingOt = otHours[calDate] ?: 0f
            val resolvedInitialSiteId = if (existingRecord != null) {
                viewModel.resolveSiteForRecord(existingRecord.siteId, sitesList).id
            } else {
                activeSite.id
            }
            CalendarDayDialog(
                dateKey = calDate,
                initialStatus = existingRecord?.status,
                initialNote = existingRecord?.note ?: "",
                initialOtHours = existingOt,
                hasExistingRecord = existingRecord != null,
                sites = sitesList,
                initialSiteId = resolvedInitialSiteId,
                onDismiss = { viewModel.closeCalendarDayDialog() },
                onClear = { viewModel.clearCalendarDayAttendance(calDate) },
                onSave = { status, note, otVal, chosenSiteId ->
                    viewModel.saveCalendarDayAttendance(calDate, status, note, otVal, chosenSiteId)
                }
            )
        }

        if (showSalary) {
            SalaryDialog(
                initialSalary = activeSite.salary,
                initialDailyWage = activeSite.dailyWage,
                initialWageMode = WageMode.fromId(activeSite.wageMode),
                initialOtRate = activeSite.otRate,
                onDismiss = { viewModel.showSalaryDialog.value = false },
                onSave = { sal, daily, mode, otr ->
                    viewModel.updateSalarySettings(sal, daily, mode, otr)
                }
            )
        }

        if (showWorkDays) {
            WorkDaysDialog(
                initialWorkDays = activeSite.workDays,
                onDismiss = { viewModel.showWorkDaysDialog.value = false },
                onSave = { wd -> viewModel.updateWorkDays(wd) }
            )
        }

        if (showTheme) {
            ThemePickerDialog(
                currentTheme = activeTheme,
                onDismiss = { viewModel.showThemeDialog.value = false },
                onSelectTheme = { theme -> onSelectTheme(theme) }
            )
        }

        if (showAdvance) {
            val sitesList = viewModel.resolveSitesList(settings)
            AddAdvanceDialog(
                sites = sitesList,
                initialSiteId = activeSite.id,
                onDismiss = { viewModel.showAdvanceDialog.value = false },
                onSave = { amt, reason, dateKey, chosenSiteId ->
                    viewModel.addAdvance(amt, reason, dateKey, siteId = chosenSiteId)
                }
            )
        }

        if (showProfile) {
            PhoneProfileDialog(
                initialName = currentUser?.name ?: "",
                initialPhone = currentUser?.phone ?: "",
                onDismiss = { viewModel.showProfileDialog.value = false },
                onSave = { name, phone -> viewModel.updateProfileDetails(name, phone) }
            )
        }

        if (showUpdate) {
            AppUpdateDialog(
                installedVersion = installedVersion,
                repoSlug = updateRepoSlug,
                updateState = updateState,
                downloadState = updateDownloadState,
                autoCheckEnabled = autoUpdateEnabled,
                onToggleAutoCheck = { enabled ->
                    viewModel.setAutoUpdateCheckEnabled(context, enabled)
                },
                onCheckNow = {
                    viewModel.checkForAppUpdate(context, userInitiated = true)
                },
                onSaveRepo = { slug ->
                    viewModel.saveUpdateRepoSlug(context, slug)
                },
                onStartDownload = { releaseInfo ->
                    viewModel.startInAppUpdateDownload(context, releaseInfo)
                },
                onCancelDownload = {
                    viewModel.cancelInAppUpdateDownload()
                },
                onInstallDownloaded = {
                    viewModel.installDownloadedUpdate(context)
                },
                onDismiss = { viewModel.showUpdateDialog.value = false }
            )
        }

        if (showPrevBalance) {
            val sitesList = viewModel.resolveSitesList(settings)
            PreviousBalanceDialog(
                months = previousMonthsSummary,
                sites = sitesList,
                initialShowAddForm = prevBalanceOpenAddForm,
                onToggleSettled = { mKey, settled ->
                    viewModel.toggleMonthSettled(mKey, settled)
                },
                onPartialPayment = { mKey, paid ->
                    viewModel.recordMonthPartialPayment(mKey, paid)
                },
                onSaveSitePending = { mKey, sId, amt ->
                    viewModel.savePreviousMonthSitePending(mKey, sId, amt)
                },
                onToggleSiteSettled = { mKey, sId, settled ->
                    viewModel.togglePreviousMonthSiteSettled(mKey, sId, settled)
                },
                onSitePartialPayment = { mKey, sId, paid ->
                    viewModel.recordPreviousMonthSitePartialPayment(mKey, sId, paid)
                },
                onDismiss = {
                    viewModel.prevBalanceOpenAddForm.value = false
                    viewModel.showPrevBalanceDialog.value = false
                }
            )
        }

        if (showSites) {
            WorkSitesDialog(
                sites = viewModel.resolveSitesList(settings),
                activeSiteId = activeSite.id,
                onSwitchSite = { siteId -> viewModel.switchActiveSite(siteId) },
                onSaveSite = { site -> viewModel.addOrUpdateWorkSite(site) },
                onDeleteSite = { siteId -> viewModel.deleteWorkSite(siteId) },
                onDismiss = { viewModel.showSitesDialog.value = false }
            )
        }
    }
}

@Composable
fun FloatingLiquidDock(
    selectedTab: HajiriTab,
    onTabSelected: (HajiriTab) -> Unit
) {
    val palette = LocalHajiriPalette.current
    val navInsets = WindowInsets.navigationBars.asPaddingValues()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                bottom = 12.dp + navInsets.calculateBottomPadding()
            ),
        contentAlignment = Alignment.Center
    ) {
        val dockShape = RoundedCornerShape(36.dp)
        // Balanced frosted liquid glass fill: soft translucency with crisp icon & label readability
        val dockBg = when {
            palette.isOled -> Color(0xCC161A26)
            palette.isDark -> Color(0xC2141A2C)
            else -> Color(0xBDFFFFFF)
        }
        val topRimColor = when {
            palette.isOled -> Color(0x66FFFFFF)
            palette.isDark -> Color(0x73FFFFFF)
            else -> Color(0xF2FFFFFF)
        }
        val midRimColor = when {
            palette.isOled -> Color(0x2EFFFFFF)
            palette.isDark -> Color(0x38FFFFFF)
            else -> Color(0x8CFFFFFF)
        }
        val bottomRimColor = when {
            palette.isOled -> Color(0x3DFFFFFF)
            palette.isDark -> Color(0x47FFFFFF)
            else -> Color(0xB8FFFFFF)
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (palette.isOled) 10.dp else 18.dp,
                    shape = dockShape,
                    ambientColor = if (palette.isDark) Color(0x66000000) else Color(0x260F172A),
                    spotColor = palette.accent.copy(alpha = if (palette.isDark) 0.25f else 0.22f)
                ),
            shape = dockShape,
            color = dockBg,
            border = BorderStroke(
                width = 1.4.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(topRimColor, midRimColor, bottomRimColor)
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = if (palette.isDark) 0.14f else 0.42f),
                            0.42f to Color.Transparent,
                            0.85f to Color.Transparent,
                            1.0f to Color.White.copy(alpha = if (palette.isDark) 0.08f else 0.24f)
                        )
                    )
                    .drawWithContent {
                        drawContent()
                        // Crisp liquid top specular highlight line
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (palette.isDark) 0.48f else 0.95f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(size.width * 0.08f, 1.2.dp.toPx()),
                            end = Offset(size.width * 0.92f, 1.2.dp.toPx()),
                            strokeWidth = 1.3.dp.toPx()
                        )
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HajiriTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val pillShape = RoundedCornerShape(26.dp)
                        Surface(
                            shape = pillShape,
                            color = if (isSelected) {
                                palette.accent.copy(
                                    alpha = when {
                                        palette.isOled -> 0.28f
                                        palette.isDark -> 0.34f
                                        else -> 0.20f
                                    }
                                )
                            } else Color.Transparent,
                            border = if (isSelected) {
                                BorderStroke(
                                    1.2.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (palette.isDark) 0.55f else 0.92f),
                                            palette.accent.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onTabSelected(tab) }
                                .testTag("nav_tab_${tab.name.lowercase()}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = tab.iconText,
                                    fontSize = 18.sp
                                )
                                Text(
                                    text = tab.label,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (isSelected) {
                                        if (palette.isDark) Color.White else palette.accent
                                    } else {
                                        palette.textPrimary.copy(alpha = if (palette.isDark) 0.82f else 0.78f)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
