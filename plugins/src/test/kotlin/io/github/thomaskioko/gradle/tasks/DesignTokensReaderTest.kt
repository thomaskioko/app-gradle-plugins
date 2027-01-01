/*
 * Copyright 2027 Thomas Kioko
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
package io.github.thomaskioko.gradle.tasks

import org.gradle.api.GradleException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DesignTokensReaderTest {

    @Test
    fun `should read each color with alpha first given themes groups and references`() {
        val tokens = DesignTokensReader.read(
            """
            {
              "theme": {
                "light": {
                  "${'$'}type": "color",
                  "primary": { "${'$'}value": "#0049C7" },
                  "button": { "background": { "${'$'}value": "{theme.light.primary}" } }
                }
              },
              "color": {
                "${'$'}type": "color",
                "scrim-end": { "${'$'}value": "#11223380", "${'$'}description": "Half transparent" }
              },
              "resource": {
                "splash_background": {
                  "light": { "${'$'}value": "{theme.light.button.background}" },
                  "dark": { "${'$'}type": "color", "${'$'}value": "{color.scrim-end}" }
                }
              }
            }
            """.trimIndent(),
        )

        assertEquals(mapOf("light" to mapOf("primary" to 0xFF0049C7, "buttonBackground" to 0xFF0049C7)), tokens.themes)
        assertEquals(mapOf("ColorTokens" to mapOf("scrimEnd" to 0x80112233)), tokens.groups)
        assertEquals(mapOf("splash_background" to 0xFF0049C7), tokens.light)
        assertEquals(mapOf("splash_background" to 0x80112233), tokens.dark)
    }

    @Test
    fun `should name the token given a theme that lacks a color`() {
        assertFailure(
            """{"theme": {"light": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}, "secondary": {"${'$'}value": "#000000"}}, "dark": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}}}""",
            "theme.dark.secondary is missing, and theme.light.secondary exists",
        )
    }

    @Test
    fun `should name the token given a theme with a color that no other theme has`() {
        assertFailure(
            """{"theme": {"light": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}, "dark": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}, "extra": {"${'$'}value": "#000000"}}}}""",
            "theme.light.extra is missing, and theme.dark.extra exists",
        )
    }

    @Test
    fun `should name the token given a reference to no token`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "success": {"${'$'}value": "{color.missing}"}}}""",
            "color.success refers to {color.missing}, which is no token",
        )
    }

    @Test
    fun `should name the tokens given references that form a circle`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "first": {"${'$'}value": "{color.second}"}, "second": {"${'$'}value": "{color.first}"}}}""",
            "color.first is in a circle of references: color.first, color.second, color.first",
        )
    }

    @Test
    fun `should name the token given a token with no type`() {
        assertFailure(
            """{"color": {"success": {"${'$'}value": "#00B300"}}}""",
            "color.success has no type",
        )
    }

    @Test
    fun `should name the token given an unknown type`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 16}}}""",
            "spacing.medium has the unknown type dimension",
        )
    }

    @Test
    fun `should name the token given a color that is not in a color form`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "success": {"${'$'}value": "#00B3"}}}""",
            "color.success has the value #00B3, which is not a color. Write #RRGGBB or #RRGGBBAA",
        )
    }

    @Test
    fun `should name the token given a number as a color`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "success": {"${'$'}value": 16}}}""",
            "color.success has the value 16, which is not a color. Write #RRGGBB or #RRGGBBAA",
        )
    }

    @Test
    fun `should name both tokens given two color names that give one name`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "on-primary": {"${'$'}value": "#000000"}, "onPrimary": {"${'$'}value": "#000000"}}}""",
            "color.on-primary and color.onPrimary give the same name onPrimary",
        )
    }

    @Test
    fun `should name both tokens given two color names that give one constant name`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "aBc": {"${'$'}value": "#000000"}, "aBC": {"${'$'}value": "#000000"}}}""",
            "color.aBc and color.aBC give the same name A_BC",
        )
    }

    @Test
    fun `should name both tokens given two theme color names that give one name`() {
        assertFailure(
            """{"theme": {"light": {"${'$'}type": "color", "on_primary": {"${'$'}value": "#000000"}, "on": {"primary": {"${'$'}value": "#000000"}}}}}""",
            "theme.light.on_primary and theme.light.on.primary give the same name onPrimary",
        )
    }

    @Test
    fun `should name both themes given two theme names that give one name`() {
        assertFailure(
            """{"theme": {"high-contrast": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}, "highContrast": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}}}""",
            "theme.high-contrast and theme.highContrast give the same name highContrast",
        )
    }

    @Test
    fun `should name both groups given two groups that give one name`() {
        assertFailure(
            """{"brand": {"${'$'}type": "color", "first": {"${'$'}value": "#000000"}}, "Brand": {"${'$'}type": "color", "second": {"${'$'}value": "#000000"}}}""",
            "brand and Brand give the same name BrandTokens",
        )
    }

    @Test
    fun `should name the token given a name that no Kotlin or Swift code can hold`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "100": {"${'$'}value": "#000000"}}}""",
            "color.100 gives no Kotlin or Swift name",
        )
    }

    @Test
    fun `should name the token given a color outside a theme`() {
        assertFailure(
            """{"theme": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}}""",
            "theme.primary is not inside a theme",
        )
    }

    @Test
    fun `should name the token given a color outside a group`() {
        assertFailure(
            """{"primary": {"${'$'}type": "color", "${'$'}value": "#000000"}}""",
            "primary is not inside a group",
        )
    }

    @Test
    fun `should name the token given a resource value that is not light or dark`() {
        assertFailure(
            """{"resource": {"splash": {"${'$'}type": "color", "night": {"${'$'}value": "#000000"}}}}""",
            "resource.splash.night is not the light or dark value of a resource",
        )
    }

    @Test
    fun `should name the resource given no dark value`() {
        assertFailure(
            """{"resource": {"splash": {"${'$'}type": "color", "light": {"${'$'}value": "#000000"}}}}""",
            "resource.splash has no dark value",
        )
    }

    @Test
    fun `should name the token given a resource name that Android cannot hold`() {
        assertFailure(
            """{"resource": {"splash-background": {"${'$'}type": "color", "light": {"${'$'}value": "#000000"}, "dark": {"${'$'}value": "#000000"}}}}""",
            "resource.splash-background gives no Android resource name",
        )
    }

    @Test
    fun `should name the entry given an entry that is no token and no group`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "success": {"value": "#000000"}}}""",
            "color.success.value is not a token or a group",
        )
    }

    @Test
    fun `should name the token given a name with a dot`() {
        assertFailure(
            """{"color": {"${'$'}type": "color", "status.success": {"${'$'}value": "#000000"}, "status": {"success": {"${'$'}value": "#000000"}}}}""",
            "color.status.success has a name with a dot, status.success",
        )
    }

    @Test
    fun `should name both groups given file names that differ only in case`() {
        assertFailure(
            """{"brand-name": {"${'$'}type": "color", "first": {"${'$'}value": "#000000"}}, "brandname": {"${'$'}type": "color", "second": {"${'$'}value": "#000000"}}}""",
            "brand-name and brandname give file names that differ only in case",
        )
    }

    @Test
    fun `should name the missing token given a theme with no color`() {
        assertFailure(
            """{"theme": {"light": {"${'$'}type": "color", "primary": {"${'$'}value": "#000000"}}, "dark": {"${'$'}type": "color"}}}""",
            "theme.dark.primary is missing, and theme.light.primary exists",
        )
    }

    @Test
    fun `should name the theme given only themes with no color`() {
        assertFailure(
            """{"theme": {"dark": {"${'$'}type": "color"}}}""",
            "theme.dark has no color",
        )
    }

    @Test
    fun `should name the resource given a resource with no value`() {
        assertFailure(
            """{"resource": {"splash": {"${'$'}type": "color"}}}""",
            "resource.splash has no light value",
        )
    }

    @Test
    fun `should name the resource given no light value`() {
        assertFailure(
            """{"resource": {"splash": {"${'$'}type": "color", "dark": {"${'$'}value": "#000000"}}}}""",
            "resource.splash has no light value",
        )
    }

    @Test
    fun `should name the token given a resource name that is a Java keyword`() {
        assertFailure(
            """{"resource": {"class": {"${'$'}type": "color", "light": {"${'$'}value": "#000000"}, "dark": {"${'$'}value": "#000000"}}}}""",
            "resource.class gives no Android resource name",
        )
    }

    private fun assertFailure(json: String, message: String) {
        val failure = assertThrows(GradleException::class.java) { DesignTokensReader.read(json) }

        assertEquals(message, failure.message)
    }
}
