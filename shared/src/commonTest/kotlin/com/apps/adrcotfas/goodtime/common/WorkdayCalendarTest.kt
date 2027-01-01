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
package com.apps.adrcotfas.goodtime.common

import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType.THIS_MONTH
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType.THIS_WEEK
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType.TODAY
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType.TOTAL
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkdayCalendarTest {
    private fun at(
        date: String,
        hour: Int,
        minute: Int = 0,
    ) = LocalDateTime(LocalDate.parse(date), LocalTime(hour, minute)).toEpochMilliseconds()

    private fun calendar(
        now: Long,
        workdayStartHour: Int = 6,
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    ) = WorkdayCalendar(LocalTime(workdayStartHour, 0).toSecondOfDay(), firstDayOfWeek, now)

    @Test
    fun `before the workday start it is still the previous day`() {
        listOf(at("2026-07-25", 0, 30), at("2026-07-25", 5, 59)).forEach { now ->
            assertEquals(LocalDate(2026, 7, 24), calendar(now).today)
            assertEquals(at("2026-07-24", 6), calendar(now).startOfToday)
        }
    }

    @Test
    fun `from the workday start on it is the current day`() {
        listOf(at("2026-07-25", 6), at("2026-07-25", 23, 30)).forEach { now ->
            assertEquals(LocalDate(2026, 7, 25), calendar(now).today)
            assertEquals(at("2026-07-25", 6), calendar(now).startOfToday)
        }
    }

    @Test
    fun `a midnight workday start follows the calendar day`() {
        val calendar = calendar(at("2026-07-25", 0, 30), workdayStartHour = 0)
        assertEquals(LocalDate(2026, 7, 25), calendar.today)
        assertEquals(at("2026-07-25", 0), calendar.startOfToday)
    }

    @Test
    fun `periods follow the workday around the start of a week`() {
        // 2026-07-20 is a Monday
        val beforeStart = calendar(at("2026-07-20", 3))
        assertEquals(setOf(THIS_WEEK, THIS_MONTH, TOTAL), beforeStart.periodsOf(at("2026-07-13", 6)))
        assertEquals(setOf(THIS_MONTH, TOTAL), beforeStart.periodsOf(at("2026-07-13", 5)))

        val afterStart = calendar(at("2026-07-20", 7))
        assertEquals(setOf(TODAY, THIS_WEEK, THIS_MONTH, TOTAL), afterStart.periodsOf(at("2026-07-20", 6)))
        assertEquals(setOf(THIS_MONTH, TOTAL), afterStart.periodsOf(at("2026-07-20", 5)))
    }

    @Test
    fun `periods follow the workday around the start of a month`() {
        val beforeStart = calendar(at("2026-07-01", 3))
        assertEquals(setOf(THIS_MONTH, TOTAL), beforeStart.periodsOf(at("2026-06-01", 6)))
        assertEquals(setOf(TOTAL), beforeStart.periodsOf(at("2026-06-01", 5)))

        val afterStart = calendar(at("2026-07-01", 9))
        assertEquals(setOf(THIS_WEEK, TOTAL), afterStart.periodsOf(at("2026-06-30", 9)))
        assertEquals(setOf(TOTAL), afterStart.periodsOf(at("2025-07-01", 9)))
    }

    @Test
    fun `the week starts on the configured day`() {
        // 2026-07-19 is a Sunday
        val now = at("2026-07-20", 12)
        val sunday = at("2026-07-19", 12)
        assertEquals(true, THIS_WEEK in calendar(now, firstDayOfWeek = DayOfWeek.SUNDAY).periodsOf(sunday))
        assertEquals(false, THIS_WEEK in calendar(now, firstDayOfWeek = DayOfWeek.MONDAY).periodsOf(sunday))
    }

    private fun WorkdayCalendar.periodsOf(timestamp: Long) = OverviewDurationType.entries.filter { isIn(it, dateOf(timestamp)) }.toSet()
}
