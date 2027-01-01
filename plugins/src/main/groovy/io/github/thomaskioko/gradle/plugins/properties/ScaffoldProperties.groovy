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
package io.github.thomaskioko.gradle.plugins.properties

import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensions
import org.gradle.api.Project
import org.gradle.api.Transformer
import org.gradle.api.provider.Provider

/**
 * The Gradle properties that the plugins read, as lazy providers.
 */
final class ScaffoldProperties {

    final Provider<Boolean> composeReports
    final Provider<Boolean> debugOnly
    final Provider<Boolean> enableIos
    final Provider<Boolean> iosSimulatorCodegen
    final Provider<Boolean> linuxTestJvmCodegen
    final Provider<Boolean> enableLintRules
    final Provider<Boolean> javaToolchainsStrict
    final Provider<Boolean> explicitApi
    final Provider<String> appVersionSuffix
    final Provider<String> packageName
    final Provider<String> designTokensSwiftDir
    final Provider<String> releaseType
    final Provider<Boolean> releaseBeta
    final Provider<Boolean> releaseDryRun
    final Provider<String> releaseStoreFile
    final Provider<String> releaseStorePassword
    final Provider<String> releaseKeyAlias
    final Provider<String> releaseKeyPassword

    /**
     * Reads each property from the Gradle properties of the project.
     *
     * @param project the project whose Gradle properties are read.
     */
    ScaffoldProperties(Project project) {
        composeReports = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.COMPOSE_REPORTS, false)
        debugOnly = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.APP_DEBUG_ONLY, false)
        enableIos = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.APP_ENABLE_IOS, false)
        iosSimulatorCodegen = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.APP_IOS_SIMULATOR_CODEGEN, false)
        linuxTestJvmCodegen = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.APP_LINUX_TEST_JVM_CODEGEN, false)
        enableLintRules = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.APP_ENABLE_LINT_RULES, false)
        javaToolchainsStrict = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.JAVA_TOOLCHAINS_STRICT, false)
        explicitApi = GradlePropertiesExtensions.booleanProperty(project, PropertyKeys.KOTLIN_EXPLICIT_API, true)
        appVersionSuffix = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.APP_VERSION_SUFFIX).orElse('-beta')
        packageName = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.PACKAGE_NAME)
        designTokensSwiftDir = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.DESIGN_TOKENS_SWIFT_DIR)
        releaseType = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_TYPE).orElse('minor')
        releaseBeta = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_BETA)
            .map(new IsPropertySet())
            .orElse(Boolean.FALSE)
        releaseDryRun = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_DRY_RUN)
            .map(new IsPropertySet())
            .orElse(Boolean.FALSE)
        releaseStoreFile = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_STORE_FILE)
        releaseStorePassword = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_STORE_PASSWORD)
        releaseKeyAlias = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_KEY_ALIAS)
        releaseKeyPassword = GradlePropertiesExtensions.stringProperty(project, PropertyKeys.RELEASE_KEY_PASSWORD)
    }

    /**
     * Returns the {@code scaffoldProperties} extension of the project, and registers it on the
     * first call.
     *
     * @param project the project that holds the extension.
     * @return the properties of the project.
     */
    static ScaffoldProperties scaffoldProperties(Project project) {
        ScaffoldProperties existing = project.extensions.findByType(ScaffoldProperties)
        if (existing != null) return existing
        ScaffoldProperties instance = new ScaffoldProperties(project)
        project.extensions.add(ScaffoldProperties, 'scaffoldProperties', instance)
        return instance
    }
}

/**
 * Turns the value of a Gradle property into {@code true}, so that a property that is set at all
 * switches a flag on.
 */
final class IsPropertySet implements Transformer<Boolean, String> {

    /**
     * Returns {@code true} for any value of the property.
     *
     * @param value the value of the property.
     * @return {@code true}.
     */
    @Override
    Boolean transform(String value) {
        return Boolean.TRUE
    }
}
