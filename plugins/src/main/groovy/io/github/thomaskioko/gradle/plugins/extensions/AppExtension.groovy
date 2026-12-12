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

import com.android.build.api.dsl.ApplicationBuildType
import com.android.build.api.dsl.ApplicationExtension
import io.github.thomaskioko.gradle.plugins.setup.FirebaseSetupKt
import org.gradle.api.Action
import org.gradle.api.Project

/**
 * Configures Android application options on a module that has applied the {@code app} plugin.
 *
 * <p>Reachable through {@code scaffold { android { ... } }} once the {@code app} convention plugin
 * has registered an Android application target. Options exposed here apply to the application
 * module only. Library modules use {@link AndroidExtension} instead.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   android {
 *     applicationId("com.example.app")
 *     applicationIdSuffix("debug", ".debug")
 *     minify(file("proguard-rules.pro"))
 *   }
 * }
 * </pre>
 */
abstract class AppExtension {

    private final Project project

    /**
     * Creates the extension for one project. Gradle calls this constructor and passes the project
     * the extension is attached to.
     *
     * @param project the Gradle project this extension is attached to.
     */
    AppExtension(Project project) {
        this.project = project
    }

    /**
     * Sets {@code defaultConfig.applicationId} on the Android application target.
     *
     * <p>The application ID is the unique identifier the OS uses for the installed app and the key
     * Google Play uses to identify a release. It does not have to match the Kotlin package name.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     applicationId("com.example.app")
     *   }
     * }
     * </pre>
     *
     * @param applicationId the application ID to write to {@code defaultConfig.applicationId}.
     */
    final void applicationId(String applicationId) {
        Objects.requireNonNull(applicationId, 'applicationId')
        project.extensions.configure(ApplicationExtension, (ApplicationExtension application) -> {
            application.defaultConfig.applicationId = applicationId
        })
    }

    /**
     * Sets {@code applicationIdSuffix} on the named build type.
     *
     * <p>Use this to install debug and release builds side by side on a single device. A common
     * pattern is {@code applicationIdSuffix("debug", ".debug")}, which produces
     * {@code com.example.app.debug} for debug builds and leaves the release ID untouched.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     applicationIdSuffix("debug", ".debug")
     *   }
     * }
     * </pre>
     *
     * @param buildType build type name registered on the Android application target (typically
     *   {@code debug} or {@code release}).
     * @param suffix string appended to the application ID for builds of {@code buildType}. Include
     *   the leading dot when one is desired in the resulting ID.
     */
    final void applicationIdSuffix(String buildType, String suffix) {
        Objects.requireNonNull(buildType, 'buildType')
        Objects.requireNonNull(suffix, 'suffix')
        project.extensions.configure(ApplicationExtension, (ApplicationExtension application) -> {
            application.buildTypes.getByName(buildType).applicationIdSuffix = suffix
        })
    }

    /**
     * Turns on R8 minification for the {@code release} build type and adds ProGuard or R8
     * configuration files.
     *
     * <p>Sets {@code isMinifyEnabled = true} and appends each entry in {@code files} to the build
     * type's {@code proguardFiles}. Use this to ship a minified release artifact.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     minify(
     *       file("proguard-rules.pro"),
     *       file("proguard-rules-app.pro"),
     *     )
     *   }
     * }
     * </pre>
     *
     * @param files ProGuard or R8 configuration files appended to the release build type's
     *   {@code proguardFiles} list.
     */
    final void minify(File... files) {
        Action<ApplicationBuildType> configureRelease = (ApplicationBuildType releaseBuildType) -> {
            releaseBuildType.minifyEnabled = true
            releaseBuildType.proguardFiles.addAll(Arrays.asList(files))
        }
        project.extensions.configure(ApplicationExtension, (ApplicationExtension application) -> {
            application.buildTypes.getByName('release', configureRelease)
        })
    }

    /**
     * Wires Firebase into the application module when a {@code google-services.json} is present.
     *
     * <p>Applies the Google Services and Firebase Crashlytics Gradle plugins, then turns on mapping
     * file upload for the {@code release} build type so deobfuscated crash reports reach the
     * Firebase console. Wiring is skipped when no {@code google-services.json} exists at the module
     * root or under {@code src/debug} or {@code src/release}, so contributor checkouts without
     * Firebase credentials still build.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   app {
     *     applicationId("com.example.app")
     *     useFirebase()
     *   }
     * }
     * </pre>
     */
    final void useFirebase() {
        FirebaseSetupKt.setupFirebase(project)
    }
}
