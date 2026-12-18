/*
 * Copyright 2026 Thomas Kioko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.thomaskioko.gradle.plugins.extensions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowExportReasonTest {

    private fun assertInvisible(vararg codePoints: Int) {
        codePoints.forEach { codePoint ->
            val reason = String(Character.toChars(codePoint))
            assertTrue("U+%04X should be invisible".format(codePoint), BaseExtension.isInvisible(reason))
            assertTrue("U+%04X around spaces should be invisible".format(codePoint), BaseExtension.isInvisible("  $reason  "))
        }
    }

    @Test
    fun `should refuse the reason given a null or empty reason`() {
        assertTrue(BaseExtension.isInvisible(null))
        assertTrue(BaseExtension.isInvisible(""))
    }

    @Test
    fun `should refuse the reason given only spaces and whitespace`() {
        assertInvisible(0x0020, 0x0009, 0x000A, 0x2003, 0x00A0, 0x202F)
    }

    @Test
    fun `should refuse the reason given only a control character`() {
        assertInvisible(0x0000, 0x0085, 0x001F, 0x007F)
    }

    @Test
    fun `should refuse the reason given only a blank filler character`() {
        assertInvisible(0x3164, 0xFFA0, 0x2800)
    }

    @Test
    fun `should refuse the reason given only a default ignorable character`() {
        assertInvisible(0x00AD, 0x034F, 0x061C, 0x115F, 0x1160, 0x17B4, 0x180B, 0x200B, 0x200F, 0x202A, 0x2060, 0x206F, 0xFE00, 0xFEFF)
        assertInvisible(0xFFF0, 0xFFF8, 0x1BCA0, 0x1D173, 0xE0001, 0xE0100, 0xE0FFF)
    }

    @Test
    fun `should refuse the reason given only an unassigned or private use code point`() {
        assertInvisible(0x0378, 0xE000, 0x10FFFF)
    }

    @Test
    fun `should refuse the reason given only invisible characters of several kinds`() {
        assertTrue(BaseExtension.isInvisible(" \u0085\u0000\u3164\u2800\u200B\u00A0 "))
    }

    @Test
    fun `should accept the reason given words with spaces around them`() {
        assertFalse(BaseExtension.isInvisible("  Swift UI tests read the tags  "))
    }

    @Test
    fun `should accept the reason given one visible character`() {
        listOf("a", "Z", "7", "-", "!", "\u20AC", "\u00E9", "\u4E2D", "\u0301", "\uD83D\uDE00").forEach { reason ->
            assertFalse("$reason should be visible", BaseExtension.isInvisible(reason))
        }
    }

    @Test
    fun `should accept the reason given a visible character among invisible ones`() {
        assertFalse(BaseExtension.isInvisible("\u3164\u2800a\u200B"))
        assertFalse(BaseExtension.isInvisible("\u0085\u0000."))
    }
}
