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

class ExportedClassInternalConstructorRuleTest {
    private val assertThat = assertThatRule { ExportedClassInternalConstructorRule() }

    @Test
    fun `makes the constructor internal for an injected public class`() {
        val before =
            """
            package test

            @Inject
            public class SearchPresenter(
                private val repository: SearchRepository,
            )
            """.trimIndent()
        val after =
            """
            package test

            @Inject
            public class SearchPresenter internal constructor(
                private val repository: SearchRepository,
            )
            """.trimIndent()
        assertThat(before)
            .asFileWithPath(MAIN_PATH)
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("SearchPresenter"))
            .isFormattedAs(after)
    }

    @Test
    fun `replaces a public constructor modifier for an assisted class`() {
        val before =
            """
            package test

            @AssistedInject
            class ShowPresenter public constructor(
                @Assisted private val id: Long,
            )
            """.trimIndent()
        val after =
            """
            package test

            @AssistedInject
            class ShowPresenter internal constructor(
                @Assisted private val id: Long,
            )
            """.trimIndent()
        assertThat(before)
            .asFileWithPath(MAIN_PATH)
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("ShowPresenter"))
            .isFormattedAs(after)
    }

    @Test
    fun `flags a constructor annotated with Inject`() {
        val before =
            """
            package test

            public class ShowMapper @Inject constructor(
                private val formatter: Formatter,
            )
            """.trimIndent()
        val after =
            """
            package test

            public class ShowMapper @Inject internal constructor(
                private val formatter: Formatter,
            )
            """.trimIndent()
        assertThat(before)
            .asFileWithPath(MAIN_PATH)
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("ShowMapper"))
            .isFormattedAs(after)
    }

    @Test
    fun `flags a contributed binding in an ios source set`() {
        val before =
            """
            package test

            @ContributesBinding(AppScope::class)
            public class DefaultRationale(
                private val repository: DatastoreRepository,
            ) : Rationale
            """.trimIndent()
        val after =
            """
            package test

            @ContributesBinding(AppScope::class)
            public class DefaultRationale internal constructor(
                private val repository: DatastoreRepository,
            ) : Rationale
            """.trimIndent()
        assertThat(before)
            .asFileWithPath("/repo/features/root/presenter/src/iosMain/kotlin/test/DefaultRationale.kt")
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("DefaultRationale"))
            .isFormattedAs(after)
    }

    @Test
    fun `makes the constructor internal for a class with private dependencies in the framework module`() {
        val before =
            """
            package test

            public class IosPosterDownloader(
                private val logger: Logger,
            ) : PosterDownloader
            """.trimIndent()
        val after =
            """
            package test

            public class IosPosterDownloader internal constructor(
                private val logger: Logger,
            ) : PosterDownloader
            """.trimIndent()
        assertThat(before)
            .asFileWithPath("/repo/ios-framework/src/iosMain/kotlin/test/IosPosterDownloader.kt")
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("IosPosterDownloader"))
            .isFormattedAs(after)
    }

    @Test
    fun `flags an injected class in a nav module`() {
        val before =
            """
            package test

            @Inject
            public class ShowRouteFactory(
                private val repository: ShowRepository,
            )
            """.trimIndent()
        assertThat(before)
            .asFileWithPath("/repo/features/show-details/nav/src/commonMain/kotlin/test/ShowRouteFactory.kt")
            .hasLintViolation(line = 3, col = 1, detail = ExportedClassInternalConstructorRule.errorMessage("ShowRouteFactory"))
    }

    @Test
    fun `makes a public constructor property of an injected class internal`() {
        val before =
            """
            package test

            @AssistedInject
            public class ShowPresenter internal constructor(
                @Assisted val showId: Long,
                public val repository: ShowRepository,
            )
            """.trimIndent()
        val after =
            """
            package test

            @AssistedInject
            public class ShowPresenter internal constructor(
                @Assisted internal val showId: Long,
                internal val repository: ShowRepository,
            )
            """.trimIndent()
        assertThat(before)
            .asFileWithPath(MAIN_PATH)
            .hasLintViolations(
                LintViolation(line = 5, col = 5, detail = ExportedClassInternalConstructorRule.propertyErrorMessage("ShowPresenter", "showId")),
                LintViolation(line = 6, col = 5, detail = ExportedClassInternalConstructorRule.propertyErrorMessage("ShowPresenter", "repository")),
            ).isFormattedAs(after)
    }

    @Test
    fun `does not flag private or overriding constructor properties`() {
        assertThat(
            """
            package test

            @ContributesBinding(AppScope::class)
            public class DefaultRationale internal constructor(
                private val repository: DatastoreRepository,
                override val title: String,
            ) : Rationale
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag a class hidden from Swift`() {
        assertThat(
            """
            package test

            @HiddenFromObjC
            @Inject
            public class SearchMapper(
                private val formatter: Formatter,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag an injected class in an android source set`() {
        assertThat(
            """
            package test

            @ContributesBinding(AppScope::class)
            public class AndroidRationale(
                private val context: Context,
            ) : Rationale
            """.trimIndent(),
        ).asFileWithPath("/repo/features/root/presenter/src/androidMain/kotlin/test/AndroidRationale.kt").hasNoLintViolations()
    }

    @Test
    fun `does not flag an internal or private constructor`() {
        assertThat(
            """
            package test

            @Inject
            public class SearchPresenter internal constructor(
                private val repository: SearchRepository,
            )

            @Inject
            public class ShowPresenter private constructor(
                private val repository: ShowRepository,
            )
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag an internal class or a class nested in one`() {
        assertThat(
            """
            package test

            @Inject
            internal class SearchMapper(
                private val formatter: Formatter,
            )

            internal object Holder {
                @Inject
                class NestedMapper(
                    private val formatter: Formatter,
                )
            }
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag an injected class without constructor parameters`() {
        assertThat(
            """
            package test

            @Inject
            public class ShowMapper

            @Inject
            public class EpisodeMapper()
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `does not flag a class that Metro does not inject`() {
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
    fun `does not flag an injected class in a test source set`() {
        assertThat(
            """
            package test

            @Inject
            public class FakeSearchPresenter(
                private val repository: SearchRepository,
            )
            """.trimIndent(),
        ).asFileWithPath("/repo/features/search/presenter/src/commonTest/kotlin/test/FakeSearchPresenter.kt").hasNoLintViolations()
    }

    @Test
    fun `does not flag an injected class in a data module`() {
        assertThat(
            """
            package test

            @Inject
            public class DefaultSearchRepository(
                private val dao: SearchDao,
            )
            """.trimIndent(),
        ).asFileWithPath("/repo/data/search/implementation/src/commonMain/kotlin/test/DefaultSearchRepository.kt").hasNoLintViolations()
    }

    private companion object {
        const val MAIN_PATH = "/repo/features/search/presenter/src/commonMain/kotlin/test/SearchPresenter.kt"
    }
}
