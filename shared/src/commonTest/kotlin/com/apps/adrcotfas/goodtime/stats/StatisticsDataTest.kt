/**
 *     Goodtime Productivity
 *     Copyright (C) Adrian Cotfas
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.apps.adrcotfas.goodtime.stats

import com.apps.adrcotfas.goodtime.common.WorkdayCalendar
import com.apps.adrcotfas.goodtime.common.toEpochMilliseconds
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class StatisticsDataTest {
    @Test
    fun calculateSessionWeightTest() {
        val todayTimestamp = 641131200000L

        // Test case: session from today
        val sessionToday = todayTimestamp
        assertEquals(1f, calculateSessionWeight(sessionToday, todayTimestamp), 0.015f)

        // Test case: session from 12 months ago
        val session12MonthsAgo = todayTimestamp - 365.days.inWholeMilliseconds
        assertEquals(0f, calculateSessionWeight(session12MonthsAgo, todayTimestamp), 0.015f)

        // Test case: session from 9 months ago
        val session9MonthsAgo = todayTimestamp - 9 * 30.days.inWholeMilliseconds
        assertEquals(0.25f, calculateSessionWeight(session9MonthsAgo, todayTimestamp), 0.015f)

        // Test case: session from 6 months ago
        val session6MonthsAgo = todayTimestamp - 6 * 30.days.inWholeMilliseconds
        assertEquals(0.5f, calculateSessionWeight(session6MonthsAgo, todayTimestamp), 0.015f)

        // Test case: session from 3 months ago
        val session3MonthsAgo = todayTimestamp - 3 * 30.days.inWholeMilliseconds
        assertEquals(0.75f, calculateSessionWeight(session3MonthsAgo, todayTimestamp), 0.015f)
    }

    @Test
    fun testIntervals() {
        val localDate = LocalDate(2025, 1, 1)
        val endOfMonth = localDate.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
        assertEquals(endOfMonth, LocalDate(2025, 1, 31))

        val endOfNextMonth = endOfMonth.plus(DatePeriod(months = 1))
        assertEquals(endOfNextMonth, LocalDate(2025, 2, 28))
    }

    @Test
    fun testSplitSessionByHourSingleHourSession() {
        val endDateTime = LocalDateTime(2025, 12, 1, 12, 35)
        val duration = 35L
        val expected = mapOf(12 to 35L)
        assertEquals(expected, splitSessionByHour(endDateTime, duration))
    }

    @Test
    fun testSplitSessionByHourTwoHourSession() {
        val endDateTime = LocalDateTime(2025, 12, 1, 12, 20)
        val duration = 62L
        val expected = mapOf(11 to 42L, 12 to 20L)
        assertEquals(expected, splitSessionByHour(endDateTime, duration))
    }

    @Test
    fun testSplitSessionByHourCrossMidnightSession() {
        val endDateTime = LocalDateTime(2025, 12, 1, 0, 30)
        val duration = 67L
        val expected = mapOf(23 to 37L, 0 to 30L)
        assertEquals(expected, splitSessionByHour(endDateTime, duration))
    }

    @Test
    fun testSplitSessionByHourLongSession() {
        val endDateTime = LocalDateTime(2025, 12, 1, 9, 0)
        val duration = 150L
        val expected = mapOf(6 to 30L, 7 to 60L, 8 to 60L)
        assertEquals(expected, splitSessionByHour(endDateTime, duration))
    }

    @Test
    fun heatmapIgnoresSessionsOlderThanOneYear() {
        val now = Clock.System.now().toEpochMilliseconds()
        val sessions =
            listOf(
                Session.create(timestamp = now - 400.days.inWholeMilliseconds, duration = 600, interruptions = 0, label = "", isWork = true),
                Session.create(timestamp = now - 1.days.inWholeMilliseconds, duration = 60, interruptions = 0, label = "", isWork = true),
            )
        val heatmap = computeStatisticsData(sessions, WorkdayCalendar(0, DayOfWeek.MONDAY, now)).heatmapData
        assertEquals(1, heatmap.size)
        assertTrue(heatmap.values.single() == 1f)
    }

    @Test
    fun totalsCoverEachPeriod() {
        fun session(
            day: LocalDate,
            duration: Long,
            label: String = "a",
            isWork: Boolean = true,
        ) = Session.create(
            timestamp = LocalDateTime(day.year, day.month, day.day, 12, 0).toEpochMilliseconds(),
            duration = duration,
            interruptions = 0,
            label = label,
            isWork = isWork,
        )
        // Wednesday; the week starts on Monday the 17th
        val today = LocalDate(2026, 8, 19)
        val sessions =
            listOf(
                session(today, 1),
                session(today, 2, label = "b"),
                session(today, 100, isWork = false),
                session(LocalDate(2026, 8, 17), 10),
                session(LocalDate(2026, 8, 17), 200, isWork = false),
                session(LocalDate(2026, 8, 16), 20),
                session(LocalDate(2026, 8, 1), 400, isWork = false),
                session(LocalDate(2026, 7, 31), 40),
                session(LocalDate(2020, 1, 1), 80),
                session(LocalDate(2020, 1, 1), 800, isWork = false),
            )
        val now = LocalDateTime(2026, 8, 19, 15, 0).toEpochMilliseconds()
        val totals = computeStatisticsData(sessions, WorkdayCalendar(0, DayOfWeek.MONDAY, now)).overviewData

        val expected =
            mapOf(
                OverviewDurationType.TODAY to PeriodTotals(3, 100, 2, mapOf("a" to 1, "b" to 2)),
                OverviewDurationType.THIS_WEEK to PeriodTotals(13, 300, 3, mapOf("a" to 11, "b" to 2)),
                OverviewDurationType.THIS_MONTH to PeriodTotals(33, 700, 4, mapOf("a" to 31, "b" to 2)),
                OverviewDurationType.TOTAL to PeriodTotals(153, 1500, 6, mapOf("a" to 151, "b" to 0, Label.OTHERS_LABEL_NAME to 2)),
            )
        assertEquals(expected, totals)
    }

    @Test
    fun noSessionsMeanZeroEverywhere() {
        val now = LocalDateTime(2026, 8, 19, 15, 0).toEpochMilliseconds()
        val data = computeStatisticsData(emptyList(), WorkdayCalendar(0, DayOfWeek.MONDAY, now))
        assertEquals(OverviewDurationType.entries.associateWith { PeriodTotals() }, data.overviewData)
        assertEquals((0..23).associateWith { 0f }, data.productiveHoursOfTheDay)
    }

    @Test
    fun heatmapAndProductiveHoursAreRelativeToTheBusiest() {
        fun work(
            day: Int,
            hour: Int,
            duration: Long,
        ) = Session.create(
            timestamp = LocalDateTime(2026, 8, day, hour, 0).toEpochMilliseconds(),
            duration = duration,
            interruptions = 0,
            label = "a",
            isWork = true,
        )
        val now = LocalDateTime(2026, 8, 19, 15, 0).toEpochMilliseconds()
        val sessions = listOf(work(18, 10, 30), work(19, 10, 20), work(19, 12, 40))
        val data = computeStatisticsData(sessions, WorkdayCalendar(0, DayOfWeek.MONDAY, now))

        assertEquals(mapOf(LocalDate(2026, 8, 18) to 0.5f, LocalDate(2026, 8, 19) to 1f), data.heatmapData)
        assertEquals(1f, data.productiveHoursOfTheDay.getValue(9))
        assertEquals(0.8f, data.productiveHoursOfTheDay.getValue(11), 0.01f)
        assertEquals(0f, data.productiveHoursOfTheDay.getValue(12))
    }
}
