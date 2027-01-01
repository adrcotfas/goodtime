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
package com.apps.adrcotfas.goodtime.stats.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.apps.adrcotfas.goodtime.bl.LabelData
import com.apps.adrcotfas.goodtime.bl.TimeUtils.getLocalizedDayNamesForStats
import com.apps.adrcotfas.goodtime.bl.TimeUtils.getLocalizedMonthNamesForStats
import com.apps.adrcotfas.goodtime.common.formatOverview
import com.apps.adrcotfas.goodtime.data.model.Label
import com.apps.adrcotfas.goodtime.data.settings.HistoryIntervalType
import com.apps.adrcotfas.goodtime.data.settings.OverviewType
import com.apps.adrcotfas.goodtime.stats.HistoryChartData
import com.apps.adrcotfas.goodtime.ui.DropdownMenuBox
import com.apps.adrcotfas.goodtime.ui.getLabelColor
import com.patrykandpatrick.vico.compose.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import goodtime_productivity.shared.generated.resources.Res
import goodtime_productivity.shared.generated.resources.labels_default_label_name
import goodtime_productivity.shared.generated.resources.labels_others
import goodtime_productivity.shared.generated.resources.stats_history_interval_type_options
import goodtime_productivity.shared.generated.resources.stats_history_title
import goodtime_productivity.shared.generated.resources.stats_total
import kotlinx.coroutines.flow.filter
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Month
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes

@Composable
fun HistorySection(
    data: HistoryChartData,
    overviewType: OverviewType,
    firstDayOfWeek: DayOfWeek,
    labels: List<LabelData>,
    onChangeType: (HistoryIntervalType) -> Unit,
) {
    if (data.x.isEmpty() || data.y.isEmpty()) return

    val isTimeOverviewType = overviewType == OverviewType.TIME
    val isLineChart = data.isLineChart
    val currentData by rememberUpdatedState(data)
    val currentFirstDayOfWeek by rememberUpdatedState(firstDayOfWeek)

    val primaryColor = MaterialTheme.colorScheme.primary

    val colors =
        labels
            .map {
                MaterialTheme.getLabelColor(it.colorIndex)
            }.plus(MaterialTheme.getLabelColor(Label.OTHERS_LABEL_COLOR_INDEX))

    val modelProducer = remember(isLineChart) { CartesianChartModelProducer() }

    val monthNames = remember { getLocalizedMonthNamesForStats() }
    val dayNames = remember { getLocalizedDayNamesForStats() }

    val bottomAxisStrings =
        remember(monthNames, dayNames) {
            BottomAxisStrings(
                dayOfWeekNames = DayOfWeek.entries.map { dayNames[it.ordinal].take(3) },
                monthsOfYearNames = Month.entries.map { monthNames[it.ordinal].take(3) },
            )
        }

    LaunchedEffect(modelProducer) {
        snapshotFlow { currentData }
            .filter { it.isLineChart == isLineChart }
            .collect { chartData ->
                val x = chartData.x
                val y = chartData.y
                if (isLineChart) {
                    modelProducer.runTransaction {
                        lineModel {
                            series(y[Label.DEFAULT_LABEL_NAME]!!)
                            extras { it[timestampsKey] = x }
                            extras { it[labelsKey] = y.keys }
                            extras { it[extraBottomAxisStrings] = bottomAxisStrings }
                            extras { it[extraViewType] = chartData.type }
                            extras { it[extraFirstDayOfWeek] = currentFirstDayOfWeek }
                        }
                    }
                } else {
                    modelProducer.runTransaction {
                        columnSeries { y.values.forEach { series(it) } }
                        extras { it[timestampsKey] = x }
                        extras { it[labelsKey] = y.keys }
                        extras { it[extraBottomAxisStrings] = bottomAxisStrings }
                        extras { it[extraViewType] = chartData.type }
                        extras { it[extraFirstDayOfWeek] = currentFirstDayOfWeek }
                    }
                }
            }
    }

    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(Res.string.stats_history_title),
                style =
                MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    color = primaryColor,
                ),
            )

            DropdownMenuBox(
                textStyle = MaterialTheme.typography.bodySmall,
                value = stringArrayResource(Res.array.stats_history_interval_type_options)[data.type.ordinal],
                options = stringArrayResource(Res.array.stats_history_interval_type_options).toList(),
                onDismissRequest = {},
                onDropdownMenuItemSelected = {
                    onChangeType(HistoryIntervalType.entries[it])
                },
            )
        }

        val modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 32.dp, top = 16.dp, bottom = 16.dp)
        if (isLineChart) {
            LineHistoryChart(
                modifier = modifier,
                modelProducer = modelProducer,
                isTimeOverviewType = isTimeOverviewType,
                primaryColor = primaryColor,
            )
        } else {
            BarHistoryChart(
                modifier = modifier,
                modelProducer = modelProducer,
                isTimeOverviewType = isTimeOverviewType,
                colors = colors,
            )
        }
    }
}

private val timeStartAxisValueFormatter =
    CartesianValueFormatter { _, value, _ ->
        value.minutes.formatOverview()
    }
private val timeStartAxisItemPlacer = VerticalAxis.ItemPlacer.step({ 30.0 })
private val sessionsStartAxisItemPlacer = VerticalAxis.ItemPlacer.step({ 5.0 })

@Composable
private fun BarHistoryChart(
    modifier: Modifier = Modifier,
    modelProducer: CartesianChartModelProducer,
    isTimeOverviewType: Boolean,
    colors: List<Color>,
) {
    val defaultLabelName = stringResource(Res.string.labels_default_label_name)
    val othersLabelName = stringResource(Res.string.labels_others)
    val totalLabel = stringResource(Res.string.stats_total)
    val othersLabelColor = colors.last()

    val scrollState =
        rememberVicoScrollState(
            scrollEnabled = true,
            initialScroll = Scroll.Absolute.End,
            autoScrollCondition = AutoScrollCondition.OnModelGrowth,
        )

    val markerValueFormatter =
        HistoryBarChartMarkerValueFormatter(
            defaultLabelName = defaultLabelName,
            othersLabelName = othersLabelName,
            othersLabelColor = othersLabelColor,
            isTimeOverviewType = isTimeOverviewType,
            totalLabel = totalLabel,
        )

    ProvideVicoTheme(
        rememberM3VicoTheme(
            lineColor =
            MaterialTheme.colorScheme.secondaryContainer.copy(
                alpha = 0.5f,
            ),
        ),
    ) {
        CartesianChartHost(
            modifier = modifier.height(200.dp),
            scrollState = scrollState,
            zoomState = rememberVicoZoomState(zoomEnabled = false),
            chart =
            rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider =
                    ColumnCartesianLayer.ColumnProvider.series(
                        colors.mapIndexed { _, color ->
                            rememberLineComponent(
                                fill = Fill(color),
                                thickness = 12.dp,
                            )
                        },
                    ),
                    columnCollectionSpacing = 24.dp,
                    mergeMode = { ColumnCartesianLayer.MergeMode.Stacked },
                ),
                startAxis =
                VerticalAxis.rememberStart(
                    label =
                    rememberAxisLabelComponent(
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    ),
                    valueFormatter = if (isTimeOverviewType) timeStartAxisValueFormatter else CartesianValueFormatter.decimal(),
                    itemPlacer = if (isTimeOverviewType) timeStartAxisItemPlacer else sessionsStartAxisItemPlacer,
                ),
                bottomAxis =
                HorizontalAxis.rememberBottom(
                    guideline = null,
                    label =
                    rememberAxisLabelComponent(
                        style =
                        MaterialTheme.typography.labelSmall.copy(
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        lineCount = 2,
                    ),
                    valueFormatter = BottomAxisValueFormatter,
                    itemPlacer = HorizontalAxis.ItemPlacer.aligned(),
                ),
                marker = rememberMarker(markerValueFormatter),
            ),
            modelProducer = modelProducer,
        )
    }
}

@Composable
private fun LineHistoryChart(
    modifier: Modifier = Modifier,
    modelProducer: CartesianChartModelProducer,
    isTimeOverviewType: Boolean,
    primaryColor: Color,
) {
    val scrollState =
        rememberVicoScrollState(
            scrollEnabled = true,
            initialScroll = Scroll.Absolute.End,
            autoScrollCondition = AutoScrollCondition.OnModelGrowth,
        )

    val markerValueFormatter =
        HistoryLineChartMarkerValueFormatter(
            isTimeOverviewType = isTimeOverviewType,
        )

    ProvideVicoTheme(
        rememberM3VicoTheme(
            lineColor =
            MaterialTheme.colorScheme.secondaryContainer.copy(
                alpha = 0.5f,
            ),
        ),
    ) {
        CartesianChartHost(
            modifier = modifier.height(200.dp),
            scrollState = scrollState,
            zoomState = rememberVicoZoomState(zoomEnabled = false),
            chart =
            rememberCartesianChart(
                rememberLineCartesianLayer(
                    pointSpacing = 36.dp,
                    lineProvider =
                    LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(Fill(primaryColor)),
                            areaFill =
                            LineCartesianLayer.AreaFill.single(
                                Fill(
                                    Brush.verticalGradient(
                                        listOf(
                                            primaryColor.copy(alpha = 0.3f),
                                            primaryColor.copy(alpha = 0.1f),
                                        ),
                                    ),
                                ),
                            ),
                            pointProvider =
                            LineCartesianLayer.PointProvider.single(
                                LineCartesianLayer.Point(
                                    size = 6.dp,
                                    component =
                                    rememberShapeComponent(
                                        Fill(primaryColor),
                                        shape = RoundedCornerShape(4.dp),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                startAxis =
                VerticalAxis.rememberStart(
                    label =
                    rememberAxisLabelComponent(
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    ),
                    valueFormatter = if (isTimeOverviewType) timeStartAxisValueFormatter else CartesianValueFormatter.decimal(),
                    itemPlacer = if (isTimeOverviewType) timeStartAxisItemPlacer else sessionsStartAxisItemPlacer,
                ),
                bottomAxis =
                HorizontalAxis.rememberBottom(
                    guideline = null,
                    label =
                    rememberAxisLabelComponent(
                        style =
                        MaterialTheme.typography.labelSmall.copy(
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        lineCount = 2,
                    ),
                    valueFormatter = BottomAxisValueFormatter,
                ),
                marker = rememberMarker(markerValueFormatter),
            ),
            modelProducer = modelProducer,
        )
    }
}
