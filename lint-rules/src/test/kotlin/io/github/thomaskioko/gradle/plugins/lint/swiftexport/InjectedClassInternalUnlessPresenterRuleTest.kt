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
package io.github.thomaskioko.gradle.plugins.lint.swiftexport

import com.pinterest.ktlint.test.KtLintAssertThat.Companion.assertThatRule
import org.junit.jupiter.api.Test

class InjectedClassInternalUnlessPresenterRuleTest {
    private val assertThat = assertThatRule { InjectedClassInternalUnlessPresenterRule() }

    @Test
    fun `flags a public injected helper class`() {
        assertThat(
            """
            package test

            @Inject
            public class StatisticsStateMapper(
                private val localizer: Localizer,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationWithoutAutoCorrect(
                line = 3,
                col = 1,
                detail = InjectedClassInternalUnlessPresenterRule.errorMessage("StatisticsStateMapper"),
            )
    }

    @Test
    fun `flags a public contributed binding in the framework module`() {
        assertThat(
            """
            package test

            @ContributesBinding(AppScope::class)
            public class IosLiquidGlassAvailability internal constructor(
                private val flag: FeatureFlag<Boolean>,
            ) : LiquidGlassAvailability
            """.trimIndent(),
        ).asFileWithPath("/repo/ios-framework/src/iosMain/kotlin/test/IosLiquidGlassAvailability.kt")
            .hasLintViolationWithoutAutoCorrect(
                line = 3,
                col = 1,
                detail = InjectedClassInternalUnlessPresenterRule.errorMessage("IosLiquidGlassAvailability"),
            )
    }

    @Test
    fun `does not flag a public class that drives a screen`() {
        assertThat(
            """
            package test

            @AssistedInject
            public class ShowDetailsPresenter internal constructor(
                @Assisted private val showId: Long,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag an internal or hidden injected class`() {
        assertThat(
            """
            package test

            @Inject
            internal class SearchMapper(
                private val formatter: Formatter,
            )

            @HiddenFromObjC
            @Inject
            public class ThemeMapper(
                private val formatter: Formatter,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag a public class that Metro does not inject`() {
        assertThat(
            """
            package test

            public data class SearchState(
                val query: String,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag an injected class in an android source set or a data module`() {
        val code =
            """
            package test

            @ContributesBinding(AppScope::class)
            public class AndroidLiquidGlassAvailability : LiquidGlassAvailability
            """.trimIndent()
        assertThat(code)
            .asFileWithPath("/repo/features/root/presenter/src/androidMain/kotlin/test/AndroidLiquidGlassAvailability.kt")
            .hasNoLintViolations()
        assertThat(code)
            .asFileWithPath("/repo/data/search/implementation/src/commonMain/kotlin/test/AndroidLiquidGlassAvailability.kt")
            .hasNoLintViolations()
    }

    private companion object {
        const val MAIN_PATH = "/repo/features/statistics/presenter/src/commonMain/kotlin/test/StatisticsStateMapper.kt"
    }
}
