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

import com.apps.adrcotfas.goodtime.common.Time.currentDateTime
import com.apps.adrcotfas.goodtime.common.Time.toLocalDateTime
import com.apps.adrcotfas.goodtime.common.firstDayOfThisQuarter
import com.apps.adrcotfas.goodtime.common.firstDayOfWeekInThisWeek
import com.apps.adrcotfas.goodtime.common.toEpochMilliseconds
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.data.settings.HistoryIntervalType
import com.apps.adrcotfas.goodtime.data.settings.OverviewType
import com.apps.adrcotfas.goodtime.stats.HistoryChartData.Companion.NUM_DAYS
import com.apps.adrcotfas.goodtime.stats.HistoryChartData.Companion.NUM_MONTHS
import com.apps.adrcotfas.goodtime.stats.HistoryChartData.Companion.NUM_QUARTERS
import com.apps.adrcotfas.goodtime.stats.HistoryChartData.Companion.NUM_WEEKS
import com.apps.adrcotfas.goodtime.stats.HistoryChartData.Companion.NUM_YEARS
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.time.Duration.Companion.seconds

data class HistoryChartData(
    val x: List<Long> = emptyList(),
    val y: Map<String, List<Long>> = emptyMap(),
) {
    companion object {
        const val NUM_DAYS = 365
        const val NUM_WEEKS = 105
        const val NUM_MONTHS = 24
        const val NUM_QUARTERS = 20
        const val NUM_YEARS = 10
    }
}

fun computeHistoryChartData(
    sessions: List<Session>,
    labels: List<String>,
    workDayStart: Int,
    firstDayOfWeek: DayOfWeek,
    type: HistoryIntervalType,
    overviewType: OverviewType,
    aggregate: Boolean,
): HistoryChartData {
    val today = currentDateTime().date

    data class IterationData(
        val intervalStart: LocalDate,
        val intervalLength: Int,
        val step: DatePeriod,
    )

    val iterationData: IterationData =
        when (type) {
            HistoryIntervalType.DAYS -> {
                IterationData(
                    intervalStart = today.minus(DatePeriod(days = NUM_DAYS)),
                    intervalLength = NUM_DAYS,
                    step = DatePeriod(days = 1),
                )
            }

            HistoryIntervalType.WEEKS -> {
                IterationData(
                    intervalStart =
                    today
                        .firstDayOfWeekInThisWeek(firstDayOfWeek)
                        .minus(DatePeriod(days = NUM_WEEKS * 7)),
                    intervalLength = NUM_WEEKS,
                    step = DatePeriod(days = 7),
                )
            }

            HistoryIntervalType.MONTHS -> {
                IterationData(
                    intervalStart =
                    LocalDate(
                        today.year,
                        today.month,
                        1,
                    ).minus(DatePeriod(months = NUM_MONTHS)),
                    intervalLength = NUM_MONTHS,
                    step = DatePeriod(months = 1),
                )
            }

            HistoryIntervalType.QUARTERS -> {
                IterationData(
                    intervalStart =
                    today
                        .firstDayOfThisQuarter()
                        .minus(DatePeriod(months = NUM_QUARTERS * 3)),
                    intervalLength = NUM_QUARTERS,
                    step = DatePeriod(months = 3),
                )
            }

            HistoryIntervalType.YEARS -> {
                IterationData(
                    intervalStart =
                    LocalDate(
                        today.year,
                        1,
                        1,
                    ).minus(DatePeriod(years = NUM_YEARS)),
                    intervalLength = NUM_YEARS,
                    step = DatePeriod(years = 1),
                )
            }
        }

    // timestamp to (label to duration)
    val intermediateData = mutableMapOf<LocalDate, MutableMap<String, Long>>()

    // Initialize the data with zeros to default label
    var tmpDate = iterationData.intervalStart
    repeat(iterationData.intervalLength + 1) {
        intermediateData[tmpDate] =
            (if (aggregate) listOf(Label.DEFAULT_LABEL_NAME) else labels).associateWith { 0L }.toMutableMap()
        tmpDate = tmpDate.plus(iterationData.step)
    }

    val workDayStartMillis = workDayStart.seconds.inWholeMilliseconds

    // day to (label to duration)
    val dailyData = mutableMapOf<LocalDate, MutableMap<String, Long>>()
    sessions.forEach { session ->
        if (session.isWork) {
            val label = if (aggregate) Label.DEFAULT_LABEL_NAME else session.label
            if (overviewType == OverviewType.TIME) {
                session.dailyContributions(workDayStartMillis).forEach { (date, duration) ->
                    if (duration > 0) {
                        dailyData.getOrPut(date) { mutableMapOf() }.merge(label, duration, Long::plus)
                    }
                }
            } else {
                val date = toLocalDateTime(session.timestamp - workDayStartMillis).date
                dailyData.getOrPut(date) { mutableMapOf() }.merge(label, 1L, Long::plus)
            }
        }
    }

    dailyData.forEach { (date, values) ->
        val dateToConsider =
            when (type) {
                HistoryIntervalType.DAYS -> date
                HistoryIntervalType.WEEKS -> date.firstDayOfWeekInThisWeek(firstDayOfWeek)
                HistoryIntervalType.MONTHS -> LocalDate(date.year, date.month, 1)
                HistoryIntervalType.QUARTERS -> date.firstDayOfThisQuarter()
                HistoryIntervalType.YEARS -> LocalDate(date.year, 1, 1)
            }
        val valuesToAdd =
            if (overviewType == OverviewType.TIME) {
                values.cappedToDayLimit()
            } else {
                values
            }
        intermediateData[dateToConsider]?.let { bucket ->
            valuesToAdd.forEach { (label, duration) ->
                bucket[label] = (bucket[label] ?: 0L) + duration
            }
        }
    }
    val aggregatedData = intermediateData.mapValues { aggregateDataIfNeeded(it.value) }

    val x = aggregatedData.keys.map { it.toEpochMilliseconds() }
    val y = mutableMapOf<String, MutableList<Long>>()
    aggregatedData.values.forEachIndexed { index, values ->
        values.forEach { (label, duration) ->
            y.getOrPut(label) { MutableList(x.size) { 0L } }[index] = duration
        }
    }

    return HistoryChartData(x = x, y = y)
}

/** The maximum amount of time that can be credited to a single day. */
const val MAX_MINUTES_PER_DAY = 24L * 60L

/**
 * Upper bound for the y axis: a day can't hold more than 24 hours, a week more than
 * 7 days, and so on. This is only a limit; the actual scale stays proportional to
 * the data until it reaches this bound.
 */
val HistoryIntervalType.maxDurationMinutes: Long
    get() = when (this) {
        HistoryIntervalType.DAYS -> MAX_MINUTES_PER_DAY
        HistoryIntervalType.WEEKS -> 7 * MAX_MINUTES_PER_DAY
        HistoryIntervalType.MONTHS -> 31 * MAX_MINUTES_PER_DAY
        HistoryIntervalType.QUARTERS -> 92 * MAX_MINUTES_PER_DAY
        HistoryIntervalType.YEARS -> 366 * MAX_MINUTES_PER_DAY
    }

/**
 * Splits a session's duration across the (work day adjusted) days it spans.
 *
 * The session's start is derived from its end timestamp and the time it actually
 * occupied (duration + interruptions). A timer started at 12:00 on Saturday and
 * stopped at 12:00 on Monday therefore contributes 12h to Saturday, 24h to Sunday
 * and 12h to Monday, instead of crediting the whole 48h to Monday.
 */
private fun Session.dailyContributions(workDayStartMillis: Long): List<Pair<LocalDate, Long>> {
    if (duration <= 0L) return emptyList()

    val span = (duration + interruptions) * 60_000L
    val start = timestamp - span
    val endDate = toLocalDateTime(timestamp - workDayStartMillis).date
    if (span <= 0L || start >= timestamp) return listOf(endDate to duration)

    val segments = mutableListOf<Pair<LocalDate, Long>>()
    var cursor = start
    while (cursor < timestamp) {
        val date = toLocalDateTime(cursor - workDayStartMillis).date
        val nextDayStart = date.plus(DatePeriod(days = 1)).toEpochMilliseconds() + workDayStartMillis
        val segmentEnd = minOf(timestamp, nextDayStart)
        if (segmentEnd <= cursor) break
        segments += date to (segmentEnd - cursor)
        cursor = segmentEnd
    }
    if (segments.isEmpty()) return listOf(endDate to duration)

    val totalSpan = segments.sumOf { it.second }
    val contributions = segments.map { (date, length) -> date to duration * length / totalSpan }.toMutableList()
    val remainder = duration - contributions.sumOf { it.second }
    if (remainder != 0L) {
        val index = contributions.indexOfLast { it.second > 0 }.takeIf { it >= 0 } ?: contributions.lastIndex
        contributions[index] = contributions[index].let { (date, value) -> date to (value + remainder) }
    }
    return contributions
}

/** Makes sure that the sum of [this] doesn't exceed [MAX_MINUTES_PER_DAY], keeping the label proportions. */
private fun Map<String, Long>.cappedToDayLimit(): Map<String, Long> {
    val total = values.sum()
    if (total <= MAX_MINUTES_PER_DAY) return this

    val factor = MAX_MINUTES_PER_DAY.toDouble() / total
    val capped = entries.associateTo(LinkedHashMap(size)) { (label, value) -> label to (value * factor).toLong() }
    val remainder = MAX_MINUTES_PER_DAY - capped.values.sum()
    if (remainder > 0) {
        val (label, value) = capped.maxBy { it.value }
        capped[label] = value + remainder
    }
    return capped
}

/**
 * Groups values below [threshold] and anything beyond the top [maxLabels] into an "Others" label.
 */
fun aggregateDataIfNeeded(
    data: Map<String, Long>,
    threshold: Double = 0.02,
    maxLabels: Int = 8,
): Map<String, Long> {
    if (data.isEmpty()) return data

    val totalValue = data.values.sum()
    if (totalValue == 0L) return data

    val keptKeys =
        data.entries
            .filter { it.value.toDouble() / totalValue >= threshold }
            .sortedByDescending { it.value }
            .take(maxLabels)
            .map { it.key }
            .toSet()
    if (keptKeys.size == data.size) return data

    val result = LinkedHashMap<String, Long>(data.size + 1)
    var othersSum = 0L

    data.forEach { (key, value) ->
        if (key in keptKeys) {
            result[key] = value
        } else {
            othersSum += value
            result[key] = 0
        }
    }

    if (othersSum > 0) {
        result[Label.OTHERS_LABEL_NAME] = othersSum
    }
    return result
}
