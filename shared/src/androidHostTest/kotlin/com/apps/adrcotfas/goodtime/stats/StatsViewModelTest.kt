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

import androidx.paging.testing.asSnapshot
import app.cash.turbine.test
import com.apps.adrcotfas.goodtime.common.toEpochMilliseconds
import com.apps.adrcotfas.goodtime.data.local.LocalDataRepository
import com.apps.adrcotfas.goodtime.data.local.LocalDataRepositoryImpl
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.model.Session
import com.apps.adrcotfas.goodtime.data.model.toLocal
import com.apps.adrcotfas.goodtime.data.settings.HistoryIntervalType
import com.apps.adrcotfas.goodtime.data.settings.OverviewDurationType
import com.apps.adrcotfas.goodtime.data.settings.OverviewType
import com.apps.adrcotfas.goodtime.data.settings.SettingsRepository
import com.apps.adrcotfas.goodtime.fakes.FakeLabelDao
import com.apps.adrcotfas.goodtime.fakes.FakeSessionDao
import com.apps.adrcotfas.goodtime.fakes.FakeSettingsRepository
import com.apps.adrcotfas.goodtime.fakes.FakeTimeFormatProvider
import com.apps.adrcotfas.goodtime.fakes.FakeTimeProvider
import com.apps.adrcotfas.goodtime.fakes.FakeTimerProfileDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var fakeSessionDao: FakeSessionDao
    private lateinit var fakeLabelDao: FakeLabelDao
    private lateinit var fakeTimerProfileDao: FakeTimerProfileDao
    private lateinit var localDataRepository: LocalDataRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var timeFormatProvider: FakeTimeFormatProvider

    private lateinit var viewModel: StatisticsViewModel

    @BeforeTest
    fun setup() = runTest(testDispatcher) {
        Dispatchers.setMain(testDispatcher)
        fakeSessionDao = FakeSessionDao()
        fakeLabelDao = FakeLabelDao()
        timeProvider = FakeTimeProvider()
        timeFormatProvider = FakeTimeFormatProvider()
        fakeTimerProfileDao = FakeTimerProfileDao()
        settingsRepository = FakeSettingsRepository()
        localDataRepository =
            LocalDataRepositoryImpl(
                fakeSessionDao,
                fakeLabelDao,
                fakeTimerProfileDao,
                settingsRepository,
                this,
            )
        viewModel =
            StatisticsViewModel(
                localDataRepository,
                settingsRepository,
                timeProvider,
                timeFormatProvider,
                testDispatcher,
            )
        populateRepo()

        viewModel.uiState.test {
            var state = awaitItem()
            while (state.labels.isEmpty()) state = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Add and delete the same session`() = runTest {
        var sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.isNotEmpty() }
        val sessionsSize = sessions.size
        val originalIds = sessions.map { it.id }.toSet()
        viewModel.onAddEditSession()
        viewModel.saveSession()
        advanceUntilIdle()
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessionsSize + 1 == sessions.size }

        val newSessionId = sessions.map { it.id }.single { it !in originalIds }
        viewModel.toggleSessionIsSelected(newSessionId)
        viewModel.deleteSelectedSessions()
        advanceUntilIdle()
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessionsSize == sessions.size }
    }

    @Test
    fun `Select all sessions and delete`() = runTest {
        var sessions = viewModel.pagedSessions.asSnapshot()
        val sessionsSize = sessions.size
        viewModel.selectAllSessions(sessionsSize)
        viewModel.deleteSelectedSessions()
        advanceUntilIdle()
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.isEmpty() }
    }

    @Test
    fun `Select all sessions except one and delete`() = runTest {
        var sessions = viewModel.pagedSessions.asSnapshot()
        val sessionsSize = sessions.size
        viewModel.selectAllSessions(sessionsSize)
        viewModel.toggleSessionIsSelected(1)
        viewModel.deleteSelectedSessions()
        advanceUntilIdle()
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.first().id == 1L }
    }

    @Test
    fun `Select label A and delete all`() = runTest {
        viewModel.setSelectedLabels(listOf("A"))
        advanceUntilIdle()
        val selected = viewModel.uiState.value.selectedLabels
        assertEquals(selected, listOf("A"))
        var sessions = viewModel.pagedSessions.asSnapshot()

        assertTrue { sessions.size == 3 }
        viewModel.selectAllSessions(sessions.size)
        viewModel.deleteSelectedSessions()
        advanceUntilIdle()
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.isEmpty() }

        viewModel.setSelectedLabels(listOf("A", "B", "C"))
        sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.firstOrNull { it.label == "A" } == null }
        assertTrue { sessions.size == 6 }
    }

    @Test
    fun `Bulk edit label`() = runTest {
        viewModel.selectAllSessions(viewModel.pagedSessions.asSnapshot().size)
        viewModel.setSelectedLabelToBulkEdit("B")
        viewModel.bulkEditLabel()
        advanceUntilIdle()
        val sessions = viewModel.pagedSessions.asSnapshot()
        assertTrue { sessions.firstOrNull { it.label == "A" } == null }
        assertTrue { sessions.size == 9 }
        assertTrue { sessions.firstOrNull { it.label != "B" } == null }
    }

    @Test
    fun `Select all with breaks hidden leaves the hidden breaks alone`() = runTest {
        fakeSessionDao.insert(Session.default().copy(id = 10, label = "A", isWork = false).toLocal())
        fakeSessionDao.insert(Session.default().copy(id = 11, label = "B", isWork = false).toLocal())
        val visible = viewModel.pagedSessions.asSnapshot()
        assertTrue { visible.none { !it.isWork } }

        viewModel.selectAllSessions(visible.size)
        viewModel.toggleSessionIsSelected(1)
        viewModel.setSelectedLabelToBulkEdit("C")
        viewModel.bulkEditLabel()
        advanceUntilIdle()
        assertEquals(
            listOf("A", "B"),
            localDataRepository.selectAllSessions().first().filter { !it.isWork }.map { it.label },
        )

        viewModel.selectAllSessions(visible.size)
        viewModel.deleteSelectedSessions()
        advanceUntilIdle()
        assertEquals(
            listOf(10L, 11L),
            localDataRepository.selectAllSessions().first().map { it.id }.sorted(),
        )
    }

    @Test
    fun `Changing a statistics setting keeps the selected labels`() = runTest {
        viewModel.setSelectedLabels(listOf("A"))
        viewModel.setOverviewType(OverviewType.SESSIONS)
        viewModel.setPieChartViewType(OverviewDurationType.TODAY)
        viewModel.setShowBreaks(true)
        advanceUntilIdle()
        assertEquals(OverviewType.SESSIONS, viewModel.uiState.value.statisticsSettings.overviewType)
        assertEquals(listOf("A"), viewModel.uiState.value.selectedLabels)
    }

    @Test
    fun `A new label is selected without reselecting the others`() = runTest {
        viewModel.setSelectedLabels(listOf("A"))
        fakeLabelDao.insert(Label.defaultLabel().copy(name = "D").toLocal())
        advanceUntilIdle()
        assertEquals(listOf("A", "D"), viewModel.uiState.value.selectedLabels)
    }

    @Test
    fun `Hiding archived labels when only those are selected falls back to all labels`() = runTest {
        fakeLabelDao.insert(Label.defaultLabel().copy(name = "D", isArchived = true).toLocal())
        viewModel.setShowArchived(true)
        advanceUntilIdle()
        viewModel.setSelectedLabels(listOf("D"))
        viewModel.setShowArchived(false)
        advanceUntilIdle()
        assertEquals(viewModel.uiState.value.labels.map { it.name }, viewModel.uiState.value.selectedLabels)
    }

    @Test
    fun `Overview and history share the workday of the injected clock`() = runTest {
        settingsRepository.update { it.copy(workdayStart = 5 * 3600) }
        timeProvider.wallClock = LocalDateTime(2024, 7, 1, 4, 59).toEpochMilliseconds()
        val viewModel = StatisticsViewModel(localDataRepository, settingsRepository, timeProvider, timeFormatProvider, testDispatcher)
        advanceUntilIdle()

        val workday = LocalDate(2024, 6, 30)
        assertEquals(workday, viewModel.uiState.value.statisticsData.today)
        assertEquals(workday.toEpochMilliseconds(), viewModel.uiState.value.historyChartData.x.last())
    }

    @Test
    fun `Changing a history setting moves overview and history to the same new workday`() = runTest {
        timeProvider.wallClock = LocalDateTime(2024, 7, 2, 12, 0).toEpochMilliseconds()
        viewModel.setHistoryInterval(HistoryIntervalType.MONTHS)
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(LocalDate(2024, 7, 2), state.statisticsData.today)
        assertEquals(HistoryIntervalType.MONTHS, state.historyChartData.type)
        assertEquals(LocalDate(2024, 7, 1).toEpochMilliseconds(), state.historyChartData.x.last())
    }

    @Test
    fun `Workday settings are observed`() = runTest {
        timeProvider.wallClock = LocalDateTime(2024, 7, 2, 4, 0).toEpochMilliseconds()
        settingsRepository.update { it.copy(workdayStart = 0) }
        advanceUntilIdle()
        assertEquals(LocalDate(2024, 7, 2), viewModel.uiState.value.statisticsData.today)
        settingsRepository.update { it.copy(workdayStart = 5 * 3600) }
        advanceUntilIdle()
        assertEquals(LocalDate(2024, 7, 1), viewModel.uiState.value.statisticsData.today)
    }

    @Test
    fun `The label filter applies to the overview and the history`() = runTest {
        timeProvider.wallClock = LocalDateTime(2024, 7, 2, 12, 0).toEpochMilliseconds()
        val session = Session.default().copy(timestamp = timeProvider.now(), duration = 25, isWork = true)
        fakeSessionDao.insert(session.copy(id = 20, label = "A").toLocal())
        fakeSessionDao.insert(session.copy(id = 21, label = "B").toLocal())
        viewModel.setIsLineChart(false)
        viewModel.setSelectedLabels(listOf("A"))
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(mapOf("A" to 25L), state.statisticsData.overviewData.getValue(OverviewDurationType.TODAY).workPerLabel)
        assertEquals(setOf("A"), state.historyChartData.y.keys)
        assertEquals(25L, state.historyChartData.y.getValue("A").last())
    }

    @Test
    fun `A line chart always has its series while switching from bars without the default label`() = runTest {
        viewModel.setIsLineChart(false)
        viewModel.setSelectedLabels(listOf("A"))
        advanceUntilIdle()
        viewModel.uiState.test {
            assertEquals(false, awaitItem().historyChartData.isLineChart)
            viewModel.setIsLineChart(true)
            do {
                val data = awaitItem().historyChartData
                assertEquals(data.isLineChart, Label.DEFAULT_LABEL_NAME in data.y)
            } while (!data.isLineChart)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Charts always come with the labels they were computed for`() = runTest {
        timeProvider.wallClock = LocalDateTime(2024, 7, 2, 12, 0).toEpochMilliseconds()
        listOf("A", "B", "C").forEachIndexed { index, label ->
            val session = Session.default().copy(id = 20L + index, timestamp = timeProvider.now(), duration = 25, label = label, isWork = true)
            fakeSessionDao.insert(session.toLocal())
        }
        viewModel.setIsLineChart(false)
        advanceUntilIdle()
        viewModel.uiState.test {
            viewModel.setSelectedLabels(listOf("A"))
            advanceUntilIdle()
            viewModel.setSelectedLabels(listOf("C", "B"))
            advanceUntilIdle()
            do {
                val state = awaitItem()
                val labels = state.chartLabels.map { it.name }
                val workPerLabel = state.statisticsData.overviewData.getValue(OverviewDurationType.TODAY).workPerLabel
                assertTrue { labels.containsAll(workPerLabel.keys) }
                assertEquals(labels.distinct(), state.historyChartData.y.keys.toList())
            } while (labels != listOf("B", "C"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Chart labels follow color changes`() = runTest {
        val label = Label.defaultLabel().copy(name = "D", colorIndex = 1)
        fakeLabelDao.insert(label.toLocal())
        advanceUntilIdle()
        localDataRepository.updateLabel("D", label.copy(colorIndex = 7))
        advanceUntilIdle()
        assertEquals(7, viewModel.uiState.value.chartLabels.single { it.name == "D" }.colorIndex)
    }

    private suspend fun populateRepo() {
        val labelA = Label.defaultLabel().copy(name = "A").toLocal()
        val labelB = labelA.copy(name = "B")
        val labelC = labelA.copy(name = "C")

        listOf(labelA, labelB, labelC).forEach {
            fakeLabelDao.insert(it)
        }

        val sessionA1 = Session.default().copy(id = 1, label = labelA.name).toLocal()
        val sessionA2 = sessionA1.copy(id = 2)
        val sessionA3 = sessionA1.copy(id = 3)

        val sessionB1 = sessionA1.copy(id = 4, labelName = labelB.name)
        val sessionB2 = sessionB1.copy(id = 5)
        val sessionB3 = sessionB1.copy(id = 6)

        val sessionC1 = sessionA1.copy(id = 7, labelName = labelC.name)
        val sessionC2 = sessionC1.copy(id = 8)
        val sessionC3 = sessionC1.copy(id = 9)

        listOf(
            sessionA1,
            sessionA2,
            sessionA3,
            sessionB1,
            sessionB2,
            sessionB3,
            sessionC1,
            sessionC2,
            sessionC3,
        ).forEach {
            fakeSessionDao.insert(it)
        }
    }
}
