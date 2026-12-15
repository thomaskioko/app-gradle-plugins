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
import com.pinterest.ktlint.test.LintViolation
import org.junit.jupiter.api.Test

class KotlinOnlyDeclarationHiddenFromObjcRuleTest {
    private val assertThat = assertThatRule { KotlinOnlyDeclarationHiddenFromObjcRule() }

    @Test
    fun `flags a public top level function and property`() {
        assertThat(
            """
            package test

            public suspend fun Navigator.promptForEpisodeRating(
                interactor: ShouldPromptForRatingInteractor,
            ) {}

            public val defaultTheme: ThemeModel = ThemeModel.System
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(line = 3, col = 1, detail = KotlinOnlyDeclarationHiddenFromObjcRule.errorMessage("promptForEpisodeRating")),
                LintViolation(line = 7, col = 1, detail = KotlinOnlyDeclarationHiddenFromObjcRule.errorMessage("defaultTheme")),
            )
    }

    @Test
    fun `flags a public binding container in the framework module`() {
        assertThat(
            """
            package test

            @BindingContainer
            @ContributesTo(AppScope::class)
            public object WidgetPublisherBindingContainer {
                @Provides
                public fun provideWidgetPublisher(manager: WidgetManager): WidgetPublisher = SnapshotWidgetPublisher(manager)
            }
            """.trimIndent(),
        ).asFileWithPath("/repo/ios-framework/src/iosMain/kotlin/test/WidgetPublisherBindingContainer.kt")
            .hasLintViolationWithoutAutoCorrect(
                line = 3,
                col = 1,
                detail = KotlinOnlyDeclarationHiddenFromObjcRule.errorMessage("WidgetPublisherBindingContainer"),
            )
    }

    @Test
    fun `does not flag internal, private or hidden declarations`() {
        assertThat(
            """
            package test

            internal fun AppTheme.toTheme(): Theme = Theme.valueOf(name)

            private val cache: MutableMap<String, Theme> = mutableMapOf()

            @OptIn(ExperimentalObjCRefinement::class)
            @HiddenFromObjC
            public fun Theme.toThemeModel(): ThemeModel = ThemeModel.System

            @BindingContainer
            internal object WidgetPublisherBindingContainer
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag constants, reified functions or class members`() {
        assertThat(
            """
            package test

            public const val TAG: String = "Settings"

            public inline fun <reified T> Navigator.resultOf(): T? = null

            public class SettingsPresenter internal constructor() {
                public fun refresh() {}
                public val title: String = ""
            }
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag a top level function in a test source set or a data module`() {
        val code =
            """
            package test

            public fun buildTheme(): Theme = Theme.Dark
            """.trimIndent()
        assertThat(code)
            .asFileWithPath("/repo/features/settings/presenter/src/commonTest/kotlin/test/Themes.kt")
            .hasNoLintViolations()
        assertThat(code)
            .asFileWithPath("/repo/data/datastore/implementation/src/commonMain/kotlin/test/Themes.kt")
            .hasNoLintViolations()
    }

    private companion object {
        const val MAIN_PATH = "/repo/features/settings/presenter/src/commonMain/kotlin/test/ThemeModel.kt"
    }
}
