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

/**
 * The names of the Gradle properties that the plugins read.
 */
final class PropertyKeys {

    public static final String APP_DEBUG_ONLY = 'app.debugOnly'
    public static final String APP_ENABLE_IOS = 'app.enableIos'
    public static final String APP_IOS_SIMULATOR_CODEGEN = 'app.iosSimulatorCodegen'
    public static final String APP_LINUX_TEST_JVM_CODEGEN = 'app.linuxTestJvmCodegen'
    public static final String APP_ENABLE_LINT_RULES = 'app.enableLintRules'
    public static final String APP_VERSION_SUFFIX = 'app.versionSuffix'

    public static final String COMPOSE_REPORTS = 'compose.enableCompilerReports'

    public static final String PACKAGE_NAME = 'package.name'

    public static final String DESIGN_TOKENS_SWIFT_DIR = 'scaffold.designTokens.swiftDir'

    public static final String JAVA_TOOLCHAINS_STRICT = 'java.toolchains.strict'

    public static final String KOTLIN_EXPLICIT_API = 'kotlin.explicitApi'

    public static final String RELEASE_TYPE = 'type'
    public static final String RELEASE_BETA = 'beta'
    public static final String RELEASE_DRY_RUN = 'dryRun'

    public static final String RELEASE_STORE_FILE = 'releaseStoreFile'
    public static final String RELEASE_STORE_PASSWORD = 'releaseStorePassword'
    public static final String RELEASE_KEY_ALIAS = 'releaseKeyAlias'
    public static final String RELEASE_KEY_PASSWORD = 'releaseKeyPassword'

    private PropertyKeys() {
    }
}
