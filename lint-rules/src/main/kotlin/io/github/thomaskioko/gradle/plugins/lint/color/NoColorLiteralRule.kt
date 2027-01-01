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
package io.github.thomaskioko.gradle.plugins.lint.color

import com.pinterest.ktlint.rule.engine.core.api.AutocorrectDecision
import com.pinterest.ktlint.rule.engine.core.api.ElementType.FILE
import com.pinterest.ktlint.rule.engine.core.api.ElementType.FLOAT_CONSTANT
import com.pinterest.ktlint.rule.engine.core.api.ElementType.INTEGER_CONSTANT
import com.pinterest.ktlint.rule.engine.core.api.Rule
import com.pinterest.ktlint.rule.engine.core.api.RuleAutocorrectApproveHandler
import com.pinterest.ktlint.rule.engine.core.api.RuleId
import io.github.thomaskioko.gradle.plugins.lint.RULE_ABOUT
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

/**
 * Reports color values in main source sets, so that each color comes from the theme or the token file.
 *
 * The rule reports a `Color(...)`, `Color.hsl(...)` or `Color.hsv(...)` call of Compose that has a
 * number argument, or a calculation on numbers such as `73 / 255f`. It also reports the named colors
 * of Compose from `Color.Black` to `Color.Magenta`. `Color.Transparent`, `Color.Unspecified` and a
 * call such as `Color(colors.primary)` stay allowed.
 *
 * A name counts only when the file imports `androidx.compose.ui.graphics.Color`, with or without an
 * alias, or `androidx.compose.ui.graphics.*`, or when the code spells the full name. The rule checks
 * only the files of main source folders, `src/main/` and `src/<name>Main/`, and does not autocorrect.
 * It skips the sample projects in the resources of a test source folder.
 *
 * ## Example
 *
 * ```kotlin
 * // Forbidden:
 * val background = Color(0xFF0049C7)
 * val content = Color.White
 *
 * // Allowed:
 * val background = MaterialTheme.colorScheme.background
 * val scrim = Color.Transparent
 * ```
 */
public class NoColorLiteralRule :
    Rule(
        ruleId = RuleId("tvmaniac:no-color-literal"),
        about = RULE_ABOUT,
    ),
    RuleAutocorrectApproveHandler {
    private var colorNames: Set<String> = emptySet()

    /**
     * Reports every violation of this rule found under the given node.
     *
     * @param node The node that ktlint visits. The file node sets the names of the Compose color for
     *   the nodes under it.
     * @param emit Reports a violation at an offset with its message. This rule never autocorrects.
     */
    override fun beforeVisitChildNodes(
        node: ASTNode,
        emit: (offset: Int, errorMessage: String, canBeAutoCorrected: Boolean) -> AutocorrectDecision,
    ) {
        if (node.elementType == FILE) colorNames = (node.psi as KtFile).composeColorNames()
        if (colorNames.isEmpty()) return

        val value = when (val element = node.psi) {
            is KtCallExpression -> element.colorFromNumber()
            is KtDotQualifiedExpression -> element.namedColor() ?: element.colorFromNumber()
            else -> null
        } ?: return

        val _ = emit(node.startOffset, errorMessage(value), false)
    }

    private fun KtFile.composeColorNames(): Set<String> {
        val path = virtualFilePath.replace('\\', '/')
        val sourceSet = LAST_SOURCE_ROOT.find(path)?.groupValues?.get(1)
            ?: path.substringAfterLast("/src/", "").substringBefore('/')
        if (sourceSet != "main" && !sourceSet.endsWith("Main")) return emptySet()
        if (TEST_RESOURCES.containsMatchIn(path)) return emptySet()

        return (importedColorNames() + "$GRAPHICS_PACKAGE.Color").flatMapTo(mutableSetOf()) { listOf(it, "$it.Companion") }
    }

    private fun KtFile.importedColorNames(): List<String> {
        val (starImports, namedImports) = importDirectives.partition { it.isAllUnder }
        val explicit = namedImports
            .filter { it.importedFqName?.asString() == "$GRAPHICS_PACKAGE.Color" }
            .map { it.aliasName ?: "Color" }
        if (explicit.isNotEmpty()) return explicit

        val isStarImported = starImports.any { it.importedFqName?.asString() == GRAPHICS_PACKAGE }
        val isNameTaken = namedImports.any { (it.aliasName ?: it.importedFqName?.shortName()?.asString()) == "Color" }
        return if (isStarImported && !isNameTaken) listOf("Color") else emptyList()
    }

    private fun KtCallExpression.colorFromNumber(): String? {
        val name = calleeExpression?.text ?: return null
        val isOtherReceiver = (parent as? KtQualifiedExpression)?.selectorExpression == this
        if (name !in colorNames || isOtherReceiver) return null
        return if (hasNumberArgument()) "$name(...)" else null
    }

    private fun KtDotQualifiedExpression.colorFromNumber(): String? {
        val call = selectorExpression as? KtCallExpression ?: return null
        val receiver = receiverExpression.nameOnOneLine()
        val function = call.calleeExpression?.text
        val name = "$receiver.$function"
        val isColor = name in colorNames || (receiver in colorNames && function in COLOR_FUNCTIONS)
        return if (isColor && call.hasNumberArgument()) "$name(...)" else null
    }

    private fun KtCallExpression.hasNumberArgument(): Boolean = valueArguments.any { it.getArgumentExpression().isNumber() }

    private fun KtDotQualifiedExpression.namedColor(): String? {
        if (receiverExpression.nameOnOneLine() !in colorNames || selectorExpression?.text !in NAMED_COLORS) return null
        return nameOnOneLine()
    }

    private fun KtExpression.nameOnOneLine(): String = text.filterNot(Char::isWhitespace)

    private fun KtExpression?.isNumber(): Boolean =
        when (this) {
            is KtConstantExpression -> node.elementType == INTEGER_CONSTANT || node.elementType == FLOAT_CONSTANT
            is KtParenthesizedExpression -> expression.isNumber()
            is KtPrefixExpression -> baseExpression.isNumber()
            is KtBinaryExpression -> operationReference.text in NUMBER_OPERATORS && left.isNumber() && right.isNumber()
            is KtDotQualifiedExpression -> receiverExpression.isNumber() && isNumberConversion()
            else -> false
        }

    private fun KtDotQualifiedExpression.isNumberConversion(): Boolean =
        (selectorExpression as? KtCallExpression)?.calleeExpression?.text in NUMBER_CONVERSIONS

    internal companion object {
        private const val GRAPHICS_PACKAGE: String = "androidx.compose.ui.graphics"

        private val LAST_SOURCE_ROOT: Regex = Regex("^.*/src/([^/]+)/(?:kotlin|java)/")

        private val TEST_RESOURCES: Regex = Regex("/src/(?:test[^/]*|[^/]*Test)/resources/")

        private val COLOR_FUNCTIONS: Set<String> = setOf("hsl", "hsv")

        private val NUMBER_OPERATORS: Set<String> = setOf("+", "-", "*", "/", "%", "shl", "shr", "ushr", "and", "or", "xor")

        private val NUMBER_CONVERSIONS: Set<String> = setOf(
            "toByte",
            "toShort",
            "toInt",
            "toLong",
            "toUByte",
            "toUShort",
            "toUInt",
            "toULong",
            "toFloat",
            "toDouble",
        )

        private val NAMED_COLORS: Set<String> = setOf(
            "Black",
            "DarkGray",
            "Gray",
            "LightGray",
            "White",
            "Red",
            "Green",
            "Blue",
            "Yellow",
            "Cyan",
            "Magenta",
        )

        /**
         * Builds the lint error message for a color value.
         *
         * @param value The color value as the message shows it, such as `Color.White` or `Color(...)`.
         */
        internal fun errorMessage(value: String): String =
            "'$value' is a color value. Use a color of the theme or the token file."
    }
}
