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
import java.math.BigDecimal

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
            """{"spacing": {"${'$'}type": "fontFamily", "medium": {"${'$'}value": 16}}}""",
            "spacing.medium has the unknown type fontFamily",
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

    @Test
    fun `should name the token given a text as a dimension`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": "16dp"}}}""",
            "spacing.medium has the value 16dp, which is not a number",
        )
    }

    @Test
    fun `should name the token given a boolean as a number`() {
        assertFailure(
            """{"opacity": {"${'$'}type": "number", "disabled": {"${'$'}value": true}}}""",
            "opacity.disabled has the value true, which is not a number",
        )
    }

    @Test
    fun `should name the token given a duration that is not a whole number`() {
        assertFailure(
            """{"motion": {"${'$'}type": "duration", "short": {"${'$'}value": 1.5}}}""",
            "motion.short has the value 1.5, which is not a duration. Write whole milliseconds, 0 or more",
        )
    }

    @Test
    fun `should name the token given a negative duration`() {
        assertFailure(
            """{"motion": {"${'$'}type": "duration", "short": {"${'$'}value": -200}}}""",
            "motion.short has the value -200, which is not a duration. Write whole milliseconds, 0 or more",
        )
    }

    @Test
    fun `should name the token given a text as a duration`() {
        assertFailure(
            """{"motion": {"${'$'}type": "duration", "short": {"${'$'}value": "200ms"}}}""",
            "motion.short has the value 200ms, which is not a duration. Write whole milliseconds, 0 or more",
        )
    }

    @Test
    fun `should name both types given a reference to a token of another type`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 16}}, "opacity": {"${'$'}type": "number", "half": {"${'$'}value": "{spacing.medium}"}}}""",
            "opacity.half has the type number, and {spacing.medium} has the type dimension",
        )
    }

    @Test
    fun `should name the token given a size in a theme`() {
        assertFailure(
            """{"theme": {"light": {"${'$'}type": "dimension", "gap": {"${'$'}value": 16}}}}""",
            "theme.light.gap has the type dimension, and theme and resource hold only colors",
        )
    }

    @Test
    fun `should name the token given a number as a resource`() {
        assertFailure(
            """{"resource": {"splash": {"${'$'}type": "number", "light": {"${'$'}value": 1}, "dark": {"${'$'}value": 1}}}}""",
            "resource.splash.light has the type number, and theme and resource hold only colors",
        )
    }

    @Test
    fun `should name the token given a number as a text style`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": 16}}}""",
            "typography.body has the value 16, which is not a typography value. Write fontSize, lineHeight, letterSpacing and fontWeight",
        )
    }

    @Test
    fun `should name the part given a text style with a missing part`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 0}}}}""",
            "typography.body has no fontWeight",
        )
    }

    @Test
    fun `should name the part given a text style with an unknown part`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 0, "fontWeight": 400, "fontStyle": 1}}}}""",
            "typography.body has the unknown part fontStyle",
        )
    }

    @Test
    fun `should name the part given a text as a font size`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": "14sp", "lineHeight": 20, "letterSpacing": 0, "fontWeight": 400}}}}""",
            "typography.body.fontSize has the value 14sp, which is not a number",
        )
    }

    @Test
    fun `should name the part given the font weight 0`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 0, "fontWeight": 0}}}}""",
            "typography.body.fontWeight has the value 0, which is not a font weight. Write a whole number from 1 to 1000",
        )
    }

    @Test
    fun `should name the part given the font weight 1001`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 0, "fontWeight": 1001}}}}""",
            "typography.body.fontWeight has the value 1001, which is not a font weight. Write a whole number from 1 to 1000",
        )
    }

    @Test
    fun `should name the part given the font weight 450 point 5`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 0, "fontWeight": 450.5}}}}""",
            "typography.body.fontWeight has the value 450.5, which is not a font weight. Write a whole number from 1 to 1000",
        )
    }

    @Test
    fun `should name the part given a negative shadow radius`() {
        assertFailure(
            """{"shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "#000000", "radius": -1, "x": 0, "y": 4}}}}""",
            "shadow.card.radius has the value -1, which is not a radius. Write a number of 0 or more",
        )
    }

    @Test
    fun `should name the part given a shadow color that is no color`() {
        assertFailure(
            """{"shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "black", "radius": 1, "x": 0, "y": 4}}}}""",
            "shadow.card.color has the value black, which is not a color. Write #RRGGBB or #RRGGBBAA",
        )
    }

    @Test
    fun `should name the part given a shadow color that refers to a number`() {
        assertFailure(
            """{"size": {"${'$'}type": "number", "one": {"${'$'}value": 1}}, "shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "{size.one}", "radius": 1, "x": 0, "y": 4}}}}""",
            "shadow.card.color has the type color, and {size.one} has the type number",
        )
    }

    @Test
    fun `should name the part given a reference in a part that takes none`() {
        assertFailure(
            """{"size": {"${'$'}type": "number", "one": {"${'$'}value": 1}}, "shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "#000000", "radius": "{size.one}", "x": 0, "y": 4}}}}""",
            "shadow.card.radius has the value {size.one}, which is not a radius. Write a number of 0 or more",
        )
    }

    @Test
    fun `should name the tokens given a shadow color that refers to its own shadow`() {
        assertFailure(
            """{"shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "{shadow.card}", "radius": 1, "x": 0, "y": 4}}}}""",
            "shadow.card is in a circle of references: shadow.card, shadow.card.color, shadow.card",
        )
    }

    @Test
    fun `should name the token given a text as a gradient`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": "black"}}}""",
            "gradient.scrim has the value black, which is not a gradient. Write a list of two or more stops",
        )
    }

    @Test
    fun `should name the token given a gradient with one stop`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0, "opacity": 1}]}}}""",
            "gradient.scrim has the value [[position:0, opacity:1]], which is not a gradient. Write a list of two or more stops",
        )
    }

    @Test
    fun `should name the stop given a stop that is no object`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [0, 1]}}}""",
            "gradient.scrim[0] has the value 0, which is not a gradient stop value. Write position and opacity",
        )
    }

    @Test
    fun `should name the stop given a stop with no opacity`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0}, {"position": 1, "opacity": 1}]}}}""",
            "gradient.scrim[0] has no opacity",
        )
    }

    @Test
    fun `should name the part given a stop position above one`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0, "opacity": 0}, {"position": 1.5, "opacity": 1}]}}}""",
            "gradient.scrim[1].position has the value 1.5, which is not a number from 0 to 1",
        )
    }

    @Test
    fun `should name the part given a stop opacity below zero`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0, "opacity": -0.1}, {"position": 1, "opacity": 1}]}}}""",
            "gradient.scrim[0].opacity has the value -0.1, which is not a number from 0 to 1",
        )
    }

    @Test
    fun `should name the stop given stops that are not in order`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0.5, "opacity": 0}, {"position": 0.2, "opacity": 1}]}}}""",
            "gradient.scrim[1].position is 0.2, which is before the stop above it",
        )
    }

    @Test
    fun `should name the token file given text that is not JSON`() {
        assertFailure(
            """{"color": """,
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given an empty file`() {
        assertFailure(
            """""",
            "tokens.json is not a JSON object",
        )
    }

    @Test
    fun `should name the token file given a list in place of an object`() {
        assertFailure(
            """[]""",
            "tokens.json is not a JSON object",
        )
    }

    @Test
    fun `should name the group given a group with no token`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension"}}""",
            "spacing has no token",
        )
    }

    @Test
    fun `should name the inner group given a nested group with no token`() {
        assertFailure(
            """{"layout": {"${'$'}type": "dimension", "compact": {}, "medium": {"gap": {"${'$'}value": 8}}}}""",
            "layout.compact has no token",
        )
    }

    @Test
    fun `should name the group given a theme group with no theme`() {
        assertFailure(
            """{"theme": {}}""",
            "theme has no token",
        )
    }

    @Test
    fun `should name the group given a resource group with no resource`() {
        assertFailure(
            """{"resource": {}}""",
            "resource has no token",
        )
    }

    @Test
    fun `should write a leading run of capitals in lower case given token names that start with one`() {
        val tokens = DesignTokensReader.read(
            """
            {
              "URLBadge": {
                "${'$'}type": "number",
                "URLBadge": { "${'$'}value": 1 },
                "TV": { "${'$'}value": 2 },
                "Primary": { "${'$'}value": 3 },
                "onTV": { "${'$'}value": 4 }
              }
            }
            """.trimIndent(),
        )

        assertEquals(setOf("URLBadgeTokens"), tokens.groups.keys)
        assertEquals(listOf("urlBadge", "tv", "primary", "onTV"), tokens.groups.getValue("URLBadgeTokens").keys.toList())
    }

    @Test
    fun `should name the token file given a second object after the first`() {
        assertFailure(
            """{} {"spacing": {}}""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given a bracket after the object`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "gap": {"${'$'}value": 8}}}}""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given an open text after the object`() {
        assertFailure(
            """{} "unfinished""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given a comma after the last entry`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "gap": {"${'$'}value": 8}},}""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given a number that starts with zero`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "gap": {"${'$'}value": 01}}}""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given a comment`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", /* gap */ "gap": {"${'$'}value": 8}}}""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token file given a word after the object`() {
        assertFailure(
            """{} x""",
            "tokens.json is not valid JSON",
        )
    }

    @Test
    fun `should name the token given a duration above the Long range`() {
        assertFailure(
            """{"motion": {"${'$'}type": "duration", "short": {"${'$'}value": 18446744073709551617}}}""",
            "motion.short has the value 18446744073709551617, which is not a duration. Write whole milliseconds, 0 or more",
        )
    }

    @Test
    fun `should keep a whole number exact given a number above the Long range`() {
        val tokens = DesignTokensReader.read(
            """{"size": {"${'$'}type": "number", "big": {"${'$'}value": 9223372036854775808}}}""",
        )

        assertEquals(BigDecimal("9223372036854775808"), tokens.groups.getValue("SizeTokens")["big"])
    }

    @Test
    fun `should name the token given a dimension too large for a Float`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 1e39}}}""",
            "spacing.medium has the value 1e39, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the token given a dimension of 1e10000`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 1e10000}}}""",
            "spacing.medium has the value 1e10000, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the token given a dimension of 1e2147483648`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 1e2147483648}}}""",
            "spacing.medium has the value 1e2147483648, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the token given a dimension of 1e-10000`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 1e-10000}}}""",
            "spacing.medium has the value 1e-10000, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the token given a dimension of 1e99999999999`() {
        assertFailure(
            """{"spacing": {"${'$'}type": "dimension", "medium": {"${'$'}value": 1e99999999999}}}""",
            "spacing.medium has the value 1e99999999999, which is not a number that the plugin can read",
        )
    }

    @Test
    fun `should read a plain zero given a zero with an extreme exponent`() {
        val tokens = DesignTokensReader.read(
            """{"size": {"${'$'}type": "number", "large": {"${'$'}value": 0e10000}, "small": {"${'$'}value": 0e-2147483647}}}""",
        )

        assertEquals(mapOf("large" to BigDecimal.ZERO, "small" to BigDecimal.ZERO), tokens.groups.getValue("SizeTokens"))
    }

    @Test
    fun `should name the token given a number that is zero as a Float`() {
        assertFailure(
            """{"opacity": {"${'$'}type": "number", "faint": {"${'$'}value": 1e-50}}}""",
            "opacity.faint has the value 1e-50, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the part given a shadow offset too large for a Float`() {
        assertFailure(
            """{"shadow": {"${'$'}type": "shadow", "card": {"${'$'}value": {"color": "#000000", "radius": 1, "x": -1e39, "y": 0}}}}""",
            "shadow.card.x has the value -1e39, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the part given a letter spacing that is zero as a Float`() {
        assertFailure(
            """{"typography": {"${'$'}type": "typography", "body": {"${'$'}value": {"fontSize": 14, "lineHeight": 20, "letterSpacing": 1e-50, "fontWeight": 400}}}}""",
            "typography.body.letterSpacing has the value 1e-50, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should name the part given a stop opacity that is zero as a Float`() {
        assertFailure(
            """{"gradient": {"${'$'}type": "gradient", "scrim": {"${'$'}value": [{"position": 0, "opacity": 1e-50}, {"position": 1, "opacity": 1}]}}}""",
            "gradient.scrim[0].opacity has the value 1e-50, which is not a number that a Float can hold",
        )
    }

    @Test
    fun `should keep both values given two shadow names that give one constant name`() {
        val tokens = DesignTokensReader.read(
            """
            {
              "shadow": {
                "${'$'}type": "shadow",
                "aBc": { "${'$'}value": { "color": "#000000", "radius": 1, "x": 0, "y": 0 } },
                "aBC": { "${'$'}value": { "color": "#000000", "radius": 2, "x": 0, "y": 0 } }
              }
            }
            """.trimIndent(),
        )

        assertEquals(listOf("aBc", "aBC"), tokens.groups.getValue("ShadowTokens").keys.toList())
    }

    private fun assertFailure(json: String, message: String) {
        val failure = assertThrows(GradleException::class.java) { DesignTokensReader.read(json) }

        assertEquals(message, failure.message)
    }
}
