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

import io.github.thomaskioko.gradle.plugins.utils.DependencyExtensionsKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Project

/**
 * Wires the feature flag codegen tier into a consumer module.
 */
final class FeatureFlagCodegenSetup {

    private FeatureFlagCodegenSetup() {
    }

    /**
     * Wires the feature flag codegen tier into a consumer module.
     *
     * <p>Resolves {@code codegen-featureflag-annotations} and {@code codegen-featureflag-processor}
     * from the consumer's version catalog, registers the processor against the {@code commonMain}
     * metadata run and every per-target run, and adds the annotation jar to
     * {@code commonMainImplementation}. Applies Metro first when absent, since the generated
     * bindings reference {@code @Provides}, {@code @ContributesTo}, and {@code @SingleIn} from
     * {@code dev.zacsweers.metro}.</p>
     *
     * <p>Unlike {@link CodegenSetup#setupCodegen}, which keeps the navigation processor on
     * {@code commonMain} only, this tier uses {@code addKspDependencyForAllTargets} so an anchor
     * placed in a platform source set ({@code iosMain}, {@code androidMain}) is generated into that
     * platform's compilation. The processor's source-set guard keeps each anchor generated exactly
     * once, so attaching to every run does not redeclare the {@code commonMain} anchors. The
     * all-targets call rewrites the {@code metadata} target to {@code kspCommonMainMetadata}, so it
     * replaces rather than supplements the {@code commonMain} wiring.</p>
     *
     * @param project the consumer project that receives the feature flag codegen.
     */
    static void setupFeatureFlagCodegen(Project project) {
        if (!project.plugins.hasPlugin('dev.zacsweers.metro')) {
            MetroSetup.setupMetro(project)
        }

        KspSetup.setupKsp(project)
        DependencyExtensionsKt.addImplementationDependency(project, VersionCatalogKt.getDependency(project, 'codegen-featureflag-annotations'))
        DependencyExtensionsKt.addKspDependencyForAllTargets(project, VersionCatalogKt.getDependency(project, 'codegen-featureflag-processor'))
    }
}
