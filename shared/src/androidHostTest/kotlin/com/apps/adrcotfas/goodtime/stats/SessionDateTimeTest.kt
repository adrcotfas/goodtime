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
import com.apps.adrcotfas.goodtime.common.toEpochMilliseconds
import com.apps.adrcotfas.goodtime.data.model.Session
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class SessionDateTimeTest {
    private val original = TimeZone.getDefault()

    @AfterTest
    fun tearDown() = TimeZone.setDefault(original)

    @Test
    fun `picking a date keeps the local time on both sides of UTC`() = inZones { session ->
        val picked = Instant.parse("2024-03-10T00:00:00Z").toEpochMilliseconds()
        assertEquals(LocalDateTime(2024, 3, 10, 23, 30), Time.toLocalDateTime(session.withUtcDate(picked).timestamp))
    }

    @Test
    fun `picking a time keeps the local date on both sides of UTC`() = inZones { session ->
        assertEquals(LocalDateTime(2024, 3, 8, 0, 15), Time.toLocalDateTime(session.withTime(LocalTime(0, 15)).timestamp))
    }

    private fun inZones(check: (Session) -> Unit) {
        listOf("America/Los_Angeles", "UTC", "Pacific/Auckland").forEach { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            check(Session.default().copy(timestamp = LocalDateTime(2024, 3, 8, 23, 30).toEpochMilliseconds()))
        }
    }
}
