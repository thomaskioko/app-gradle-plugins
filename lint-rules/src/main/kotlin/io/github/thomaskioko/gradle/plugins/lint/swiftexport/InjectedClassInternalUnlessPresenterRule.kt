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

import com.pinterest.ktlint.rule.engine.core.api.AutocorrectDecision
import com.pinterest.ktlint.rule.engine.core.api.ElementType.CLASS
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleAutocorrectApproveHandler
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import io.github.thomaskioko.gradle.plugins.lint.RULE_ABOUT
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile

/**
 * Requires every class that Metro injects in a module that the iOS framework exports to be
 * `internal`, unless it is a presenter.
 *
 * Swift uses only the presenters of these modules. Kotlin/Native still writes every other public
 * class into the Swift header, with its public functions and each type that they use, such as the
 * domain models that a mapper takes. An `internal` constructor does not hide those functions.
 *
 * The rule reports a class that matches all of these:
 *
 * - The file is in a source set that the iOS framework compiles, of a presenter module, a nav
 *   module, or the framework module.
 * - The class, and every class that contains it, is neither `private` nor `internal`, and has no
 *   `@HiddenFromObjC`.
 * - Metro injects the class: it carries `@Inject`, `@AssistedInject`, `@ContributesBinding`,
 *   `@ContributesIntoSet` or `@ContributesIntoMap`, or its primary constructor carries `@Inject`.
 * - The name of the class does not end in `Presenter`.
 *
 * The rule cannot autocorrect, because another module can use the class. Make the class
 * `internal`, or add `@HiddenFromObjC` when another Kotlin module uses it. A Metro graph in another
 * module uses each `@ContributesBinding`, `@ContributesIntoSet` or `@ContributesIntoMap` class
 * that it aggregates, and it does not see an `internal` one.
 *
 * ## Example
 *
 * ```kotlin
 * // Forbidden:
 * @Inject
 * public class StatisticsStateMapper(
 *     private val localizer: Localizer,
 * ) {
 *     public fun map(statistics: WatchStatistics): StatisticsState = ...
 * }
 *
 * // Allowed:
 * @Inject
 * internal class StatisticsStateMapper(
 *     private val localizer: Localizer,
 * ) {
 *     fun map(statistics: WatchStatistics): StatisticsState = ...
 * }
 * ```
 */
public class InjectedClassInternalUnlessPresenterRule :
    Rule(
        ruleId = RuleId("tvmaniac:injected-class-internal-unless-presenter"),
        about = RULE_ABOUT,
    ),
    RuleAutocorrectApproveHandler {
    /**
     * Reports every violation of this rule found under the given node.
     */
    override fun beforeVisitChildNodes(
        node: ASTNode,
        emit: (offset: Int, errorMessage: String, canBeAutoCorrected: Boolean) -> AutocorrectDecision,
    ) {
        if (node.elementType != CLASS) return

        val ktClass = node.psi as? KtClass ?: return
        if (ktClass.isInterface()) return
        val ktFile = ktClass.containingFile as? KtFile ?: return
        if (!ktFile.isSwiftExportedSource()) return
        if (!ktClass.isExportedWithOwners()) return
        if (!ktClass.isMetroInjected()) return

        val name = ktClass.name ?: return
        if (name.endsWith(PRESENTER_SUFFIX)) return

        val _ = emit(node.startOffset, errorMessage(name), false)
    }

    internal companion object {
        internal const val PRESENTER_SUFFIX: String = "Presenter"

        /**
         * Builds the lint error message for a public injected class that is not a presenter.
         *
         * @param className The simple name of the class that was flagged.
         */
        internal fun errorMessage(className: String): String =
            "$className is injected by Metro and is public in a module that the iOS framework " +
                "exports, so Kotlin/Native exports its public functions and their types to Swift. " +
                "Swift uses only presenters: make the class internal, or add @HiddenFromObjC when " +
                "another Kotlin module uses it, such as a Metro graph that aggregates the binding."
    }
}
