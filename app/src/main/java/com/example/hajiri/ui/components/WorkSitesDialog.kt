package com.example.hajiri.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.hajiri.model.WageMode
import com.example.hajiri.model.WorkSite
import com.example.hajiri.ui.theme.LocalHajiriPalette
import com.example.hajiri.ui.theme.siteColorForIndex
import com.example.hajiri.util.DateUtils
import java.util.UUID

@Composable
fun WorkSitesDialog(
    sites: List<WorkSite>,
    activeSiteId: String,
    onSwitchSite: (String) -> Unit,
    onSaveSite: (WorkSite) -> Unit,
    onDeleteSite: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalHajiriPalette.current
    var showForm by remember { mutableStateOf(false) }
    var editingSiteId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteSiteId by remember { mutableStateOf<String?>(null) }
    var siteNameText by remember { mutableStateOf("") }
    var wageMode by remember { mutableStateOf(WageMode.DAILY) }
    var salaryText by remember { mutableStateOf("") }
    var dailyWageText by remember { mutableStateOf("") }
    var otRateText by remember { mutableStateOf("50") }
    var workDaysText by remember { mutableStateOf("26") }

    val cardBgNeutral = if (palette.isDark) Color(0xFF1C202D) else Color(0xFFF6F8FC)
    val cardBorderNeutral = if (palette.isDark) Color(0x24FFFFFF) else Color(0x180F172A)

    fun openAddForm() {
        editingSiteId = null
        pendingDeleteSiteId = null
        siteNameText = ""
        wageMode = WageMode.DAILY
        salaryText = ""
        dailyWageText = ""
        otRateText = "50"
        workDaysText = "26"
        showForm = true
    }

    fun openEditForm(site: WorkSite) {
        editingSiteId = site.id
        pendingDeleteSiteId = null
        siteNameText = site.name
        wageMode = WageMode.fromId(site.wageMode)
        salaryText = if (site.salary > 0) site.salary.toLong().toString() else ""
        dailyWageText = if (site.dailyWage > 0) site.dailyWage.toLong().toString() else ""
        otRateText = if (site.otRate > 0) site.otRate.toLong().toString() else "50"
        workDaysText = site.workDays.coerceIn(1, 31).toString()
        showForm = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        LiquidGlassDialogCard(contentPadding = 20.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🏗️ काम / साइट मैनेजर",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (!showForm) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clickable { openAddForm() }
                                .testTag("add_new_site_btn")
                        ) {
                            Text(
                                text = "+ नई साइट",
                                color = palette.accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "अलग-अलग ठेकेदार या साइट की दिहाड़ी/वेतन सेट कर 1-टैप में स्विच या डिलीट करें।",
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (!showForm) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 390.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        sites.forEachIndexed { idx, site ->
                            val isActive = site.id == activeSiteId
                            val isConfirmingDelete = pendingDeleteSiteId == site.id
                            val siteColor = siteColorForIndex(idx)
                            val siteMode = WageMode.fromId(site.wageMode)
                            val rateLabel = if (siteMode == WageMode.DAILY) {
                                "₹${DateUtils.formatInr(site.dailyWage)}/दिन"
                            } else {
                                "₹${DateUtils.formatInr(site.salary)}/माह"
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isActive) siteColor.copy(alpha = if (palette.isDark) 0.18f else 0.11f) else cardBgNeutral,
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) siteColor else cardBorderNeutral
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSwitchSite(site.id) }
                                    .testTag("site_item_${site.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Top Row: Site color dot + Name + Active/Select pill
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(11.dp)
                                                    .background(siteColor, CircleShape)
                                            )
                                            Text(
                                                text = site.name,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isActive) siteColor else palette.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (isActive) palette.statusGreen.copy(alpha = 0.18f) else palette.segmentedTrackBg
                                        ) {
                                            Text(
                                                text = if (isActive) "✓ सक्रिय" else "चुनें",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isActive) palette.statusGreen else palette.textSecondary,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    // Middle Row: Wage details
                                    Text(
                                        text = "${siteMode.labelHindi}: $rateLabel  •  OT ₹${DateUtils.formatInr(site.otRate)}/घंटा",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.textSecondary
                                    )

                                    HorizontalDivider(
                                        thickness = 0.8.dp,
                                        color = if (isActive) siteColor.copy(alpha = 0.25f) else cardBorderNeutral
                                    )

                                    // Bottom Row: Clear Edit & Delete actions (or inline delete confirmation)
                                    if (isConfirmingDelete) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "क्या यह साइट हटाएं?",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.statusRed,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = palette.segmentedTrackBg,
                                                    modifier = Modifier
                                                        .clickable { pendingDeleteSiteId = null }
                                                        .testTag("cancel_delete_site_${site.id}")
                                                ) {
                                                    Text(
                                                        text = "नहीं",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.textPrimary,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = palette.statusRed,
                                                    modifier = Modifier
                                                        .clickable {
                                                            pendingDeleteSiteId = null
                                                            onDeleteSite(site.id)
                                                        }
                                                        .testTag("confirm_delete_site_${site.id}")
                                                ) {
                                                    Text(
                                                        text = "हाँ, हटाएं",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = palette.accent.copy(alpha = if (palette.isDark) 0.18f else 0.10f),
                                                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.28f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable { openEditForm(site) }
                                                    .testTag("edit_site_btn_${site.id}")
                                            ) {
                                                Text(
                                                    text = "✏️ एडिट करें",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.accent,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                                                )
                                            }
                                            if (sites.size > 1) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = palette.statusRed.copy(alpha = if (palette.isDark) 0.18f else 0.10f),
                                                    border = BorderStroke(1.dp, palette.statusRed.copy(alpha = 0.35f)),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { pendingDeleteSiteId = site.id }
                                                        .testTag("delete_site_btn_${site.id}")
                                                ) {
                                                    Text(
                                                        text = "🗑️ साइट हटाएं",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = palette.statusRed,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    LiquidGlassButton(
                        onClick = onDismiss,
                        containerColor = palette.accent,
                        secondaryColor = palette.accentSecondary,
                        shape = RoundedCornerShape(14.dp),
                        minHeight = 48.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_sites_dialog_btn")
                    ) {
                        Text("ठीक है", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = siteNameText,
                            onValueChange = { siteNameText = it },
                            label = { Text("साइट / ठेकेदार का नाम") },
                            placeholder = { Text("जैसे: रामपुर साइट / शर्मा ठेकेदार") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = outlinedFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("site_name_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.segmentedTrackBg, RoundedCornerShape(14.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            WageMode.entries.forEach { mode ->
                                val selected = wageMode == mode
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) palette.accent else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { wageMode = mode }
                                ) {
                                    Text(
                                        text = mode.labelHindi,
                                        color = if (selected) Color.White else palette.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        if (wageMode == WageMode.DAILY) {
                            OutlinedTextField(
                                value = dailyWageText,
                                onValueChange = { dailyWageText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("दिन की दर (₹ / दिन)") },
                                placeholder = { Text("जैसे: 700") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = outlinedFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("site_daily_wage_input")
                            )
                        } else {
                            OutlinedTextField(
                                value = salaryText,
                                onValueChange = { salaryText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("मासिक वेतन (₹ / माह)") },
                                placeholder = { Text("जैसे: 18000") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = outlinedFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("site_salary_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = otRateText,
                                onValueChange = { otRateText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("OT दर ₹/घंटा", fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = outlinedFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = workDaysText,
                                onValueChange = { workDaysText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("कार्यदिवस/माह", fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = outlinedFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (editingSiteId != null && sites.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.statusRed.copy(alpha = if (palette.isDark) 0.16f else 0.08f),
                                border = BorderStroke(1.dp, palette.statusRed.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val idToRemove = editingSiteId ?: return@clickable
                                        onDeleteSite(idToRemove)
                                        showForm = false
                                    }
                                    .testTag("form_delete_site_btn")
                            ) {
                                Text(
                                    text = "🗑️ इस साइट को डिलीट करें",
                                    color = palette.statusRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 11.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassOutlinedButton(
                            onClick = { showForm = false },
                            shape = RoundedCornerShape(14.dp),
                            borderColor = palette.fieldUnfocusedBorder,
                            minHeight = 48.dp,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("वापस", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        }
                        LiquidGlassButton(
                            onClick = {
                                val finalId = editingSiteId ?: "site_${UUID.randomUUID().toString().take(8)}"
                                val site = WorkSite(
                                    id = finalId,
                                    name = siteNameText.trim().ifBlank { "नई साइट" },
                                    wageMode = wageMode.id,
                                    salary = salaryText.toDoubleOrNull() ?: 0.0,
                                    dailyWage = dailyWageText.toDoubleOrNull() ?: 0.0,
                                    otRate = otRateText.toDoubleOrNull() ?: 50.0,
                                    workDays = (workDaysText.toIntOrNull() ?: 26).coerceIn(1, 31)
                                )
                                onSaveSite(site)
                                showForm = false
                            },
                            containerColor = palette.accent,
                            secondaryColor = palette.accentSecondary,
                            shape = RoundedCornerShape(14.dp),
                            minHeight = 48.dp,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("save_site_btn")
                        ) {
                            Text("💾 सेव करें", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}
