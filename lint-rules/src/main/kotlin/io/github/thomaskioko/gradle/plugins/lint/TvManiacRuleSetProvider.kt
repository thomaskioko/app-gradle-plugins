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
package io.github.thomaskioko.gradle.plugins.lint

import com.pinterest.ktlint.cli.ruleset.core.api.RuleSetProviderV3
import com.pinterest.ktlint.rule.engine.core.api.RuleProvider
import com.pinterest.ktlint.rule.engine.core.api.RuleSetId
import io.github.thomaskioko.gradle.plugins.lint.codegen.NoManualNavBindingRule
import io.github.thomaskioko.gradle.plugins.lint.codegen.PresenterCodegenAnnotationRule
import io.github.thomaskioko.gradle.plugins.lint.color.NoColorLiteralRule
import io.github.thomaskioko.gradle.plugins.lint.metro.MetroRedundantInjectRule
import io.github.thomaskioko.gradle.plugins.lint.navigation.NoCustomNavigatorInterfaceRule
import io.github.thomaskioko.gradle.plugins.lint.navigation.NoMutatingRouterImportRule
import io.github.thomaskioko.gradle.plugins.lint.navigation.NoNavigationConstructOutsideNavRule
import io.github.thomaskioko.gradle.plugins.lint.preview.NoStyleWrapperInPreviewRule
import io.github.thomaskioko.gradle.plugins.lint.swiftexport.ExportedClassInternalConstructorRule
import io.github.thomaskioko.gradle.plugins.lint.swiftexport.InjectedClassInternalUnlessPresenterRule
import io.github.thomaskioko.gradle.plugins.lint.swiftexport.KotlinOnlyDeclarationHiddenFromObjcRule
import io.github.thomaskioko.gradle.plugins.lint.tests.TestNameFormatRule

/**
 * Entry point for the Tv Maniac ktlint rule set. Implements [RuleSetProviderV3] so ktlint and
 * Spotless discover the rules through the Java service loader on the classpath.
 *
 * The rule set ID is `tvmaniac`. Each rule reports under `tvmaniac:<rule-id>` in lint output.
 *
 * ## Rules
 *
 * - [NoMutatingRouterImportRule] (`tvmaniac:no-mutating-router-import`) blocks Decompose router
 *   mutation imports outside `navigation/` modules.
 * - [NoNavigationConstructOutsideNavRule] (`tvmaniac:no-navigation-construct-outside-nav`) blocks
 *   constructing `StackNavigation` and `SlotNavigation` outside `navigation/` modules.
 * - [NoCustomNavigatorInterfaceRule] (`tvmaniac:no-custom-navigator-interface`) blocks declaring
 *   feature specific `*Navigator` interfaces; presenters must inject the canonical `Navigator` or
 *   `SheetNavigator` from `navigation/api`.
 * - [NoStyleWrapperInPreviewRule] (`tvmaniac:no-style-wrapper-in-preview`) blocks redundant
 *   styling wrappers inside `@Preview` composables (configurable via `.editorconfig`).
 * - [MetroRedundantInjectRule] (`tvmaniac:metro-redundant-inject`) removes redundant `@Inject`
 *   on classes that already declare a Metro `@Contributes...` annotation.
 * - [ExportedClassInternalConstructorRule] (`tvmaniac:exported-class-internal-constructor`)
 *   requires an `internal` constructor on a public class that Metro injects or that holds
 *   `private` dependencies, and non-public constructor properties on an injected class, in a module
 *   that the iOS framework exports. Kotlin/Native then does not export their types to Swift.
 * - [InjectedClassInternalUnlessPresenterRule] (`tvmaniac:injected-class-internal-unless-presenter`)
 *   requires every class that Metro injects in a module that the iOS framework exports to be
 *   `internal`, unless its name ends in `Presenter`.
 * - [KotlinOnlyDeclarationHiddenFromObjcRule] (`tvmaniac:kotlin-only-declaration-hidden-from-objc`)
 *   requires `internal` or `@HiddenFromObjC` on public top level functions and properties, and on
 *   binding containers, in a module that the iOS framework exports.
 * - [PresenterCodegenAnnotationRule] (`tvmaniac:presenter-needs-codegen-annotation`) requires
 *   every Metro-injected `Presenter` class to carry `@NavDestination` or `@AppRoot` so the
 *   codegen processor wires it into the navigation graph.
 * - [NoManualNavBindingRule] (`tvmaniac:no-manual-nav-binding`) forbids hand-written
 *   `@Provides @IntoSet` providers for `NavRoot`, `NavRootBinding`, `NavDestination`, or
 *   `NavRouteBinding`. Codegen owns those multibindings whenever a presenter is annotated with
 *   `@NavDestination` or `@AppRoot`.
 * - [TestNameFormatRule] (`tvmaniac:test-name-format`) enforces the `should X given Y` test
 *   naming convention.
 * - [NoColorLiteralRule] (`tvmaniac:no-color-literal`) reports `Color(`, `Color.hsl(` and
 *   `Color.hsv(` of Compose with a number, and the named colors of Compose, in main source sets.
 *
 * Consumers do not reference this class directly. ktlint loads it through the service file at
 * `META-INF/services/com.pinterest.ktlint.cli.ruleset.core.api.RuleSetProviderV3`.
 */
@Suppress("unused")
public class TvManiacRuleSetProvider : RuleSetProviderV3(RuleSetId(RULE_SET_ID)) {
    /**
     * Returns every rule in this set. ktlint calls this once when it loads the provider.
     */
    override fun getRuleProviders(): Set<RuleProvider> = setOf(
        RuleProvider { NoMutatingRouterImportRule() },
        RuleProvider { NoNavigationConstructOutsideNavRule() },
        RuleProvider { NoCustomNavigatorInterfaceRule() },
        RuleProvider { NoStyleWrapperInPreviewRule() },
        RuleProvider { MetroRedundantInjectRule() },
        RuleProvider { ExportedClassInternalConstructorRule() },
        RuleProvider { InjectedClassInternalUnlessPresenterRule() },
        RuleProvider { KotlinOnlyDeclarationHiddenFromObjcRule() },
        RuleProvider { PresenterCodegenAnnotationRule() },
        RuleProvider { NoManualNavBindingRule() },
        RuleProvider { NoColorLiteralRule() },
    )

    private companion object {
        const val RULE_SET_ID = "tvmaniac"
    }
}
