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
package io.github.thomaskioko.gradle.plugins.extensions

import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty

/**
 * Configures the generated {@code BuildConfig} class produced by the {@code buildconfig} plugin.
 *
 * <p>The plugin generates a Kotlin {@code BuildConfig} object whose constants come from three
 * sources: literal values declared through {@link #stringField}, {@link #booleanField}, and
 * {@link #intField}; entries that read from {@code local.properties} or environment variables
 * through {@link #buildConfigField}; and the project's {@link #getPackageName()}.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   buildConfig {
 *     packageName.set("com.example.app")
 *     stringField("BASE_URL", "https://api.example.com")
 *     booleanField("ANALYTICS_ENABLED", true)
 *     buildConfigField("TMDB_API_KEY")
 *   }
 * }
 * </pre>
 */
abstract class BuildConfigExtension {

    private final Project project

    private final ListProperty<String> missingKeys

    private final SetProperty<String> secretFieldNames

    private Properties localProperties

    /**
     * Creates the extension for one project, with an empty map for each kind of constant. Gradle
     * calls this constructor and passes the project the extension is attached to.
     *
     * @param project the Gradle project this extension is attached to.
     */
    BuildConfigExtension(Project project) {
        this.project = project
        getStringFields().convention(Collections.<String, String>emptyMap())
        getBooleanFields().convention(Collections.<String, Boolean>emptyMap())
        getIntFields().convention(Collections.<String, Integer>emptyMap())
        missingKeys = project.objects.listProperty(String).convention(Collections.<String>emptyList())
        secretFieldNames = project.objects.setProperty(String).convention(Collections.<String>emptySet())
    }

    /**
     * Package name written into the generated {@code BuildConfig} class. Required.
     */
    abstract Property<String> getPackageName()

    /**
     * String constants to emit. Keys are constant names; values are constant contents. Defaults to
     * an empty map.
     */
    abstract MapProperty<String, String> getStringFields()

    /**
     * Boolean constants to emit. Keys are constant names; values are constant contents. Defaults
     * to an empty map.
     */
    abstract MapProperty<String, Boolean> getBooleanFields()

    /**
     * Int constants to emit. Keys are constant names; values are constant contents. Defaults to an
     * empty map.
     */
    abstract MapProperty<String, Integer> getIntFields()

    /**
     * Names of the {@link #buildConfigField} entries that have no value in {@code local.properties}
     * or the environment. The {@code generateBuildConfig} task fails when the list is not empty.
     *
     * @return a read-only view of the names.
     */
    @InternalPluginApi
    final Provider<List<String>> getMissingKeys() {
        return missingKeys.map((List<String> keys) -> keys)
    }

    /**
     * Names of every {@link #buildConfigField} entry, with or without a value. Each name stays in the
     * set after it is given, also when a later call writes a literal under the same name.
     * {@link #stringField} adds no name, even when an environment variable has the same name. The
     * set holds names only, never values, so a tool that reads the build model, such as an export to
     * another build system, can tell a secret from a literal.
     *
     * @return a read-only view of the names.
     */
    final Provider<Set<String>> getSecretFieldNames() {
        return secretFieldNames.map((Set<String> names) -> names)
    }

    /**
     * Adds a {@code String} constant to the generated {@code BuildConfig}.
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   buildConfig {
     *     stringField("BASE_URL", "https://api.example.com")
     *   }
     * }
     * </pre>
     *
     * @param name constant name written into {@code BuildConfig}. Conventionally upper snake case.
     * @param value constant value emitted as a Kotlin {@code String} literal.
     */
    final void stringField(String name, String value) {
        getStringFields().put(name, value)
    }

    /**
     * Adds a {@code Boolean} constant to the generated {@code BuildConfig}.
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   buildConfig {
     *     booleanField("ANALYTICS_ENABLED", true)
     *   }
     * }
     * </pre>
     *
     * @param name constant name written into {@code BuildConfig}. Conventionally upper snake case.
     * @param value constant value emitted as a Kotlin {@code Boolean} literal.
     */
    final void booleanField(String name, boolean value) {
        getBooleanFields().put(name, value)
    }

    /**
     * Adds an {@code Int} constant to the generated {@code BuildConfig}.
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   buildConfig {
     *     intField("CACHE_TTL_SECONDS", 300)
     *   }
     * }
     * </pre>
     *
     * @param name constant name written into {@code BuildConfig}. Conventionally upper snake case.
     * @param value constant value emitted as a Kotlin {@code Int} literal.
     */
    final void intField(String name, int value) {
        getIntFields().put(name, value)
    }

    /**
     * Adds a {@code String} constant whose value comes from {@code local.properties} or an
     * environment variable.
     *
     * <p>The lookup order is {@code local.properties} first (typically used during local development
     * and git-ignored), then environment variables (typically used on CI). The value is emitted as
     * a {@code String} constant under {@code name}. A missing value fails only the
     * {@code generateBuildConfig} task, so a build that does not generate {@code BuildConfig} runs
     * without the key.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   buildConfig {
     *     buildConfigField("TMDB_API_KEY")
     *   }
     * }
     * </pre>
     *
     * @param name both the {@code BuildConfig} constant name and the lookup key in
     *   {@code local.properties} or the environment. {@code generateBuildConfig} fails with an
     *   {@link IllegalStateException} if {@code name} is not present in {@code local.properties}
     *   and is not set as an environment variable.
     */
    final void buildConfigField(String name) {
        secretFieldNames.add(name)
        String localValue = loadLocalProperties().getProperty(name)
        if (localValue != null) {
            getStringFields().put(name, localValue)
            return
        }
        Provider<String> environmentValue = project.providers.environmentVariable(name)
        getStringFields().put(name, environmentValue.orElse(''))
        missingKeys.addAll(
            environmentValue.map((String value) -> Collections.<String>emptyList()).orElse(Collections.singletonList(name))
        )
    }

    private synchronized Properties loadLocalProperties() {
        if (localProperties == null) {
            Properties loaded = new Properties()
            File localPropertiesFile = new File(project.rootDir, 'local.properties')
            if (localPropertiesFile.exists()) {
                try (InputStream input = new FileInputStream(localPropertiesFile)) {
                    loaded.load(input)
                }
            }
            localProperties = loaded
        }
        return localProperties
    }
}
