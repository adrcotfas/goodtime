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
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.data.settings.HistoryIntervalType
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import com.apps.adrcotfas.goodtime.data.settings.OverviewType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkdayBucketsTest {
    private val original = TimeZone.getDefault()
    private val fiveAm = 5 * 3600

    @BeforeTest
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

    @AfterTest
    fun tearDown() = TimeZone.setDefault(original)

    @Test
    fun `session after the workday start belongs to the day clocks go forward`() = assertBucket(
        session = LocalDateTime(2024, 3, 10, 5, 30),
        now = LocalDateTime(2024, 3, 10, 12, 0),
        expected = LocalDate(2024, 3, 10),
    )

    @Test
    fun `session before the workday start belongs to the day before clocks go back`() = assertBucket(
        session = LocalDateTime(2020, 11, 1, 4, 30),
        now = LocalDateTime(2020, 11, 1, 12, 0),
        expected = LocalDate(2020, 10, 31),
    )

    @Test
    fun `history ends with the previous month before the workday start`() {
        val now = LocalDateTime(2024, 7, 1, 2, 0)
        assertEquals(LocalDate(2024, 6, 1).toEpochMilliseconds(), history(now, now, HistoryIntervalType.MONTHS).x.last())
    }

    @Test
    fun `today is the previous day until the workday starts`() {
        fun todayAt(now: LocalDateTime) = computeStatisticsData(emptyList(), calendar(now)).today

        assertEquals(LocalDate(2024, 6, 30), todayAt(LocalDateTime(2024, 7, 1, 4, 59)))
        assertEquals(LocalDate(2024, 7, 1), todayAt(LocalDateTime(2024, 7, 1, 5, 0)))
    }

    @Test
    fun `a session in the next workday is not part of today`() {
        val now = LocalDateTime(2024, 7, 1, 2, 0)
        val session = LocalDateTime(2024, 7, 1, 10, 0)
        val data = computeStatisticsData(listOf(workSession(session)), calendar(now))

        assertEquals(0L, data.overviewData.getValue(OverviewDurationType.TODAY).work)
        assertEquals(0L, data.overviewData.getValue(OverviewDurationType.THIS_WEEK).work)
        assertEquals(0L, data.overviewData.getValue(OverviewDurationType.THIS_MONTH).work)
        assertEquals(25L, data.overviewData.getValue(OverviewDurationType.TOTAL).work)
        assertEquals(emptySet(), data.heatmapData.keys)
        assertEquals(0L, history(session, now, HistoryIntervalType.DAYS).y.getValue("a").sum())
    }

    private fun assertBucket(
        session: LocalDateTime,
        now: LocalDateTime,
        expected: LocalDate,
    ) {
        val heatmap = computeStatisticsData(listOf(workSession(session)), calendar(now)).heatmapData
        assertEquals(setOf(expected), heatmap.keys)

        val history = history(session, now, HistoryIntervalType.DAYS)
        val index = history.y.getValue("a").indexOfFirst { it > 0 }
        assertEquals(expected.toEpochMilliseconds(), history.x[index])
    }

    private fun history(
        session: LocalDateTime,
        now: LocalDateTime,
        type: HistoryIntervalType,
    ) = computeHistoryChartData(
        sessions = listOf(workSession(session)),
        labels = listOf("a"),
        calendar = calendar(now),
        type = type,
        overviewType = OverviewType.TIME,
        isLineChart = false,
    )

    private fun calendar(now: LocalDateTime) = WorkdayCalendar(fiveAm, DayOfWeek.MONDAY, now.toEpochMilliseconds())

    private fun workSession(at: LocalDateTime) = Session.create(timestamp = at.toEpochMilliseconds(), duration = 25, interruptions = 0, label = "a", isWork = true)
}
