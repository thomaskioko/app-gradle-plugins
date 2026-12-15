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

import com.pinterest.ktlint.rule.engine.core.api.ElementType.CONSTRUCTOR_KEYWORD
import com.pinterest.ktlint.rule.engine.core.api.ElementType.MODIFIER_LIST
import com.pinterest.ktlint.rule.engine.core.api.ElementType.PUBLIC_KEYWORD
import com.pinterest.ktlint.rule.engine.core.api.ElementType.VALUE_PARAMETER_LIST
import com.pinterest.ktlint.rule.engine.core.api.ElementType.WHITE_SPACE
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.CompositeElement
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.LeafPsiElement
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.PsiWhiteSpaceImpl
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotated
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.psiUtil.containingClassOrObject

/**
 * Module source roots whose public declarations Kotlin/Native writes into the Swift header of the
 * iOS framework: presenter modules, nav modules, and the framework module itself.
 */
internal val SWIFT_EXPORTED_SOURCE_ROOTS: List<String> = listOf(
    "/presenter/src/",
    "/nav/src/",
    "/ios-framework/src/",
)

/**
 * Prefixes of the source sets that the iOS framework compiles. `androidMain` and `jvmMain` never
 * reach Swift.
 */
internal val IOS_SOURCE_SET_PREFIXES: List<String> = listOf("common", "ios", "apple", "native")

/**
 * The annotations with which Metro injects a class.
 */
internal val METRO_INJECTION_ANNOTATIONS: Set<String> = setOf(
    "Inject",
    "AssistedInject",
    "ContributesBinding",
    "ContributesIntoSet",
    "ContributesIntoMap",
)

/**
 * The visibility modifiers that keep a declaration out of the Swift header.
 */
internal val NOT_EXPORTED_VISIBILITIES: List<KtModifierKeywordToken> = listOf(KtTokens.INTERNAL_KEYWORD, KtTokens.PRIVATE_KEYWORD)

/**
 * Returns `true` when this file is in a main source set that the iOS framework compiles, of a
 * module in [SWIFT_EXPORTED_SOURCE_ROOTS]. A source set whose name contains `test` is never in
 * scope.
 */
internal fun KtFile.isSwiftExportedSource(): Boolean {
    val path = virtualFilePath.replace('\\', '/')
    return SWIFT_EXPORTED_SOURCE_ROOTS.any { root ->
        val sourceSet = path.substringAfter(root, "").substringBefore('/')
        sourceSet.isNotEmpty() &&
            !sourceSet.contains("test", ignoreCase = true) &&
            IOS_SOURCE_SET_PREFIXES.any(sourceSet::startsWith)
    }
}

/**
 * Returns `true` when this declaration carries `@HiddenFromObjC`.
 */
internal fun KtAnnotated.isHiddenFromObjC(): Boolean = annotationEntries.any { it.shortName?.asString() == "HiddenFromObjC" }

/**
 * Returns `true` when this declaration is neither `internal` nor `private`, and has no
 * `@HiddenFromObjC`.
 */
internal fun KtDeclaration.isExportedToSwift(): Boolean = NOT_EXPORTED_VISIBILITIES.none(::hasModifier) && !isHiddenFromObjC()

/**
 * Returns `true` when this class, and every class that contains it, is exported to Swift.
 */
internal fun KtClassOrObject.isExportedWithOwners(): Boolean =
    generateSequence(this) { it.containingClassOrObject }.all { it.isExportedToSwift() }

/**
 * Returns `true` when Metro injects this class: the class carries one of
 * [METRO_INJECTION_ANNOTATIONS], or its primary constructor carries `@Inject`.
 */
internal fun KtClassOrObject.isMetroInjected(): Boolean =
    annotationEntries.any { it.shortName?.asString() in METRO_INJECTION_ANNOTATIONS } ||
        primaryConstructor?.annotationEntries.orEmpty().any { it.shortName?.asString() == "Inject" }

/**
 * Makes the primary constructor of this node `internal`, and adds the `constructor` keyword when
 * the declaration has none.
 */
internal fun ASTNode.makeConstructorInternal() {
    addInternalModifier()
    if (findChildByType(CONSTRUCTOR_KEYWORD) == null) {
        addChild(LeafPsiElement(CONSTRUCTOR_KEYWORD, "constructor"), findChildByType(VALUE_PARAMETER_LIST))
    }
    if (treePrev?.elementType != WHITE_SPACE) {
        treeParent.addChild(PsiWhiteSpaceImpl(" "), this)
    }
}

/**
 * Makes this declaration `internal`: it replaces a `public` modifier, or adds `internal` after the
 * annotations of the declaration.
 */
internal fun ASTNode.addInternalModifier() {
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
}

private fun internalKeyword(): LeafPsiElement = LeafPsiElement(KtTokens.INTERNAL_KEYWORD, "internal")
