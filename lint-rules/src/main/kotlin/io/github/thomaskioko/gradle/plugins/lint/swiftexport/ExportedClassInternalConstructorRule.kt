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
import com.pinterest.ktlint.rule.engine.core.api.ifAutocorrectAllowed
import io.github.thomaskioko.gradle.plugins.lint.RULE_ABOUT
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParameter

/**
 * Keeps the dependencies of a class out of the Swift header in a module that the iOS framework
 * exports: a presenter module, a nav module, or the framework module.
 *
 * Kotlin/Native exports every public constructor and every public property of an exported class
 * to Objective-C and Swift. The header then declares each of their types, such as a repository or
 * an interactor from a `data` or `domain` module, and every type those declare in turn. Metro
 * generates its factories in the same module, so an `internal` constructor still injects.
 *
 * The rule checks a class that is not an interface, in a source set that the iOS framework
 * compiles, when the class and every class that contains it is neither `private` nor `internal`,
 * and has no `@HiddenFromObjC`. It reports:
 *
 * - A primary constructor that has parameters and is neither `internal` nor `private`, when Metro
 *   injects the class or a constructor parameter is a `private val` or `private var`. Metro injects
 *   a class that carries `@Inject`, `@AssistedInject`, `@ContributesBinding`, `@ContributesIntoSet`
 *   or `@ContributesIntoMap`, or whose primary constructor carries `@Inject`.
 * - A constructor property of a class that Metro injects, when the property is not `private`,
 *   `internal`, `protected` or `override`.
 *
 * The fixes are autocorrect-able: the rule makes the constructor or the property `internal`.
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
public class ExportedClassInternalConstructorRule :
    Rule(
        ruleId = RuleId("tvmaniac:exported-class-internal-constructor"),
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

        val name = ktClass.name ?: return
        val constructor = ktClass.primaryConstructor ?: return
        val parameters = constructor.valueParameters
        if (parameters.isEmpty()) return

        val injected = ktClass.isMetroInjected()
        val holdsDependencies = parameters.any { it.hasValOrVar() && it.hasModifier(KtTokens.PRIVATE_KEYWORD) }
        if ((injected || holdsDependencies) && NOT_EXPORTED_VISIBILITIES.none(constructor::hasModifier)) {
            emit(node.startOffset, errorMessage(name), true)
                .ifAutocorrectAllowed { constructor.node.makeConstructorInternal() }
        }

        if (!injected) return
        parameters.filter { it.isExportedProperty() }.forEach { parameter ->
            emit(parameter.node.startOffset, propertyErrorMessage(name, parameter.name.orEmpty()), true)
                .ifAutocorrectAllowed { parameter.node.addInternalModifier() }
        }
    }

    private fun KtParameter.isExportedProperty(): Boolean =
        hasValOrVar() && EXPORTED_PROPERTY_EXCLUSIONS.none(::hasModifier)

    internal companion object {
        private val EXPORTED_PROPERTY_EXCLUSIONS = listOf(
            KtTokens.PRIVATE_KEYWORD,
            KtTokens.INTERNAL_KEYWORD,
            KtTokens.PROTECTED_KEYWORD,
            KtTokens.OVERRIDE_KEYWORD,
        )

        /**
         * Builds the lint error message for an exported class with a public constructor.
         *
         * @param className The simple name of the class that was flagged.
         */
        internal fun errorMessage(className: String): String =
            "$className has a public constructor in a module that the iOS framework exports, so " +
                "Kotlin/Native exports every constructor parameter type to Swift. Make the " +
                "constructor internal: `class $className internal constructor(...)`."

        /**
         * Builds the lint error message for a public constructor property of an injected class.
         *
         * @param className The simple name of the class that declares the property.
         * @param propertyName The name of the constructor property that was flagged.
         */
        internal fun propertyErrorMessage(className: String, propertyName: String): String =
            "$className.$propertyName is a public property of a class that Metro injects, so " +
                "Kotlin/Native exports its type to Swift. Make it private or internal."
    }
}
