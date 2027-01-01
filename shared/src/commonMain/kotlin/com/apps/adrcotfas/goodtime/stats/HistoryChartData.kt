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
import com.apps.adrcotfas.goodtime.common.firstDayOfThisQuarter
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

data class HistoryChartData(
    val x: List<Long> = emptyList(),
    val y: Map<String, List<Long>> = emptyMap(),
    val type: HistoryIntervalType = HistoryIntervalType.DAYS,
    val isLineChart: Boolean = true,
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
    calendar: WorkdayCalendar,
    type: HistoryIntervalType,
    overviewType: OverviewType,
    isLineChart: Boolean,
): HistoryChartData {
    // timestamp to (label to duration)
    val intermediateData = mutableMapOf<LocalDate, MutableMap<String, Long>>()

    // Initialize the data with zeros to default label
    val lastInterval = type.startOf(calendar.today, calendar)
    for (i in type.count downTo 0) {
        intermediateData[type.stepBack(lastInterval, i)] =
            (if (isLineChart) listOf(Label.DEFAULT_LABEL_NAME) else labels).associateWith { 0L }.toMutableMap()
    }

    sessions.forEach { session ->
        if (session.isWork) {
            val interval = type.startOf(calendar.dateOf(session.timestamp), calendar)
            val label = if (isLineChart) Label.DEFAULT_LABEL_NAME else session.label
            intermediateData[interval]?.let {
                it[label] = (it[label] ?: 0L) + if (overviewType == OverviewType.TIME) session.duration else 1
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

    return HistoryChartData(x = x, y = y, type = type, isLineChart = isLineChart)
}

private val HistoryIntervalType.count: Int
    get() = when (this) {
        HistoryIntervalType.DAYS -> NUM_DAYS
        HistoryIntervalType.WEEKS -> NUM_WEEKS
        HistoryIntervalType.MONTHS -> NUM_MONTHS
        HistoryIntervalType.QUARTERS -> NUM_QUARTERS
        HistoryIntervalType.YEARS -> NUM_YEARS
    }

private fun HistoryIntervalType.stepBack(
    date: LocalDate,
    steps: Int,
): LocalDate = date.minus(
    when (this) {
        HistoryIntervalType.DAYS -> DatePeriod(days = steps)
        HistoryIntervalType.WEEKS -> DatePeriod(days = steps * 7)
        HistoryIntervalType.MONTHS -> DatePeriod(months = steps)
        HistoryIntervalType.QUARTERS -> DatePeriod(months = steps * 3)
        HistoryIntervalType.YEARS -> DatePeriod(years = steps)
    },
)

private fun HistoryIntervalType.startOf(
    date: LocalDate,
    calendar: WorkdayCalendar,
): LocalDate = when (this) {
    HistoryIntervalType.DAYS -> date
    HistoryIntervalType.WEEKS -> calendar.startOfWeek(date)
    HistoryIntervalType.MONTHS -> LocalDate(date.year, date.month, 1)
    HistoryIntervalType.QUARTERS -> date.firstDayOfThisQuarter()
    HistoryIntervalType.YEARS -> LocalDate(date.year, 1, 1)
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
