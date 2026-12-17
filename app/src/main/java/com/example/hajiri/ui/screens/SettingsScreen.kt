package com.example.hajiri.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hajiri.model.AppThemeStyle
import com.example.hajiri.model.WageMode
import com.example.hajiri.ui.components.GlassCard
import com.example.hajiri.ui.components.LiquidGlassButton
import com.example.hajiri.ui.components.LiquidGlassOutlinedButton
import com.example.hajiri.ui.theme.AdvancePinkBg
import com.example.hajiri.ui.theme.LocalHajiriPalette
import com.example.hajiri.ui.theme.OtOrange
import com.example.hajiri.ui.theme.OtOrangeBg
import com.example.hajiri.ui.theme.StatusGreen
import com.example.hajiri.ui.theme.StatusGreenBg
import com.example.hajiri.ui.theme.StatusRed
import com.example.hajiri.ui.theme.StatusRedBg
import android.Manifest
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.hajiri.util.AppUpdateChecker
import com.example.hajiri.util.DailyReminderScheduler
import com.example.hajiri.util.DateUtils
import com.example.hajiri.util.UpdateCheckState
import com.example.hajiri.util.UpdateDownloadState
import com.example.hajiri.viewmodel.HajiriViewModel
import com.example.hajiri.viewmodel.SyncStatus
import com.example.hajiri.widget.HajiriWidgetManager

@Composable
fun SettingsScreen(
    viewModel: HajiriViewModel,
    googleEmail: String,
    activeTheme: AppThemeStyle = AppThemeStyle.LIQUID_LIGHT,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalHajiriPalette.current
    val settings by viewModel.settings.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val autoUpdateEnabled by viewModel.autoUpdateCheckEnabled.collectAsState()
    val installedVersion by viewModel.installedVersionName.collectAsState()
    val updateState by viewModel.updateCheckState.collectAsState()
    val updateDownloadState by viewModel.updateDownloadState.collectAsState()
    val reminderEnabled by viewModel.reminderEnabled.collectAsState()
    val reminderHour by viewModel.reminderHour.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()

    val sitesList = viewModel.resolveSitesList(settings)
    val activeSite = viewModel.getActiveSite(settings)
    val activeWageMode = WageMode.fromId(activeSite.wageMode)

    var notificationsAllowed by remember {
        mutableStateOf(DailyReminderScheduler.areNotificationsEnabled(context))
    }
    var exactAlarmAllowed by remember {
        mutableStateOf(DailyReminderScheduler.canScheduleExactAlarms(context))
    }
    var notificationPermissionDeniedRecently by remember { mutableStateOf(false) }
    var pendingHourToEnable by remember { mutableIntStateOf(reminderHour) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowNotifAllowed = DailyReminderScheduler.areNotificationsEnabled(context)
                val nowExactAllowed = DailyReminderScheduler.canScheduleExactAlarms(context)
                notificationsAllowed = nowNotifAllowed
                exactAlarmAllowed = nowExactAllowed
                if (nowNotifAllowed && notificationPermissionDeniedRecently && !viewModel.reminderEnabled.value) {
                    notificationPermissionDeniedRecently = false
                    viewModel.setDailyReminder(context, enabled = true, hourOfDay = pendingHourToEnable)
                } else {
                    if (nowNotifAllowed) {
                        notificationPermissionDeniedRecently = false
                    }
                    viewModel.refreshReminderSchedule(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = granted && DailyReminderScheduler.areNotificationsEnabled(context)
        exactAlarmAllowed = DailyReminderScheduler.canScheduleExactAlarms(context)
        if (granted) {
            notificationPermissionDeniedRecently = false
            viewModel.setDailyReminder(context, enabled = true, hourOfDay = pendingHourToEnable)
        } else {
            notificationPermissionDeniedRecently = true
            viewModel.showMessage("⚠️ रिमाइंडर के लिए नोटिफिकेशन अनुमति जरूरी है")
        }
    }

    fun requestEnableReminder(targetHour: Int) {
        pendingHourToEnable = targetHour
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DailyReminderScheduler.hasNotificationPermission(context)
        ) {
            viewModel.saveReminderPreferredHour(context, targetHour)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!DailyReminderScheduler.areNotificationsEnabled(context)) {
            viewModel.saveReminderPreferredHour(context, targetHour)
            notificationPermissionDeniedRecently = true
            notificationsAllowed = false
            viewModel.showMessage("⚠️ फोन की सेटिंग्स में नोटिफिकेशन चालू करें")
        } else {
            notificationsAllowed = true
            exactAlarmAllowed = DailyReminderScheduler.canScheduleExactAlarms(context)
            viewModel.setDailyReminder(context, enabled = true, hourOfDay = targetHour)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "⚙️ ", fontSize = 24.sp)
            Text(
                text = "सेटिंग्स",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary
            )
        }

        // Cloud Sync Account Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser?.name?.ifBlank { "हाजिरी यूजर" } ?: "हाजिरी यूजर",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        val subtitleEmail = currentUser?.email?.ifBlank { googleEmail } ?: googleEmail
                        if (subtitleEmail.isNotBlank()) {
                            Text(
                                text = subtitleEmail,
                                fontSize = 12.sp,
                                color = palette.textSecondary
                            )
                        }
                        val phone = currentUser?.phone.orEmpty()
                        if (phone.isNotBlank()) {
                            Text(
                                text = "📱 $phone",
                                fontSize = 12.sp,
                                color = palette.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val (badgeBg, badgeColor) = when (syncStatus) {
                        SyncStatus.OFFLINE_SAVED -> palette.otAmberBg to palette.otAmber
                        SyncStatus.SYNCING_PENDING -> palette.accent.copy(alpha = 0.15f) to palette.accent
                        SyncStatus.SYNCED -> palette.statusGreenBg to palette.statusGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = badgeBg,
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(badgeColor, CircleShape)
                            )
                            Text(
                                text = when (syncStatus) {
                                    SyncStatus.OFFLINE_SAVED -> "ऑफ़लाइन सेव ✓"
                                    SyncStatus.SYNCING_PENDING -> "सिंक हो रहा..."
                                    SyncStatus.SYNCED -> "क्लाउड सिंक ✓"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                }

                Text(
                    text = "आपकी सभी हाजिरी, खर्च और लेनदेन Firebase क्लाउड में सुरक्षित हैं। नया फोन लेने पर भी इसी Google अकाउंट से डेटा वापस मिलेगा।",
                    fontSize = 11.sp,
                    color = palette.textMuted
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassOutlinedButton(
                        onClick = { viewModel.showProfileDialog.value = true },
                        borderColor = palette.accent.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("edit_profile_btn")
                    ) {
                        Text(
                            text = "📱 नंबर/नाम बदलें",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.accent
                        )
                    }

                    LiquidGlassOutlinedButton(
                        onClick = onSignOut,
                        borderColor = palette.statusRed.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("logout_btn")
                    ) {
                        Text(
                            text = "🚪 लॉगआउट",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.statusRed
                        )
                    }
                }
            }
        }

        // One-Click Wage Mode Quick Switch Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "💼 वेतन गणना मोड (एक क्लिक से चुनें)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.segmentedTrackBg, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WageMode.entries.forEach { mode ->
                        val isSelected = activeWageMode == mode
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = if (isSelected) palette.accent else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    viewModel.updateSalarySettings(
                                        salary = settings.salary,
                                        dailyWage = settings.dailyWage,
                                        wageMode = mode,
                                        otRate = settings.otRate
                                    )
                                }
                                .testTag("settings_wagemode_${mode.id}_btn")
                        ) {
                            Text(
                                text = if (isSelected) "✓ ${mode.labelHindi}" else mode.labelHindi,
                                color = if (isSelected) Color.White else palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Settings group (Apple Settings Group style)
        GlassCard(contentPadding = 0.dp) {
            Column {
                val salarySummary = if (activeWageMode == WageMode.DAILY) {
                    if (settings.dailyWage > 0) "₹${DateUtils.formatInr(settings.dailyWage)}/दिन" else "सेट करें"
                } else {
                    if (settings.salary > 0) "₹${DateUtils.formatInr(settings.salary)}/माह" else "सेट करें"
                }

                SettingsOptionRow(
                    iconText = "💰",
                    iconBg = palette.accent.copy(alpha = 0.14f),
                    title = if (activeWageMode == WageMode.DAILY) "दिन की हाजिरी दर" else "मासिक वेतन सेटिंग",
                    subtitle = "${activeWageMode.labelHindi} • OT ₹${DateUtils.formatInr(settings.otRate)}/घंटा",
                    valueText = salarySummary,
                    onClick = { viewModel.showSalaryDialog.value = true },
                    modifier = Modifier.testTag("open_salary_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                val isAutoWorkDays = activeSite.workDays !in 1..31 || activeSite.workDays == 26
                SettingsOptionRow(
                    iconText = "📅",
                    iconBg = palette.statusGreenBg,
                    title = "काम के दिन",
                    subtitle = if (isAutoWorkDays) {
                        "महीने के पूरे दिन (28/29/30/31) अपने आप"
                    } else {
                        "महीने में कस्टम कार्यदिवस"
                    },
                    valueText = if (isAutoWorkDays) "ऑटो (30/31)" else "${activeSite.workDays} दिन",
                    onClick = { viewModel.showWorkDaysDialog.value = true },
                    modifier = Modifier.testTag("open_workdays_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                SettingsOptionRow(
                    iconText = "🎨",
                    iconBg = palette.otAmberBg,
                    title = "ऐप थीम",
                    subtitle = "लाइट, ओशन ब्लू, रोज़ गोल्ड, डार्क, OLED Black",
                    valueText = "${activeTheme.emoji} ${activeTheme.labelHindi}",
                    onClick = { viewModel.showThemeDialog.value = true },
                    modifier = Modifier.testTag("open_theme_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                SettingsOptionRow(
                    iconText = "☁️",
                    iconBg = palette.expenseRedBg,
                    title = "प्रोफ़ाइल व मोबाइल नंबर",
                    subtitle = currentUser?.phone?.ifBlank { "मोबाइल नंबर जोड़ें" } ?: "मोबाइल नंबर जोड़ें",
                    valueText = "एडिट",
                    onClick = { viewModel.showProfileDialog.value = true },
                    modifier = Modifier.testTag("open_profile_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                SettingsOptionRow(
                    iconText = "🏗️",
                    iconBg = palette.accent.copy(alpha = 0.14f),
                    title = "काम / साइट व अलग-अलग रेट",
                    subtitle = "कई ठेकेदार या साइट जोड़ें (${sitesList.size} साइट)",
                    valueText = activeSite.name.take(14),
                    onClick = { viewModel.showSitesDialog.value = true },
                    modifier = Modifier.testTag("open_sites_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                SettingsOptionRow(
                    iconText = "💼",
                    iconBg = palette.otAmberBg,
                    title = "पिछले महीने के बाकी",
                    subtitle = "बकाया या आंशिक भुगतान (Partial Paid) दर्ज करें",
                    valueText = "देखें",
                    onClick = { viewModel.showPrevBalanceDialog.value = true },
                    modifier = Modifier.testTag("open_prev_balance_settings_btn")
                )

                HorizontalDivider(color = palette.divider)

                SettingsOptionRow(
                    iconText = "🧩",
                    iconBg = palette.statusGreenBg,
                    title = "होम स्क्रीन विजेट जोड़ें",
                    subtitle = "ऐप खोले बिना 1-टैप में P / A / HD लगाएं",
                    valueText = "पिन करें",
                    onClick = {
                        val requested = HajiriWidgetManager.requestPinWidget(context)
                        if (requested) {
                            viewModel.showMessage("🧩 होम स्क्रीन विजेट पिन करने का पॉपअप खोला गया")
                        } else {
                            viewModel.showMessage("📱 होम स्क्रीन दबाकर रखें → Widgets → हाजिरी जोड़ें")
                        }
                    },
                    modifier = Modifier.testTag("pin_widget_settings_btn")
                )
            }
        }

        // Daily Attendance Reminder Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🔔 दैनिक हाजिरी रिमाइंडर",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "यदि आज की हाजिरी न लगी हो तो रोज़ याद दिलाएं",
                            fontSize = 11.sp,
                            color = palette.textMuted
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { wantEnable ->
                            if (!wantEnable) {
                                notificationPermissionDeniedRecently = false
                                viewModel.setDailyReminder(context, enabled = false)
                            } else {
                                requestEnableReminder(reminderHour)
                            }
                        },
                        modifier = Modifier.testTag("daily_reminder_switch")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.segmentedTrackBg, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(20 to "🌙 रात 8:00 बजे", 21 to "🌙 रात 9:00 बजे").forEach { (hour, label) ->
                        val selected = reminderHour == hour
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) palette.accent else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    requestEnableReminder(hour)
                                }
                                .testTag("reminder_hour_${hour}_btn")
                        ) {
                            Text(
                                text = if (selected) "✓ $label" else label,
                                color = if (selected) Color.White else palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                // Subtle permission & schedule status indicator
                if ((reminderEnabled || notificationPermissionDeniedRecently) && !notificationsAllowed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.statusRedBg,
                        border = BorderStroke(1.dp, palette.statusRed.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_notification_permission_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "⚠️ नोटिफिकेशन अनुमति बंद है — रिमाइंडर के लिए चालू करें",
                                fontSize = 11.sp,
                                color = palette.statusRed,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.statusRed,
                                modifier = Modifier
                                    .clickable {
                                        try {
                                            context.startActivity(
                                                DailyReminderScheduler.buildNotificationSettingsIntent(context)
                                            )
                                        } catch (_: Exception) {
                                            viewModel.showMessage("⚠️ नोटिफिकेशन सेटिंग्स खुल नहीं सकीं")
                                        }
                                    }
                                    .testTag("reminder_open_notification_settings_btn")
                            ) {
                                Text(
                                    text = "अनुमति दें",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                } else if (reminderEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmAllowed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.otAmberBg,
                        border = BorderStroke(1.dp, palette.otAmber.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_exact_alarm_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "⏰ सटीक समय के लिए अलार्म अनुमति दें (अभी सामान्य रिमाइंडर सक्रिय है)",
                                fontSize = 11.sp,
                                color = palette.otAmber,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.otAmber,
                                modifier = Modifier
                                    .clickable {
                                        try {
                                            context.startActivity(
                                                DailyReminderScheduler.buildExactAlarmSettingsIntent(context)
                                            )
                                        } catch (_: Exception) {
                                            viewModel.showMessage("⚠️ अलार्म सेटिंग्स खुल नहीं सकीं")
                                        }
                                    }
                                    .testTag("reminder_open_exact_alarm_settings_btn")
                            ) {
                                Text(
                                    text = "सेटिंग खोलें",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                } else if (reminderEnabled && notificationsAllowed) {
                    val activeTimeLabel = if (reminderHour == 21) "रात 9:00 बजे" else "रात 8:00 बजे"
                    Text(
                        text = "✓ सक्रिय: रोज़ $activeTimeLabel (आज की हाजिरी बाकी होने पर)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.statusGreen,
                        modifier = Modifier.testTag("reminder_active_status_text")
                    )
                }
            }
        }

        // Auto Update Quick Card (Single unified section)
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.showUpdateDialog.value = true }
                            .testTag("open_update_settings_btn")
                    ) {
                        Text(
                            text = "🔄 ऐप ऑटो अपडेट",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "वर्ज़न: v$installedVersion",
                            fontSize = 11.sp,
                            color = palette.accent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.setAutoUpdateCheckEnabled(context, enabled)
                        },
                        modifier = Modifier.testTag("auto_update_switch")
                    )
                }

                // Live In-App Download Progress & 1-Click Update Check (No external GitHub browser button)
                when (val dl = updateDownloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.accent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_download_progress_box")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "⬇️ ऐप के अंदर डाउनलोड हो रहा है...",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "${dl.percent}%",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.accent
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { (dl.percent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp),
                                    color = palette.accent,
                                    trackColor = palette.progressTrackBg
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val sizeInfo = if (dl.totalBytes > 0L) {
                                        "${AppUpdateChecker.formatBytesMb(dl.downloadedBytes)} / ${AppUpdateChecker.formatBytesMb(dl.totalBytes)}"
                                    } else {
                                        AppUpdateChecker.formatBytesMb(dl.downloadedBytes)
                                    }
                                    Text(
                                        text = sizeInfo,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = "✕ रद्द करें",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.statusRed,
                                        modifier = Modifier
                                            .clickable { viewModel.cancelInAppUpdateDownload() }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                            .testTag("settings_cancel_download_btn")
                                    )
                                }
                            }
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.statusGreenBg,
                            border = BorderStroke(1.dp, palette.statusGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "✅ अपडेट (${dl.versionTag}) डाउनलोड हो गया है! इंस्टॉल करने के लिए नीचे टैप करें।",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.statusGreen,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        LiquidGlassButton(
                            onClick = { viewModel.installDownloadedUpdate(context) },
                            containerColor = palette.statusGreen,
                            secondaryColor = Color(0xFF065F46),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_install_downloaded_btn")
                        ) {
                            Text(
                                text = "📲 अभी इंस्टॉल करें (${dl.versionTag})",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    else -> {
                        if (dl is UpdateDownloadState.Error) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.statusRedBg,
                                border = BorderStroke(1.dp, palette.statusRed.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "⚠️ ${dl.message}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.statusRed,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        when (val st = updateState) {
                            is UpdateCheckState.UpdateAvailable -> {
                                LiquidGlassButton(
                                    onClick = {
                                        viewModel.startInAppUpdateDownload(context, st.releaseInfo)
                                    },
                                    containerColor = palette.accent,
                                    secondaryColor = palette.accentSecondary,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_one_click_update_btn")
                                ) {
                                    Text(
                                        text = "नया अपडेट डाउनलोड करें (${st.releaseInfo.latestTag})",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            else -> {
                                LiquidGlassButton(
                                    onClick = { viewModel.checkForAppUpdate(context, userInitiated = true) },
                                    enabled = st !is UpdateCheckState.Checking,
                                    containerColor = palette.accent,
                                    secondaryColor = palette.accentSecondary,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("check_update_btn")
                                ) {
                                    Text(
                                        text = if (st is UpdateCheckState.Checking) "⏳ अपडेट चेक हो रहा है..." else "अपडेट करें",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }


        // Share App Link (iOS & Android)
        val clipboardManager = LocalClipboardManager.current
        val appShareUrl = "https://revantram.github.io/hajiri-app/"

        GlassCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(StatusGreenBg, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔗", fontSize = 20.sp)
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Share App Link",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Share Hajiri with iOS & Android users",
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = palette.segmentedTrackBg,
                    border = BorderStroke(1.dp, palette.divider)
                ) {
                    Text(
                        text = appShareUrl,
                        fontSize = 13.sp,
                        color = palette.accent,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassOutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(appShareUrl))
                            Toast.makeText(context, "App link copied!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Copy Link",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                    }

                    LiquidGlassButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Hajiri App")
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Check out Hajiri — Daily Attendance, Overtime & Expense Tracker!\n\nOpen on iOS or Android:\n$appShareUrl"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Hajiri App"))
                        },
                        containerColor = palette.accent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Share",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Shared Offline/Cloud Backup Transfer (Android <-> Web/iOS)
        val exportBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val json = viewModel.exportBackupJson()
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: false
                true
            }.getOrDefault(false)
            if (saved) {
                viewModel.showMessage("✅ बैकअप फ़ाइल सेव हो गई")
            } else {
                viewModel.showMessage("⚠️ बैकअप फ़ाइल सेव नहीं हो सकी")
            }
        }

        val importBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val raw = runCatching {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    inp.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                viewModel.showMessage("⚠️ बैकअप फ़ाइल पढ़ी नहीं जा सकी")
            } else {
                viewModel.importBackupJson(raw)
            }
        }

        GlassCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "💾 डेटा बैकअप (Android ↔ Web/iOS)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "एक ही Google अकाउंट से दोनों में लाइव सिंक होता है, या नीचे से साझा बैकअप फ़ाइल एक्सपोर्ट/इम्पोर्ट करें।",
                    fontSize = 11.sp,
                    color = palette.textMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassOutlinedButton(
                        onClick = {
                            exportBackupLauncher.launch("hajiri-backup-${DateUtils.toDateKey(java.time.LocalDate.now())}.json")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_export_backup_btn")
                    ) {
                        Text(
                            text = "⬇️ बैकअप सेव",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                    }
                    LiquidGlassButton(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        containerColor = palette.accent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_import_backup_btn")
                    ) {
                        Text(
                            text = "⬆️ बैकअप लोड",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(124.dp))
    }
}

@Composable
fun SettingsOptionRow(
    iconText: String,
    iconBg: Color,
    title: String,
    subtitle: String,
    valueText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalHajiriPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(iconBg, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = iconText, fontSize = 20.sp)
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Text(text = subtitle, fontSize = 12.sp, color = palette.textMuted)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = valueText, fontSize = 13.sp, color = palette.textSecondary, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "›", fontSize = 20.sp, color = palette.textMuted)
        }
    }
}
