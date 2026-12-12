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
package io.github.thomaskioko.gradle.plugins.setup

import com.android.build.api.dsl.ApplicationExtension
import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware

/**
 * Firebase Crashlytics setup for Android applications.
 */
final class FirebaseSetup {

    private FirebaseSetup() {
    }

    /**
     * Applies the Google services and Crashlytics plugins and turns on the upload of the mapping
     * file for the release build type. Does nothing when the project has no
     * {@code google-services.json} file, in the module folder or in {@code src/debug} or
     * {@code src/release}.
     *
     * @param project the Android application project.
     */
    static void setupFirebase(Project project) {
        boolean hasGoogleServicesConfig =
            project.file('google-services.json').exists() ||
                project.file('src/debug/google-services.json').exists() ||
                project.file('src/release/google-services.json').exists()

        if (!hasGoogleServicesConfig) return

        project.plugins.apply('com.google.gms.google-services')
        project.plugins.apply('com.google.firebase.crashlytics')

        ApplicationExtension android = project.extensions.getByType(ApplicationExtension)
        ExtensionAware release = (ExtensionAware) android.buildTypes.getByName('release')
        release.extensions.configure(CrashlyticsExtension, (CrashlyticsExtension crashlytics) -> {
            crashlytics.mappingFileUploadEnabled = true
        })
    }
}
