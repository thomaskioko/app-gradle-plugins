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
import com.android.build.api.dsl.KotlinMultiplatformAndroidCompilationBuilder
import com.android.build.api.dsl.KotlinMultiplatformAndroidDeviceTest
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.dsl.TestExtension
import com.android.build.api.dsl.TestOptions
import kotlin.Unit
import kotlin.jvm.functions.Function1
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test

/**
 * Test setup for the Android plugins: unit test options and the device tests of a Kotlin
 * Multiplatform Android library.
 */
final class AndroidTestSetup {

    private AndroidTestSetup() {
    }

    /**
     * Applies the given configuration block to the active Android plugin's {@code testOptions}.
     *
     * <p>Routes to the right extension type based on which Android plugin is applied
     * ({@code com.android.application}, {@code com.android.library}, or {@code com.android.test}).
     * Modules without any Android plugin applied are no-ops.</p>
     *
     * @param project the project whose Android extension is configured.
     * @param action the block applied to the {@code testOptions} of the Android extension.
     */
    static void configureTestOptions(Project project, Action<TestOptions> action) {
        if (project.plugins.hasPlugin('com.android.application')) {
            action.execute(project.extensions.getByType(ApplicationExtension).testOptions)
        } else if (project.plugins.hasPlugin('com.android.library')) {
            action.execute(project.extensions.getByType(LibraryExtension).testOptions)
        } else if (project.plugins.hasPlugin('com.android.test')) {
            action.execute(project.extensions.getByType(TestExtension).testOptions)
        }
    }

    /**
     * Applies the given action to the active Android plugin's {@code testOptions}, as
     * {@link #configureTestOptions} does.
     *
     * @param project the project whose Android extension is configured.
     * @param action the action applied to the {@code testOptions} of the Android extension.
     */
    static void applyTestOptions(Project project, Action<TestOptions> action) {
        configureTestOptions(project, action)
    }

    /**
     * Includes Android resources in the unit tests and gives every unit test task the settings of
     * {@link TestSetup#setupTests}.
     *
     * @param project the project whose Android unit tests are configured.
     */
    static void configureUnitTests(Project project) {
        configureTestOptions(project, (TestOptions options) -> {
            options.unitTests.includeAndroidResources = true
            options.unitTests.all(new SetupTestsFunction())
        })
    }

    /**
     * Registers the device test compilation of a Kotlin Multiplatform Android library, and sets
     * {@code androidx.test.runner.AndroidJUnitRunner} as its instrumentation runner.
     *
     * @param target the Android library target of the Kotlin Multiplatform project.
     */
    static void withAndroidJUnitDeviceTests(KotlinMultiplatformAndroidLibraryTarget target) {
        target.withDeviceTestBuilder(new SetTestSourceSetTreeName()).configure(new SetAndroidJUnitRunner())
    }
}

/**
 * Passes a unit test task to {@link TestSetup#setupTests}, as the function type of the Android
 * Gradle plugin requires.
 */
final class SetupTestsFunction implements Function1<Test, Unit> {

    /**
     * Applies the test settings to the unit test task.
     *
     * @param test the unit test task to configure.
     * @return the Kotlin {@code Unit} value.
     */
    @Override
    Unit invoke(Test test) {
        TestSetup.setupTests(test)
        return Unit.INSTANCE
    }
}

/**
 * Sets the source set tree of the device test compilation to {@code test}.
 */
final class SetTestSourceSetTreeName implements Function1<KotlinMultiplatformAndroidCompilationBuilder, Unit> {

    /**
     * Sets the source set tree name.
     *
     * @param builder the builder of the device test compilation.
     * @return the Kotlin {@code Unit} value.
     */
    @Override
    Unit invoke(KotlinMultiplatformAndroidCompilationBuilder builder) {
        builder.sourceSetTreeName = 'test'
        return Unit.INSTANCE
    }
}

/**
 * Sets {@code androidx.test.runner.AndroidJUnitRunner} as the instrumentation runner of the device
 * tests.
 */
final class SetAndroidJUnitRunner implements Function1<KotlinMultiplatformAndroidDeviceTest, Unit> {

    /**
     * Sets the instrumentation runner.
     *
     * @param deviceTest the device test configuration.
     * @return the Kotlin {@code Unit} value.
     */
    @Override
    Unit invoke(KotlinMultiplatformAndroidDeviceTest deviceTest) {
        deviceTest.instrumentationRunner = 'androidx.test.runner.AndroidJUnitRunner'
        return Unit.INSTANCE
    }
}
