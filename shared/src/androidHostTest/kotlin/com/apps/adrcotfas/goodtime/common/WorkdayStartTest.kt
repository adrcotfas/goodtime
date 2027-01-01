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

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class WorkdayStartTest {
    private val original = TimeZone.getDefault()

    @BeforeTest
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

    @AfterTest
    fun tearDown() = TimeZone.setDefault(original)

    @Test
    fun `workday starts at the configured local time across daylight saving changes`() {
        listOf(LocalDate(2024, 3, 10), LocalDate(2020, 11, 1)).forEach { date ->
            val noon = LocalDateTime(date, LocalTime(12, 0)).toEpochMilliseconds()
            val calendar = calendar(LocalTime(5, 0), noon)
            assertEquals(date, calendar.today)
            assertEquals(LocalDateTime(date, LocalTime(5, 0)), Time.toLocalDateTime(calendar.startOfToday))
        }
    }

    @Test
    fun `day and start of today agree when the workday starts inside a clock change`() {
        // 02:30 does not exist on 2024-03-10; 01:30 happens twice on 2020-11-01
        assertDayMatchesStartOfToday(LocalTime(2, 30), Instant.parse("2024-03-10T17:00:00Z"))
        assertDayMatchesStartOfToday(LocalTime(1, 30), Instant.parse("2020-11-01T17:00:00Z"))
    }

    private fun assertDayMatchesStartOfToday(
        workdayStart: LocalTime,
        now: Instant,
    ) {
        val calendar = calendar(workdayStart, now.toEpochMilliseconds())
        for (minutes in 0 until 12 * 60) {
            val timestamp = now.toEpochMilliseconds() - minutes * 60_000L
            assertEquals(
                timestamp >= calendar.startOfToday,
                calendar.dateOf(timestamp) == calendar.today,
                "at ${Instant.fromEpochMilliseconds(timestamp)}",
            )
        }
    }

    private fun calendar(
        workdayStart: LocalTime,
        now: Long,
    ) = WorkdayCalendar(workdayStart.toSecondOfDay(), DayOfWeek.MONDAY, now)
}
