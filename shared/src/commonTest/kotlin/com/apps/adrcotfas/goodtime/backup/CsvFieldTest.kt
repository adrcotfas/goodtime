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
package com.apps.adrcotfas.goodtime.backup

import kotlin.test.Test
import kotlin.test.assertEquals

class CsvFieldTest {
    @Test
    fun `plain text is unchanged`() {
        assertEquals("deep work", "deep work".toCsvField())
        assertEquals("", "".toCsvField())
    }

    @Test
    fun `commas and line breaks are quoted`() {
        assertEquals("\"emails, calls\"", "emails, calls".toCsvField())
        assertEquals("\"first\nsecond\"", "first\nsecond".toCsvField())
        assertEquals("\"first\r\nsecond\"", "first\r\nsecond".toCsvField())
    }

    @Test
    fun `quotes are doubled`() {
        assertEquals("\"the \"\"big\"\" one\"", "the \"big\" one".toCsvField())
    }
}
