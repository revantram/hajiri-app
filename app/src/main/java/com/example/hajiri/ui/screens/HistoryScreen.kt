package com.example.hajiri.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hajiri.model.AttendanceStatus
import com.example.hajiri.ui.components.GlassCard
import com.example.hajiri.ui.components.MonthSelectorWithPickerRow
import com.example.hajiri.ui.theme.LocalHajiriPalette
import com.example.hajiri.ui.theme.siteColorForIndex
import com.example.hajiri.util.DateUtils
import com.example.hajiri.viewmodel.HajiriViewModel

@Composable
fun HistoryScreen(
    viewModel: HajiriViewModel,
    modifier: Modifier = Modifier
) {
    val selectedMonth by viewModel.selectedHistoryMonth.collectAsState()
    val currentMonthKey by viewModel.todayMonthKeyState.collectAsState()
    val earliestYear by viewModel.earliestDataYear.collectAsState()
    val attendance by viewModel.attendance.collectAsState()
    val otHours by viewModel.otHours.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val palette = LocalHajiriPalette.current
    val sites = viewModel.resolveSitesList(settings)
    val isMultiSite = sites.size > 1

    val monthEntries = attendance.entries
        .filter { it.key.startsWith(selectedMonth) }
        .sortedByDescending { it.key }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = palette.glassCardHigh,
                        border = BorderStroke(1.dp, palette.glassBorderMid),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable { viewModel.closeHistoryScreen() }
                            .testTag("history_back_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "←",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "📜 ", fontSize = 24.sp)
                        Text(
                            text = "इतिहास",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }

        // Horizontal Month Selector + Month-Year Picker (unrestricted history)
        item {
            MonthSelectorWithPickerRow(
                selectedMonth = selectedMonth,
                currentMonthKey = currentMonthKey,
                earliestYear = earliestYear,
                testTagPrefix = "history",
                onSelectMonth = { viewModel.setHistoryMonth(it) }
            )
        }

        if (monthEntries.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = "${DateUtils.formatHindiMonthYear(selectedMonth)} में कोई रिकॉर्ड नहीं",
                        color = palette.textMuted,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            items(monthEntries.size) { idx ->
                val entry = monthEntries[idx]
                val date = DateUtils.parseDateKey(entry.key)
                val ot = otHours[entry.key]

                val (dotCol, bgCol, textCol) = when (entry.value.status) {
                    AttendanceStatus.PRESENT -> Triple(palette.statusGreen, palette.statusGreenBg, palette.statusGreen)
                    AttendanceStatus.ABSENT -> Triple(palette.statusRed, palette.statusRedBg, palette.statusRed)
                    AttendanceStatus.HALF -> Triple(palette.statusYellow, palette.statusYellowBg, palette.statusYellow)
                    AttendanceStatus.LEAVE -> Triple(palette.statusBlue, palette.statusBlueBg, palette.statusBlue)
                }
                val entrySite = viewModel.resolveSiteForRecord(entry.value.siteId, sites)
                val siteIdx = sites.indexOfFirst { it.id == entrySite.id }.coerceAtLeast(0)
                val siteCol = siteColorForIndex(siteIdx)

                GlassCard(
                    modifier = Modifier.clickable {
                        viewModel.toggleCalendarDay(entry.key)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(if (isMultiSite) siteCol else dotCol, CircleShape)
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
                                        color = siteCol.copy(alpha = 0.16f),
                                        border = BorderStroke(0.8.dp, siteCol.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = entrySite.name,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = siteCol,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                            Text(
                                text = "✏️ बदलें / OT",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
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
