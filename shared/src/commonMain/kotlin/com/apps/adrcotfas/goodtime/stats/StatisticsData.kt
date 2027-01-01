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

import com.apps.adrcotfas.goodtime.common.Time
import com.apps.adrcotfas.goodtime.common.Time.toLocalDateTime
import com.apps.adrcotfas.goodtime.common.WorkdayCalendar
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

data class PeriodTotals(
    val work: Long = 0,
    val breaks: Long = 0,
    val workSessions: Int = 0,
    // TODO: consider including the color index in this map
    val workPerLabel: Map<String, Long> = emptyMap(),
)

typealias OverviewData = Map<OverviewDurationType, PeriodTotals>

typealias HeatmapData = Map<LocalDate, Float>

typealias ProductiveHoursOfTheDay = Map<Int, Float>

data class StatisticsData(
    val today: LocalDate = Time.currentDateTime().date,
    val overviewData: OverviewData = OverviewDurationType.entries.associateWith { PeriodTotals() },
    val heatmapData: HeatmapData = emptyMap(),
    val productiveHoursOfTheDay: ProductiveHoursOfTheDay = emptyMap(),
)

fun computeStatisticsData(
    sessions: List<Session>,
    calendar: WorkdayCalendar,
): StatisticsData {
    val today = calendar.today
    val oneYearAgo = today.minus(DatePeriod(years = 1))
    val sessionsPerDay = sessions.groupBy { calendar.dateOf(it.timestamp) }

    val heatmapData = mutableMapOf<LocalDate, Float>()
    val productiveHoursOfTheDay = (0..23).associateWith { 0f }.toMutableMap()

    sessionsPerDay.filterKeys { it in oneYearAgo..today }.forEach { (date, daySessions) ->
        val workSessions = daySessions.filter { it.isWork }
        if (workSessions.isNotEmpty()) {
            heatmapData[date] = workSessions.sumOf { it.duration }.toFloat()
        }
        workSessions.forEach { session ->
            val weight = calculateSessionWeight(session.timestamp, calendar.startOfToday)
            splitSessionByHour(toLocalDateTime(session.timestamp), session.duration).forEach { (hour, value) ->
                productiveHoursOfTheDay[hour] = productiveHoursOfTheDay.getValue(hour) + value * weight
            }
        }
    }

    return StatisticsData(
        today = today,
        overviewData =
        OverviewDurationType.entries.associateWith { period ->
            sessionsPerDay.filterKeys { calendar.isIn(period, it) }.values.flatten().totals()
        },
        heatmapData = heatmapData.normalized(atLeast = 1f),
        productiveHoursOfTheDay = productiveHoursOfTheDay.normalized(),
    )
}

private fun List<Session>.totals(): PeriodTotals {
    val (work, breaks) = partition { it.isWork }
    return PeriodTotals(
        work = work.sumOf { it.duration },
        breaks = breaks.sumOf { it.duration },
        workSessions = work.size,
        workPerLabel = aggregateDataIfNeeded(work.groupBy { it.label }.mapValues { (_, sessions) -> sessions.sumOf { it.duration } }),
    )
}

private fun <K> Map<K, Float>.normalized(atLeast: Float = 0f): Map<K, Float> {
    val max = maxOf(atLeast, values.maxOrNull() ?: 0f)
    return if (max == 0f) this else mapValues { (_, value) -> (value / max).coerceIn(0f, 1f) }
}

fun splitSessionByHour(
    dateTime: LocalDateTime,
    durationMinutes: Long,
): Map<Int, Long> {
    val timezone = TimeZone.currentSystemDefault()
    val result = mutableMapOf<Int, Long>()
    var remainingDuration = durationMinutes
    var currentDateTime =
        dateTime.toInstant(timezone).minus(durationMinutes.minutes).toLocalDateTime(timezone)

    while (remainingDuration > 0) {
        val currentHour = currentDateTime.hour
        val minutesInCurrentHour = 60 - currentDateTime.minute
        val minutesToAdd = minOf(remainingDuration, minutesInCurrentHour.toLong())

        result[currentHour] = (result[currentHour] ?: 0) + minutesToAdd

        remainingDuration -= minutesToAdd
        currentDateTime =
            currentDateTime.toInstant(timezone).plus(minutesToAdd.minutes).toLocalDateTime(timezone)
    }

    return result
}

/**
 * The older the session, the less weight it has.
 * For a session from 365 days ago, the weight is 0. For a session from today, the weight is 1.
 */
fun calculateSessionWeight(
    sessionTimestamp: Long,
    todayTimestamp: Long,
): Float {
    val daysDifference = (todayTimestamp - sessionTimestamp).milliseconds.inWholeDays
    return (365 - daysDifference).coerceIn(0L, 365L) / 365f
}
