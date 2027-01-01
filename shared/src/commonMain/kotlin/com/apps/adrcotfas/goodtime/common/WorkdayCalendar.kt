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

import com.apps.adrcotfas.goodtime.common.Time.toLocalDateTime
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus

/**
 * Decides which day, and which period relative to [now], a moment belongs to.
 * A day lasts from [workdayStart] (in seconds of the day) until the next day's workday start.
 */
class WorkdayCalendar(
    workdayStart: Int,
    private val firstDayOfWeek: DayOfWeek,
    now: Long,
) {
    private val workdayStart = LocalTime.fromSecondOfDay(workdayStart)

    val today: LocalDate = dateOf(now)
    val startOfToday: Long = startOf(today)

    fun dateOf(timestamp: Long): LocalDate {
        val date = toLocalDateTime(timestamp).date
        return if (timestamp < startOf(date)) date.minus(DatePeriod(days = 1)) else date
    }

    fun startOfWeek(date: LocalDate): LocalDate = date.firstDayOfWeekInThisWeek(firstDayOfWeek)

    fun isIn(
        period: OverviewDurationType,
        date: LocalDate,
    ): Boolean = when (period) {
        OverviewDurationType.TODAY -> date == today
        OverviewDurationType.THIS_WEEK -> startOfWeek(date) == startOfWeek(today)
        OverviewDurationType.THIS_MONTH -> date.year == today.year && date.month == today.month
        OverviewDurationType.TOTAL -> true
    }

    private fun startOf(date: LocalDate): Long = date.atTime(workdayStart).toEpochMilliseconds()
}
