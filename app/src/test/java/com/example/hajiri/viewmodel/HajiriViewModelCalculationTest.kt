package com.example.hajiri.viewmodel

import com.example.hajiri.model.AdvanceRecord
import com.example.hajiri.model.AttendanceRecord
import com.example.hajiri.model.AttendanceStatus
import com.example.hajiri.model.OvertimeRecord
import com.example.hajiri.model.UserSettings
import com.example.hajiri.model.WageMode
import com.example.hajiri.model.WorkSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HajiriViewModelCalculationTest {

    @Test
    fun calculateMonthlyStats_multiSiteAndCumulativePartialCarryForward() {
        val siteA = WorkSite(
            id = "site_a",
            name = "साइट A",
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            workDays = 26
        )
        val siteB = WorkSite(
            id = "site_b",
            name = "साइट B",
            wageMode = WageMode.DAILY.id,
            dailyWage = 1000.0,
            otRate = 120.0,
            workDays = 26
        )

        val attendance = mapOf(
            // August 2026: 2 days at siteA (1200) -> completely unpaid -> 1200 carried forward
            "2026-08-01" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_a"),
            "2026-08-02" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_a"),
            // September 2026: 2 days at siteB (2000) -> 1500 partial paid -> 500 remaining
            "2026-09-05" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_b"),
            "2026-09-06" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_b"),
            // October 2026: 1 day at siteA (600) + 1 half-day at siteB (500) = 1100
            "2026-10-10" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_a"),
            "2026-10-11" to AttendanceRecord(status = AttendanceStatus.HALF, siteId = "site_b")
        )

        val overtime = mapOf(
            "2026-10-10" to OvertimeRecord(dateKey = "2026-10-10", hours = 2.0, siteId = "site_b") // 240
        )

        val advances = listOf(
            AdvanceRecord(id = "adv1", amount = 300.0, reason = "दवाई", dateKey = "2026-10-09", siteId = "site_a")
        )

        val settings = UserSettings(
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            activeSiteId = "site_a",
            sites = listOf(siteA, siteB),
            monthPayments = mapOf("2026-09" to 1500.0)
        )

        val stats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-10",
            att = attendance,
            ot = overtime,
            adv = advances,
            sett = settings
        )

        // Base earnings for Oct = 600 + 500 = 1100
        assertEquals(1100.0, stats.baseEarnings, 0.01)
        // OT earnings for Oct = 2 * 120 = 240
        assertEquals(240.0, stats.otEarnings, 0.01)
        // Advances for Oct = 300
        assertEquals(300.0, stats.totalAdvance, 0.01)
        // Carry forward = Aug (1200) + Sept remaining (2000 - 1500 = 500) = 1700
        assertEquals(1700.0, stats.carryForwardAdded, 0.01)
        assertEquals(2, stats.previousMonthsPendingCount)
        assertEquals(1500.0, stats.previousMonthPaidAmount, 0.01)
        assertEquals(500.0, stats.previousMonthRawBalance, 0.01)
        assertFalse(stats.isPreviousMonthReceived)
        // Net take home = 1100 + 240 - 300 + 1700 = 2740
        assertEquals(2740.0, stats.netTakeHome, 0.01)
    }

    @Test
    fun calculateMonthlyStats_autoMonthDaysForMonthlySalaryAndPercentage() {
        val monthlyAutoSettings = UserSettings(
            wageMode = WageMode.MONTHLY.id,
            salary = 28000.0,
            workDays = 26 // 26 triggers auto calendar month length (28/29/30/31)
        )

        // Feb 2026 has 28 days -> 28000 / 28 = 1000/day, 14 worked days = 50%
        val febAttendance = (1..14).associate { day ->
            String.format("2026-02-%02d", day) to AttendanceRecord(status = AttendanceStatus.PRESENT)
        }
        val febStats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-02",
            att = febAttendance,
            ot = emptyMap(),
            adv = emptyList(),
            sett = monthlyAutoSettings
        )
        assertEquals(1000.0, febStats.perDayRate, 0.01)
        assertEquals(14000.0, febStats.baseEarnings, 0.01)
        assertEquals(50, febStats.attendancePercentage)

        // April 2026 has 30 days -> 30000 / 30 = 1000/day, 15 worked days = 50%
        val aprSettings = monthlyAutoSettings.copy(salary = 30000.0)
        val aprAttendance = (1..15).associate { day ->
            String.format("2026-04-%02d", day) to AttendanceRecord(status = AttendanceStatus.PRESENT)
        }
        val aprStats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-04",
            att = aprAttendance,
            ot = emptyMap(),
            adv = emptyList(),
            sett = aprSettings
        )
        assertEquals(1000.0, aprStats.perDayRate, 0.01)
        assertEquals(15000.0, aprStats.baseEarnings, 0.01)
        assertEquals(50, aprStats.attendancePercentage)

        // Custom workDays (25) overrides calendar month length
        val customSettings = aprSettings.copy(workDays = 25)
        val customStats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-04",
            att = aprAttendance,
            ot = emptyMap(),
            adv = emptyList(),
            sett = customSettings
        )
        assertEquals(1200.0, customStats.perDayRate, 0.01)
        assertEquals(18000.0, customStats.baseEarnings, 0.01)
        assertEquals(60, customStats.attendancePercentage)
    }

    @Test
    fun calculateExpenseSummary_aggregatesCategoriesSortsLatestFirstAndComputesSavings() {
        val monthStats = com.example.hajiri.model.MonthlyStats(
            yearMonth = "2026-11",
            baseEarnings = 15000.0,
            otEarnings = 1200.0
        )
        val expenses = listOf(
            com.example.hajiri.model.ExpenseRecord(
                id = "e1",
                amount = 150.0,
                category = com.example.hajiri.model.ExpenseCategory.FOOD.id,
                note = "चाय व खाना",
                dateKey = "2026-11-05"
            ),
            com.example.hajiri.model.ExpenseRecord(
                id = "e2",
                amount = 650.0,
                category = com.example.hajiri.model.ExpenseCategory.TRANSPORT.id,
                note = "पेट्रोल",
                dateKey = "2026-11-14"
            ),
            com.example.hajiri.model.ExpenseRecord(
                id = "e3",
                amount = 200.0,
                category = com.example.hajiri.model.ExpenseCategory.FOOD.id,
                note = "दोपहर का खाना",
                dateKey = "2026-11-10"
            ),
            com.example.hajiri.model.ExpenseRecord(
                id = "e_old",
                amount = 999.0,
                category = com.example.hajiri.model.ExpenseCategory.TOOLS.id,
                note = "अक्टूबर खर्च",
                dateKey = "2026-10-20"
            )
        )

        val summary = HajiriViewModel.calculateExpenseSummary(
            monthKey = "2026-11",
            allExpenses = expenses,
            monthStats = monthStats
        )

        assertEquals(1000.0, summary.totalExpense, 0.01)
        assertEquals(16200.0, summary.monthlyIncome, 0.01)
        assertEquals(15200.0, summary.netSavings, 0.01)
        assertEquals(listOf("e2", "e3", "e1"), summary.entries.map { it.id })

        val transport = summary.categoryBreakdowns.first { it.category == com.example.hajiri.model.ExpenseCategory.TRANSPORT }
        val food = summary.categoryBreakdowns.first { it.category == com.example.hajiri.model.ExpenseCategory.FOOD }
        assertEquals(650.0, transport.totalAmount, 0.01)
        assertEquals(0.65f, transport.percentage, 0.001f)
        assertEquals(350.0, food.totalAmount, 0.01)
        assertEquals(2, food.count)
    }

    @Test
    fun calculateMonthlyStats_separateSiteAttendanceAndCombinedEarnings_preservesLegacySiteWage() {
        val site1 = WorkSite(
            id = "default",
            name = "मुख्य काम",
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            workDays = 26
        )
        val site2 = WorkSite(
            id = "site_new",
            name = "नई साइट",
            wageMode = WageMode.DAILY.id,
            dailyWage = 900.0,
            otRate = 100.0,
            workDays = 26
        )

        // Switching activeSiteId to site_new updates top-level dailyWage to 900.0,
        // but legacy records (blank siteId) must still be attributed & priced under default (600/day).
        val settingsSwitchedToSite2 = UserSettings(
            wageMode = WageMode.DAILY.id,
            dailyWage = 900.0,
            otRate = 100.0,
            activeSiteId = "site_new",
            sites = listOf(site1, site2)
        )

        val attendanceBeforeNewSiteWork = mapOf(
            "2026-12-01" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = ""),
            "2026-12-02" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "default"),
            "2026-12-03" to AttendanceRecord(status = AttendanceStatus.HALF, siteId = ""),
            "2026-12-04" to AttendanceRecord(status = AttendanceStatus.ABSENT, siteId = "default")
        )

        val statsInitial = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-12",
            att = attendanceBeforeNewSiteWork,
            ot = emptyMap(),
            adv = emptyList(),
            sett = settingsSwitchedToSite2
        )

        assertEquals(2, statsInitial.siteBreakdowns.size)
        val bd1 = statsInitial.siteBreakdowns.first { it.siteId == "default" }
        val bd2 = statsInitial.siteBreakdowns.first { it.siteId == "site_new" }

        // Site 1 keeps its 2P, 1A, 1H = 2.5 days @ ₹600 = ₹1500
        assertEquals(2, bd1.presentDays)
        assertEquals(1, bd1.absentDays)
        assertEquals(1, bd1.halfDays)
        assertEquals(2.5f, bd1.workedDays, 0.001f)
        assertEquals(1500.0, bd1.totalEarnings, 0.01)

        // Newly added Site 2 starts with 0 separate attendance & ₹0 earnings
        assertEquals(0, bd2.presentDays)
        assertEquals(0, bd2.absentDays)
        assertEquals(0, bd2.halfDays)
        assertEquals(0.0, bd2.totalEarnings, 0.01)

        // Combined earnings still reflects Site 1's ₹1500
        assertEquals(1500.0, statsInitial.baseEarnings, 0.01)
        assertEquals(1500.0, statsInitial.netTakeHome, 0.01)

        // Now mark 1 Present + 1 Half on Site 2 (1.5 * 900 = 1350) + 2h OT on Site 2 (200)
        val attendanceBothSites = attendanceBeforeNewSiteWork + mapOf(
            "2026-12-05" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_new"),
            "2026-12-06" to AttendanceRecord(status = AttendanceStatus.HALF, siteId = "site_new")
        )
        val otBothSites = mapOf(
            "2026-12-05" to OvertimeRecord(dateKey = "2026-12-05", hours = 2.0, siteId = "site_new")
        )

        val statsCombined = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-12",
            att = attendanceBothSites,
            ot = otBothSites,
            adv = listOf(AdvanceRecord(id = "a1", amount = 500.0, dateKey = "2026-12-05", siteId = "site_new")),
            sett = settingsSwitchedToSite2
        )

        val bd1After = statsCombined.siteBreakdowns.first { it.siteId == "default" }
        val bd2After = statsCombined.siteBreakdowns.first { it.siteId == "site_new" }

        assertEquals(2, bd1After.presentDays)
        assertEquals(1500.0, bd1After.totalEarnings, 0.01)
        assertEquals(0.0, bd1After.advanceAmount, 0.01)
        assertEquals(1500.0, bd1After.netEarnings, 0.01)

        assertEquals(1, bd2After.presentDays)
        assertEquals(1, bd2After.halfDays)
        assertEquals(1550.0, bd2After.totalEarnings, 0.01)
        assertEquals(500.0, bd2After.advanceAmount, 0.01)
        assertEquals(1050.0, bd2After.netEarnings, 0.01)

        // Grand combined totals: 1500 + 1350 = 2850 base, 200 OT, 500 advance -> 2550 take-home
        assertEquals(2850.0, statsCombined.baseEarnings, 0.01)
        assertEquals(200.0, statsCombined.otEarnings, 0.01)
        assertEquals(2550.0, statsCombined.netTakeHome, 0.01)
    }

    @Test
    fun calculateMonthlyStats_siteWisePreviousPendingAndPerSiteSettlement() {
        val siteA = WorkSite(
            id = "site_a",
            name = "साइट A",
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            workDays = 26
        )
        val siteB = WorkSite(
            id = "site_b",
            name = "साइट B",
            wageMode = WageMode.DAILY.id,
            dailyWage = 1000.0,
            otRate = 120.0,
            workDays = 26
        )

        // Sept 2026: 1 day at siteA (600 auto) + manual due 2000 on siteB -> siteA marked settled, siteB unpaid
        // July 2026: standalone manual pending 1500 on siteB (no attendance rows for July)
        val attendance = mapOf(
            "2026-09-10" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_a"),
            "2026-10-01" to AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "site_a")
        )

        val settings = UserSettings(
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            activeSiteId = "site_a",
            sites = listOf(siteA, siteB),
            settledMonths = listOf("2026-09@site_a"),
            monthPayments = mapOf(
                "due@2026-09@site_b" to 2000.0,
                "due@2026-07@site_b" to 1500.0
            )
        )

        val stats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-10",
            att = attendance,
            ot = emptyMap(),
            adv = emptyList(),
            sett = settings
        )

        // Carry forward should exclude settled site_a (600), and sum unpaid manual dues on site_b (2000 + 1500 = 3500)
        assertEquals(3500.0, stats.carryForwardAdded, 0.01)
        assertEquals(2, stats.previousMonthsPendingCount)
        assertEquals(2000.0, stats.previousMonthRawBalance, 0.01)
        assertEquals(600.0, stats.previousMonthPaidAmount, 0.01)
        assertEquals(1, stats.previousPendingSiteBalances.size)
        assertEquals("site_b", stats.previousPendingSiteBalances.first().siteId)
        assertEquals(3500.0, stats.previousPendingSiteBalances.first().remainingAmount, 0.01)
        // Oct base 600 + 3500 carry-forward = 4100
        assertEquals(4100.0, stats.netTakeHome, 0.01)
    }

    @Test
    fun calculateMonthlyStats_siteBreakdownsIncludePreviousPendingForEachSite() {
        val butati = WorkSite(
            id = "butati",
            name = "बुटाटी / संजय भाटी",
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            workDays = 26
        )
        val kuchera = WorkSite(
            id = "kuchera",
            name = "कुचेरा / जयपाल भाटी",
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            workDays = 26
        )

        // Nov 2026: 4 days at butati = 2400 unpaid previous balance
        // Dec 2026: 8 days at butati (4800) - 3000 advance + 2400 prev pending = 4200
        // Dec 2026: 2 days at kuchera (1200) - 1200 advance + 0 prev pending = 0
        val attendance = buildMap {
            for (d in 1..4) {
                put(String.format("2026-11-%02d", d), AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "butati"))
            }
            for (d in 1..8) {
                put(String.format("2026-12-%02d", d), AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "butati"))
            }
            for (d in 9..10) {
                put(String.format("2026-12-%02d", d), AttendanceRecord(status = AttendanceStatus.PRESENT, siteId = "kuchera"))
            }
        }
        val advances = listOf(
            AdvanceRecord(id = "a1", amount = 3000.0, dateKey = "2026-12-05", siteId = "butati"),
            AdvanceRecord(id = "a2", amount = 1200.0, dateKey = "2026-12-10", siteId = "kuchera")
        )
        val settings = UserSettings(
            wageMode = WageMode.DAILY.id,
            dailyWage = 600.0,
            otRate = 80.0,
            activeSiteId = "butati",
            sites = listOf(butati, kuchera)
        )

        val stats = HajiriViewModel.calculateMonthlyStats(
            monthKey = "2026-12",
            att = attendance,
            ot = emptyMap(),
            adv = advances,
            sett = settings
        )

        val butatiBd = stats.siteBreakdowns.first { it.siteId == "butati" }
        val kucheraBd = stats.siteBreakdowns.first { it.siteId == "kuchera" }

        assertEquals(4800.0, butatiBd.totalEarnings, 0.01)
        assertEquals(3000.0, butatiBd.advanceAmount, 0.01)
        assertEquals(2400.0, butatiBd.previousPendingAmount, 0.01)
        assertEquals(4200.0, butatiBd.netEarnings, 0.01)

        assertEquals(1200.0, kucheraBd.totalEarnings, 0.01)
        assertEquals(1200.0, kucheraBd.advanceAmount, 0.01)
        assertEquals(0.0, kucheraBd.previousPendingAmount, 0.01)
        assertEquals(0.0, kucheraBd.netEarnings, 0.01)

        assertEquals(4200.0, stats.netTakeHome, 0.01)
    }
}
