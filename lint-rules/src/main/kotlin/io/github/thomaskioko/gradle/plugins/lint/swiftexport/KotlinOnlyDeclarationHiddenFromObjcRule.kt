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
import com.pinterest.ktlint.rule.engine.core.api.ElementType.FUN
import com.pinterest.ktlint.rule.engine.core.api.ElementType.OBJECT_DECLARATION
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PROPERTY
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleAutocorrectApproveHandler
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import io.github.thomaskioko.gradle.plugins.lint.RULE_ABOUT
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty

/**
 * Hides the declarations that only Kotlin uses from the Swift header, in a module that the iOS
 * framework exports: a presenter module, a nav module, or the framework module.
 *
 * Swift gets its state from a presenter and sends it actions, so it needs no top level function or
 * property of these modules, and it creates no binding container. Kotlin/Native still writes each
 * public one into the Swift header, with every type in its signature, such as an interactor that a
 * navigation helper takes. An extension function on a class is exported as a method of that class,
 * so Swift can call it as `theme.toThemeModel()`. The iOS build fails when Swift calls a hidden
 * declaration: move that mapping into the presenter or into Swift.
 *
 * The rule reports a declaration in a source set that the iOS framework compiles, when it is
 * neither `private` nor `internal`, and has no `@HiddenFromObjC`, and it is one of these:
 *
 * - A top level function, except one with a `reified` type parameter, which Kotlin/Native does
 *   not export.
 * - A top level property that is not `const`. A constant exports no other type.
 * - A class or object that carries `@BindingContainer`, and every class that contains it.
 *
 * The rule cannot autocorrect, because the fix needs an opt-in and two imports. Make the
 * declaration `internal`, or add `@HiddenFromObjC` with `@OptIn(ExperimentalObjCRefinement::class)`
 * when another Kotlin module uses it.
 *
 * ## Example
 *
 * ```kotlin
 * // Forbidden:
 * public suspend fun Navigator.promptForEpisodeRating(
 *     interactor: ShouldPromptForRatingInteractor,
 *     episodeId: Long,
 * )
 *
 * // Allowed:
 * @OptIn(ExperimentalObjCRefinement::class)
 * @HiddenFromObjC
 * public suspend fun Navigator.promptForEpisodeRating(
 *     interactor: ShouldPromptForRatingInteractor,
 *     episodeId: Long,
 * )
 * ```
 */
public class KotlinOnlyDeclarationHiddenFromObjcRule :
    Rule(
        ruleId = RuleId("tvmaniac:kotlin-only-declaration-hidden-from-objc"),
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
        if (node.elementType !in CHECKED_ELEMENTS) return

        val declaration = node.psi as? KtDeclaration ?: return
        val ktFile = declaration.containingFile as? KtFile ?: return
        if (!ktFile.isSwiftExportedSource()) return

        val name = when (declaration) {
            is KtNamedFunction -> declaration.takeIf { it.isTopLevel && !it.hasReifiedTypeParameter() }?.name
            is KtProperty -> declaration.takeIf { it.isTopLevel && !it.hasModifier(KtTokens.CONST_KEYWORD) }?.name
            is KtClassOrObject -> declaration.takeIf { it.isBindingContainer() && it.isExportedWithOwners() }?.name
            else -> null
        } ?: return
        if (!declaration.isExportedToSwift()) return

        val _ = emit(node.startOffset, errorMessage(name), false)
    }

    private fun KtNamedFunction.hasReifiedTypeParameter(): Boolean =
        typeParameters.any { it.hasModifier(KtTokens.REIFIED_KEYWORD) }

    private fun KtClassOrObject.isBindingContainer(): Boolean =
        annotationEntries.any { it.shortName?.asString() == BINDING_CONTAINER_ANNOTATION }

    internal companion object {
        internal const val BINDING_CONTAINER_ANNOTATION: String = "BindingContainer"

        private val CHECKED_ELEMENTS = setOf(FUN, PROPERTY, CLASS, OBJECT_DECLARATION)

        /**
         * Builds the lint error message for a public declaration that only Kotlin uses.
         *
         * @param name The name of the declaration that was flagged.
         */
        internal fun errorMessage(name: String): String =
            "$name is public in a module that the iOS framework exports, so Kotlin/Native writes " +
                "it and every type in its signature into the Swift header. Make it internal, or add " +
                "@HiddenFromObjC with @OptIn(ExperimentalObjCRefinement::class) when another Kotlin " +
                "module uses it."
    }
}
