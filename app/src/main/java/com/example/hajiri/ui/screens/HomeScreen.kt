package com.example.hajiri.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hajiri.model.AttendanceStatus
import com.example.hajiri.model.WageMode
import com.example.hajiri.ui.components.GlassCard
import com.example.hajiri.ui.components.LiquidGlassButton
import com.example.hajiri.ui.theme.AdvancePink
import com.example.hajiri.ui.theme.LocalHajiriPalette
import com.example.hajiri.ui.theme.OtOrange
import com.example.hajiri.ui.theme.OtOrangeBg
import com.example.hajiri.ui.theme.StatusBlue
import com.example.hajiri.ui.theme.StatusBlueBg
import com.example.hajiri.ui.theme.StatusGreen
import com.example.hajiri.ui.theme.StatusGreenBg
import com.example.hajiri.ui.theme.StatusGreenBright
import com.example.hajiri.ui.theme.StatusRed
import com.example.hajiri.ui.theme.StatusRedBg
import com.example.hajiri.ui.theme.StatusYellow
import com.example.hajiri.ui.theme.StatusYellowBg
import com.example.hajiri.ui.theme.siteColorForIndex
import com.example.hajiri.util.AppUpdateChecker
import com.example.hajiri.util.DailyReminderScheduler
import com.example.hajiri.util.DateUtils
import com.example.hajiri.util.UpdateCheckState
import com.example.hajiri.util.UpdateDownloadState
import com.example.hajiri.viewmodel.HajiriTab
import com.example.hajiri.viewmodel.HajiriViewModel
import java.time.YearMonth

@Composable
fun HomeScreen(
    viewModel: HajiriViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val attendance by viewModel.attendance.collectAsState()
    val otHours by viewModel.otHours.collectAsState()
    val advances by viewModel.advances.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val stats by viewModel.homeStats.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val updateState by viewModel.updateCheckState.collectAsState()
    val updateDownloadState by viewModel.updateDownloadState.collectAsState()

    val palette = LocalHajiriPalette.current
    val sites = viewModel.resolveSitesList(settings)
    val isMultiSite = sites.size > 1
    val activeSite = viewModel.getActiveSite(settings)
    val wageMode = WageMode.fromId(activeSite.wageMode)

    val todayKey by viewModel.todayKeyState.collectAsState()
    val todayMonthKey by viewModel.todayMonthKeyState.collectAsState()
    val todayRecord = attendance[todayKey]

    LaunchedEffect(todayKey, todayRecord) {
        DailyReminderScheduler.recordTodayAttendanceStatus(context, todayKey, todayRecord != null)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            // Clean Header (No subtitle, no cloud sync badge, no site dropdown)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(6.dp, CircleShape, spotColor = palette.accent.copy(alpha = 0.25f))
                            .background(
                                brush = Brush.linearGradient(listOf(palette.accent, palette.accentSecondary)),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "📋", fontSize = 20.sp)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "हाजिरी",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary
                    )
                }

                val displayName = currentUser?.name?.trim().orEmpty()
                if (displayName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = palette.glassCardHigh,
                        border = BorderStroke(1.dp, palette.glassBorderMid),
                        modifier = Modifier
                            .shadow(4.dp, RoundedCornerShape(50), spotColor = Color(0x1A000000))
                            .clickable { viewModel.setTab(HajiriTab.SETTINGS) }
                            .testTag("home_profile_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(text = "👤", fontSize = 12.sp)
                            Text(
                                text = displayName,
                                fontSize = 12.sp,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        val availableUpdate = (updateState as? UpdateCheckState.UpdateAvailable)?.releaseInfo
        if (availableUpdate != null) {
            item {
                val dl = updateDownloadState
                val bannerSurface = if (palette.isDark) Color(0xFF151822) else Color(0xFFFFFFFF)
                val bannerBorder = when (dl) {
                    is UpdateDownloadState.Error -> palette.statusRed.copy(alpha = 0.55f)
                    is UpdateDownloadState.ReadyToInstall -> palette.statusGreen.copy(alpha = 0.55f)
                    else -> palette.accent.copy(alpha = 0.42f)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = bannerSurface,
                    border = BorderStroke(1.2.dp, bannerBorder),
                    shadowElevation = if (palette.isDark) 4.dp else 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_update_banner")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        palette.accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f),
                                        palette.statusGreen.copy(alpha = if (palette.isDark) 0.08f else 0.04f)
                                    )
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                    ) {
                        when (dl) {
                            is UpdateDownloadState.Downloading -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "नया अपडेट डाउनलोड हो रहा है (${availableUpdate.latestTag})",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                            modifier = Modifier.weight(1f)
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
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(50)),
                                        color = palette.accent,
                                        trackColor = palette.progressTrackBg
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val sizeLabel = if (dl.totalBytes > 0L) {
                                            "${AppUpdateChecker.formatBytesMb(dl.downloadedBytes)} / ${AppUpdateChecker.formatBytesMb(dl.totalBytes)}"
                                        } else {
                                            AppUpdateChecker.formatBytesMb(dl.downloadedBytes)
                                        }
                                        Text(
                                            text = sizeLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textSecondary
                                        )
                                        Text(
                                            text = "रद्द करें",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.statusRed,
                                            modifier = Modifier
                                                .clickable { viewModel.cancelInAppUpdateDownload() }
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                                .testTag("home_cancel_download_btn")
                                        )
                                    }
                                }
                            }

                            is UpdateDownloadState.ReadyToInstall -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.installDownloadedUpdate(context) },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(palette.statusGreen.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "✓",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Black,
                                                color = palette.statusGreen
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "अपडेट तैयार है (${dl.versionTag})",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = palette.textPrimary
                                            )
                                            Text(
                                                text = "इंस्टॉल करने के लिए टैप करें",
                                                fontSize = 11.5.sp,
                                                color = palette.textSecondary
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = palette.statusGreen,
                                        modifier = Modifier
                                            .clickable { viewModel.installDownloadedUpdate(context) }
                                            .testTag("home_install_update_btn")
                                    ) {
                                        Text(
                                            text = "इंस्टॉल करें",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }

                            else -> {
                                val sizeSuffix = if (availableUpdate.apkSizeBytes > 0L) {
                                    " • ${AppUpdateChecker.formatBytesMb(availableUpdate.apkSizeBytes)}"
                                } else ""
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { viewModel.showUpdateDialog.value = true }
                                                .padding(end = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .background(
                                                        palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                                                        RoundedCornerShape(12.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "↑",
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = palette.accent
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "नया अपडेट",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = palette.textPrimary
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = palette.statusGreen.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                                                    ) {
                                                        Text(
                                                            text = availableUpdate.latestTag,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = palette.statusGreen,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "क्या बदला है देखें$sizeSuffix",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = palette.textSecondary
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = palette.accent,
                                            modifier = Modifier
                                                .clickable {
                                                    viewModel.startInAppUpdateDownload(context, availableUpdate)
                                                }
                                                .testTag("home_one_click_download_btn")
                                        ) {
                                            Text(
                                                text = "डाउनलोड करें",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                                            )
                                        }
                                    }
                                    if (dl is UpdateDownloadState.Error) {
                                        Text(
                                            text = "${dl.message} — दोबारा कोशिश करें",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.statusRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 0. Top Site Switcher Strip (Appears automatically once 2+ sites exist)
        if (isMultiSite) {
            item {
                GlassCard(
                    contentPadding = 12.dp,
                    modifier = Modifier.testTag("home_site_switcher_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🏗️ हाजिरी की साइट चुनें",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.textPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = palette.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clickable { viewModel.showSitesDialog.value = true }
                                    .testTag("home_manage_sites_btn")
                            ) {
                                Text(
                                    text = "+ साइट / बदलें",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sites.forEachIndexed { idx, site ->
                                val isSelected = site.id == activeSite.id
                                val sColor = siteColorForIndex(idx)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) sColor else sColor.copy(alpha = if (palette.isDark) 0.22f else 0.13f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.6.dp else 1.2.dp,
                                        color = sColor
                                    ),
                                    modifier = Modifier
                                        .clickable { viewModel.switchActiveSite(site.id) }
                                        .testTag("home_site_chip_${site.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .background(if (isSelected) Color.White else sColor, CircleShape)
                                        )
                                        Text(
                                            text = if (isSelected) "✓ ${site.name}" else site.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) Color.White else if (palette.isDark) Color.White else sColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. Embedded Interactive Attendance Calendar (Mark attendance directly from Home)
        item {
            CalendarAttendanceCard(viewModel = viewModel)
        }

        // 3. Stats Row (3 Equal-Width Liquid Frosted Pods: हाजिरी, गैरहाजिरी, आधा दिन)
        // Always shows automatic combined totals across all sites together
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isMultiSite) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .testTag("home_total_attendance_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "कुल हाजिरी व गैरहाजिरी",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "सभी ${sites.size} साइट जोड़कर",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_total_attendance_cards"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatCard(
                        label = "हाजिरी",
                        count = stats.presentDays.toString(),
                        accentColor = palette.statusGreen,
                        bgColor = palette.statusGreenBg,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_stat_present")
                    )
                    StatCard(
                        label = "गैरहाजिरी",
                        count = stats.absentDays.toString(),
                        accentColor = palette.statusRed,
                        bgColor = palette.statusRedBg,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_stat_absent")
                    )
                    StatCard(
                        label = "आधा दिन",
                        count = stats.halfDays.toString(),
                        accentColor = palette.statusYellow,
                        bgColor = palette.statusYellowBg,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_stat_half")
                    )
                }
            }
        }

        // 4. Salary Card (Apple Finance Liquid Glass — Combined Earnings + Per-Site Breakdown)
        item {
            GlassCard(modifier = Modifier.testTag("home_monthly_earnings_card")) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "💰 ", fontSize = 16.sp)
                            Text(
                                text = "इस महीने की कमाई",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.textPrimary
                            )
                        }
                        if (isMultiSite) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = palette.accent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "सभी ${sites.size} साइट जोड़कर",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.accent,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Top Hero Row: Total Combined Earnings (Left) vs Combined Net Take-Home / हाथ में आएगा (Right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = if (isMultiSite) "कुल कमाई (सभी साइट)" else "कुल कमाई",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "₹${DateUtils.formatInr(stats.baseEarnings + stats.otEarnings)}",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.statusGreen
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "हाथ में आएगा",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "₹${DateUtils.formatInr(stats.netTakeHome)}",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.accent
                            )
                        }
                    }

                    // Per-Site Separate Earnings Breakdown when 2+ sites exist
                    if (stats.siteBreakdowns.size > 1) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.glassCardHigh.copy(alpha = if (palette.isOled) 0.85f else 0.65f),
                            border = BorderStroke(1.dp, palette.glassBorderMid),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_site_earnings_breakdown")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "साइटवार कमाई और हाजिरी",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textSecondary
                                )
                                stats.siteBreakdowns.forEach { sb ->
                                    val sColor = siteColorForIndex(sb.colorIndex)
                                    val siteSummaryText = buildList {
                                        if (sb.presentDays > 0) add("${sb.presentDays}P")
                                        if (sb.absentDays > 0) add("${sb.absentDays}A")
                                        if (sb.halfDays > 0) add("${sb.halfDays}½")
                                    }.joinToString(" • ").ifEmpty { "0 दिन" }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .background(sColor, CircleShape)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = sb.siteName,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Text(
                                                        text = "($siteSummaryText)",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = palette.textMuted,
                                                        maxLines = 1
                                                    )
                                                }
                                                if (sb.advanceAmount > 0.0) {
                                                    Text(
                                                        text = "कमाई ₹${DateUtils.formatInr(sb.totalEarnings)} • एडवांस -₹${DateUtils.formatInr(sb.advanceAmount)}",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = palette.expenseRed,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (sb.previousPendingAmount > 0.0) {
                                                    val prevLine = if (sb.advanceAmount <= 0.0 && sb.totalEarnings > 0.0) {
                                                        "कमाई ₹${DateUtils.formatInr(sb.totalEarnings)} • पिछला बाकी +₹${DateUtils.formatInr(sb.previousPendingAmount)}"
                                                    } else {
                                                        "💼 पिछला बाकी +₹${DateUtils.formatInr(sb.previousPendingAmount)} जुड़ा"
                                                    }
                                                    Text(
                                                        text = prevLine,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = palette.otAmber,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "₹${DateUtils.formatInr(sb.netEarnings)}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = sColor
                                            )
                                            if (sb.advanceAmount > 0.0 || sb.previousPendingAmount > 0.0) {
                                                Text(
                                                    text = "बाकी हिसाब",
                                                    fontSize = 9.sp,
                                                    color = palette.textMuted,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Advance Deduction & Optional Carry Forward near the middle divider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "एडवांस कटेगा",
                            fontSize = 13.sp,
                            color = palette.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "-₹${DateUtils.formatInr(stats.totalAdvance)}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.expenseRed
                        )
                    }

                    if (stats.carryForwardAdded > 0.0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (stats.previousMonthsPendingCount > 1) {
                                    "💼 पिछला बाकी (${stats.previousMonthsPendingCount} माह)"
                                } else {
                                    "💼 पिछला बाकी (${stats.previousMonthTitle})"
                                },
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "+₹${DateUtils.formatInr(stats.carryForwardAdded)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.otAmber
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val daysInCurrentMonth = remember(todayMonthKey) {
                        runCatching { YearMonth.parse(todayMonthKey).lengthOfMonth() }
                            .getOrDefault(YearMonth.now().lengthOfMonth())
                    }
                    val effectiveWorkDays = if (activeSite.workDays in 1..31 && activeSite.workDays != 26) {
                        activeSite.workDays
                    } else {
                        daysInCurrentMonth
                    }
                    val monthlyTarget = if (wageMode == WageMode.DAILY) {
                        activeSite.dailyWage * effectiveWorkDays
                    } else {
                        activeSite.salary
                    }
                    val progress = if (monthlyTarget > 0.0) {
                        ((stats.baseEarnings + stats.otEarnings) / monthlyTarget).toFloat().coerceIn(0f, 1f)
                    } else 0f

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp),
                        color = if (palette.isOled) palette.statusGreen else StatusGreenBright,
                        trackColor = palette.progressTrackBg
                    )
                }
            }
        }

        // 4B. Previous Month Remaining Balance Card ("पिछले महीने का बाकी" - Cumulative & Partial)
        item {
            GlassCard {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "💼 पिछले महीने का बाकी",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                            Text(
                                text = when {
                                    stats.previousMonthsPendingCount > 1 ->
                                        "${stats.previousMonthsPendingCount} महीनों का संचयी बकाया जुड़ा है"
                                    stats.previousMonthTitle.isNotBlank() ->
                                        "${stats.previousMonthTitle} का बचा हिसाब"
                                    else -> "पिछले महीने का बचा हिसाब"
                                },
                                fontSize = 11.sp,
                                color = palette.textMuted
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.accent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    viewModel.prevBalanceOpenAddForm.value = false
                                    viewModel.showPrevBalanceDialog.value = true
                                }
                                .testTag("open_prev_balance_home_btn")
                        ) {
                            Text(
                                text = "सभी महीने ›",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val displayPending = maxOf(stats.carryForwardAdded, stats.previousMonthRawBalance)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (displayPending > 0.0) {
                                    "₹${DateUtils.formatInr(displayPending)}"
                                } else {
                                    "₹0"
                                },
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    displayPending <= 0.0 && stats.isPreviousMonthReceived -> palette.statusGreen
                                    displayPending <= 0.0 -> palette.textMuted
                                    else -> palette.otAmber
                                }
                            )
                            if (stats.previousMonthPaidAmount > 0.0 && !stats.isPreviousMonthReceived) {
                                Text(
                                    text = "मिला: ₹${DateUtils.formatInr(stats.previousMonthPaidAmount)} • बाकी: ₹${DateUtils.formatInr(stats.previousMonthRawBalance)}",
                                    fontSize = 10.sp,
                                    color = palette.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Text(
                            text = when {
                                displayPending <= 0.01 && stats.previousMonthPaidAmount > 0.0 -> "✅ पूरा ले लिया गया"
                                displayPending <= 0.01 -> "कोई बाकी नहीं"
                                else -> "➕ कुल सैलरी में जुड़ा है"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                displayPending <= 0.01 && stats.previousMonthPaidAmount > 0.0 -> palette.statusGreen
                                displayPending <= 0.01 -> palette.textMuted
                                else -> palette.otAmber
                            }
                        )
                    }

                    if (stats.previousPendingSiteBalances.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "🏗️ किस साइट पर बाकी है:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            stats.previousPendingSiteBalances.forEach { sb ->
                                val sColor = siteColorForIndex(sb.colorIndex)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = sColor.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, sColor.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            viewModel.prevBalanceOpenAddForm.value = false
                                            viewModel.showPrevBalanceDialog.value = true
                                        }
                                        .testTag("home_prev_site_badge_${sb.siteId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(sColor, CircleShape)
                                        )
                                        Text(
                                            text = "${sb.siteName}: ₹${DateUtils.formatInr(sb.remainingAmount)}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = sColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.openPreviousBalanceAddSite() }
                            .testTag("prev_balance_add_site_btn")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "➕ साइट के हिसाब से पिछला बाकी जोड़ें / बदलें",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent
                            )
                        }
                    }

                    if ((stats.previousMonthRawBalance > 0.0 || stats.previousMonthPaidAmount > 0.0) && stats.previousMonthKey.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val unpaidActive = !stats.isPreviousMonthReceived && stats.previousMonthPaidAmount <= 0.0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (unpaidActive) palette.otAmber.copy(alpha = 0.16f) else palette.segmentedTrackBg,
                                border = BorderStroke(
                                    width = if (unpaidActive) 1.5.dp else 1.dp,
                                    color = if (unpaidActive) palette.otAmber else palette.glassBorderMid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        viewModel.toggleMonthSettled(stats.previousMonthKey, false)
                                    }
                                    .testTag("prev_month_unpaid_btn")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (unpaidActive) "✓ बाकी जोड़ें" else "बाकी जोड़ें",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (unpaidActive) palette.otAmber else palette.textSecondary
                                    )
                                }
                            }

                            val partialActive = !stats.isPreviousMonthReceived && stats.previousMonthPaidAmount > 0.0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (partialActive) palette.accent.copy(alpha = 0.16f) else palette.segmentedTrackBg,
                                border = BorderStroke(
                                    width = if (partialActive) 1.5.dp else 1.dp,
                                    color = if (partialActive) palette.accent else palette.glassBorderMid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        viewModel.prevBalanceOpenAddForm.value = false
                                        viewModel.showPrevBalanceDialog.value = true
                                    }
                                    .testTag("prev_month_partial_btn")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "💵 आंशिक",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (partialActive) palette.accent else palette.textSecondary
                                    )
                                }
                            }

                            val paidActive = stats.isPreviousMonthReceived
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (paidActive) palette.statusGreen.copy(alpha = 0.16f) else palette.segmentedTrackBg,
                                border = BorderStroke(
                                    width = if (paidActive) 1.5.dp else 1.dp,
                                    color = if (paidActive) palette.statusGreen else palette.glassBorderMid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        viewModel.toggleMonthSettled(stats.previousMonthKey, true)
                                    }
                                    .testTag("prev_month_paid_btn")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (paidActive) "✓ पूरा मिला" else "पूरा मिला",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (paidActive) palette.statusGreen else palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Advance / Loan Card
        item {
            GlassCard {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "💳 दिए गए पैसे", fontSize = 13.sp, color = palette.textSecondary, fontWeight = FontWeight.Bold)
                            Text(
                                text = "₹${DateUtils.formatInr(stats.totalAdvance)}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.expenseRed
                            )
                        }

                        LiquidGlassButton(
                            onClick = { viewModel.showAdvanceDialog.value = true },
                            containerColor = palette.expenseRed,
                            secondaryColor = if (palette.isOled) Color(0xFFB91C1C) else Color(0xFF9D174D),
                            shape = RoundedCornerShape(14.dp),
                            minHeight = 44.dp,
                            modifier = Modifier.testTag("open_advance_modal_btn")
                        ) {
                            Text("+ दिए गए पैसे जोड़ें", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val monthAdvances = advances.filter { it.dateKey.startsWith(todayMonthKey) }
                    if (monthAdvances.isEmpty()) {
                        Text(
                            text = "इस महीने कोई एडवांस दर्ज नहीं है",
                            fontSize = 12.sp,
                            color = palette.textMuted,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            monthAdvances.take(4).forEach { adv ->
                                val advSite = viewModel.resolveSiteForRecord(adv.siteId, sites)
                                val advSiteCol = siteColorForIndex(viewModel.siteColorIndexFor(adv.siteId, sites))
                                AdvanceItemRow(
                                    advance = adv,
                                    siteName = if (isMultiSite) advSite.name else null,
                                    siteColor = advSiteCol,
                                    onDelete = { viewModel.deleteAdvance(adv.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Recent History
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "हालिया हाजिरी",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "सभी देखें →",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accent,
                    modifier = Modifier
                        .clickable { viewModel.openHistoryScreen() }
                        .testTag("home_see_all_history_btn")
                )
            }
        }

        val recentEntries = attendance.entries
            .sortedByDescending { it.key }
            .take(7)

        if (recentEntries.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = "ऊपर हाजिरी दर्ज करें",
                        color = palette.textMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
            }
        } else {
            items(recentEntries.size) { idx ->
                val entry = recentEntries[idx]
                val date = DateUtils.parseDateKey(entry.key)
                val ot = otHours[entry.key]

                val (dotCol, bgCol, textCol) = when (entry.value.status) {
                    AttendanceStatus.PRESENT -> Triple(palette.statusGreen, palette.statusGreenBg, palette.statusGreen)
                    AttendanceStatus.ABSENT -> Triple(palette.statusRed, palette.statusRedBg, palette.statusRed)
                    AttendanceStatus.HALF -> Triple(palette.statusYellow, palette.statusYellowBg, palette.statusYellow)
                    AttendanceStatus.LEAVE -> Triple(palette.statusBlue, palette.statusBlueBg, palette.statusBlue)
                }

                val entrySite = viewModel.resolveSiteForRecord(entry.value.siteId, sites)
                val entrySiteColor = siteColorForIndex(viewModel.siteColorIndexFor(entry.value.siteId, sites))

                GlassCard(
                    modifier = Modifier.clickable { viewModel.openCalendarDayDialog(entry.key) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(if (isMultiSite) entrySiteColor else dotCol, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (date != null) DateUtils.formatHindiDate(date) else entry.key,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )
                                if (isMultiSite) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = entrySiteColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = entrySite.name,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = entrySiteColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            val dayText = if (date != null) {
                                val dName = DateUtils.HINDI_DAYS[date.dayOfWeek.value - 1]
                                if (ot != null && ot > 0) "$dName • ${ot}h OT" else dName
                            } else ""
                            Text(
                                text = dayText,
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                            if (entry.value.note.isNotBlank()) {
                                Text(
                                    text = "📝 ${entry.value.note}",
                                    fontSize = 11.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = palette.textMuted
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = bgCol
                        ) {
                            Text(
                                text = entry.value.status.labelHindi,
                                color = textCol,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(124.dp))
        }
    }
}


@Composable
fun StatCard(
    label: String,
    count: String,
    accentColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalHajiriPalette.current
    GlassCard(
        modifier = modifier,
        contentPadding = 10.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accentColor, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = count,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = palette.textSecondary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AdvanceItemRow(
    advance: com.example.hajiri.model.AdvanceRecord,
    siteName: String? = null,
    siteColor: Color = StatusGreen,
    onDelete: () -> Unit
) {
    val palette = LocalHajiriPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.glassCardHigh.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
            .border(1.dp, palette.expenseRed.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = advance.reason.ifBlank { "एडवांस" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!siteName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = siteColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = siteName,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = siteColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            val d = DateUtils.parseDateKey(advance.dateKey)
            Text(
                text = if (d != null) "${d.dayOfMonth} ${DateUtils.HINDI_MONTHS[d.monthValue - 1]}" else advance.dateKey,
                fontSize = 10.sp,
                color = palette.textMuted
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "-₹${DateUtils.formatInr(advance.amount)}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = palette.expenseRed
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(40.dp)
            ) {
                Text(text = "🗑", fontSize = 16.sp)
            }
        }
    }
}
