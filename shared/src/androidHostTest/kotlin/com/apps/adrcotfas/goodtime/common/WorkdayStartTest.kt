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
import kotlinx.datetime.LocalDateTime
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkdayStartTest {
    @Test
    fun `workday starts at the configured local time across daylight saving changes`() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val fiveAm = 5 * 3600
            val spring = LocalDateTime(2024, 3, 10, 12, 0)
            val fall = LocalDateTime(2020, 11, 1, 12, 0)

            assertEquals(
                LocalDateTime(2024, 3, 10, 5, 0),
                Time.toLocalDateTime(Time.startOfTodayAdjusted(fiveAm, spring)),
            )
            assertEquals(
                LocalDateTime(2024, 3, 10, 5, 0),
                Time.startOfThisWeekAdjusted(DayOfWeek.SUNDAY, fiveAm, spring),
            )
            assertEquals(
                LocalDateTime(2020, 11, 1, 5, 0),
                Time.startOfThisMonth(fiveAm, fall),
            )
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
