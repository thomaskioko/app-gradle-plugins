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
package io.github.thomaskioko.gradle.plugins.lint.metro

import com.pinterest.ktlint.rule.engine.core.api.AutocorrectDecision
import com.pinterest.ktlint.rule.engine.core.api.ElementType.CLASS
import com.pinterest.ktlint.rule.engine.core.api.ElementType.CONSTRUCTOR_KEYWORD
import com.pinterest.ktlint.rule.engine.core.api.ElementType.MODIFIER_LIST
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PRIMARY_CONSTRUCTOR
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PUBLIC_KEYWORD
import com.pinterest.ktlint.rule.engine.core.api.ElementType.VALUE_PARAMETER_LIST
import com.pinterest.ktlint.rule.engine.core.api.ElementType.WHITE_SPACE
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleAutocorrectApproveHandler
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import com.pinterest.ktlint.rule.engine.core.api.ifAutocorrectAllowed
import io.github.thomaskioko.gradle.plugins.lint.RULE_ABOUT
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.CompositeElement
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.LeafPsiElement
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.PsiWhiteSpaceImpl
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject

/**
 * Requires an `internal` primary constructor on every public class that Metro injects in the main
 * source sets of a presenter module.
 *
 * Kotlin/Native exports every public constructor of an exported module to Objective-C and Swift.
 * The header then declares each constructor parameter type, such as a repository or an
 * interactor from a `data` or `domain` module, and every type those declare in turn. Metro
 * generates its factories in the same module, so an `internal` constructor still injects.
 *
 * The rule reports a class that matches all of these:
 *
 * - The file is under `/presenter/src/` in a source set whose name does not contain `test`.
 * - The class, and every class that contains it, is neither `private` nor `internal`.
 * - The class carries `@Inject`, `@AssistedInject`, `@ContributesBinding`, `@ContributesIntoSet`
 *   or `@ContributesIntoMap`, or its primary constructor carries `@Inject`.
 * - The primary constructor has at least one parameter, and is not `internal` or `private`. A
 *   constructor without parameters exports no other type.
 *
 * The fix is autocorrect-able: it makes the primary constructor `internal`.
 *
 * ## Example
 *
 * ```kotlin
 * // Forbidden:
 * @Inject
 * public class SearchShowsPresenter(
 *     private val searchRepository: SearchRepository,
 * )
 *
 * // Allowed:
 * @Inject
 * public class SearchShowsPresenter internal constructor(
 *     private val searchRepository: SearchRepository,
 * )
 * ```
 */
public class InternalPresenterConstructorRule :
    Rule(
        ruleId = RuleId("tvmaniac:injected-presenter-class-internal-constructor"),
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
        if (!ktFile.virtualFilePath.isPresenterMainSource()) return
        if (!ktClass.isExported()) return
        if (!ktClass.isInjected()) return

        val constructor = ktClass.primaryConstructor ?: return
        if (constructor.valueParameters.isEmpty()) return
        if (HIDDEN_VISIBILITIES.any(constructor::hasModifier)) return

        val name = ktClass.name ?: return
        emit(node.startOffset, errorMessage(name), true)
            .ifAutocorrectAllowed { constructor.node.makeInternal() }
    }

    private fun ASTNode.makeInternal() {
        val modifierList = findChildByType(MODIFIER_LIST)
        val publicKeyword = modifierList?.findChildByType(PUBLIC_KEYWORD)
        when {
            publicKeyword != null -> modifierList.replaceChild(publicKeyword, internalKeyword())

            modifierList != null -> {
                modifierList.addChild(PsiWhiteSpaceImpl(" "), null)
                modifierList.addChild(internalKeyword(), null)
            }

            else -> {
                val firstChild = firstChildNode
                addChild(CompositeElement(MODIFIER_LIST).apply { rawAddChildren(internalKeyword()) }, firstChild)
                addChild(PsiWhiteSpaceImpl(" "), firstChild)
            }
        }
        if (findChildByType(CONSTRUCTOR_KEYWORD) == null) {
            addChild(LeafPsiElement(CONSTRUCTOR_KEYWORD, "constructor"), findChildByType(VALUE_PARAMETER_LIST))
        }
        if (treePrev?.elementType != WHITE_SPACE) {
            treeParent.addChild(PsiWhiteSpaceImpl(" "), this)
        }
    }

    private fun internalKeyword(): LeafPsiElement = LeafPsiElement(KtTokens.INTERNAL_KEYWORD, "internal")

    private fun String.isPresenterMainSource(): Boolean {
        val sourceSet = replace('\\', '/').substringAfter(PRESENTER_SOURCE_ROOT, "").substringBefore('/')
        return sourceSet.isNotEmpty() && !sourceSet.contains("test", ignoreCase = true)
    }

    private fun KtClass.isExported(): Boolean =
        generateSequence<KtClassOrObject>(this) { it.containingClassOrObject }
            .none { owner -> HIDDEN_VISIBILITIES.any(owner::hasModifier) }

    private fun KtClass.isInjected(): Boolean =
        annotationEntries.any { it.shortName?.asString() in INJECTION_ANNOTATIONS } ||
            primaryConstructor?.annotationEntries.orEmpty().any { it.shortName?.asString() == INJECT_ANNOTATION }

    internal companion object {
        internal const val PRESENTER_SOURCE_ROOT: String = "/presenter/src/"
        internal const val INJECT_ANNOTATION: String = "Inject"

        internal val INJECTION_ANNOTATIONS: Set<String> = setOf(
            INJECT_ANNOTATION,
            "AssistedInject",
            "ContributesBinding",
            "ContributesIntoSet",
            "ContributesIntoMap",
        )

        internal val HIDDEN_VISIBILITIES: List<KtModifierKeywordToken> = listOf(KtTokens.INTERNAL_KEYWORD, KtTokens.PRIVATE_KEYWORD)

        /**
         * Builds the lint error message for an injected presenter class with a public constructor.
         *
         * @param className The simple name of the class that was flagged.
         */
        internal fun errorMessage(className: String): String =
            "$className is injected by Metro and has a public constructor, so Kotlin/Native exports " +
                "every constructor parameter type to Swift. Make the constructor internal: " +
                "`class $className internal constructor(...)`."
    }
}
