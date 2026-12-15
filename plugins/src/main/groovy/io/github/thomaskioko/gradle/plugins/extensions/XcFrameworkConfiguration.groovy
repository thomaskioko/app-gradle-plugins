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

import org.gradle.api.HasImplicitReceiver
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

/**
 * Configures the framework that {@link BaseExtension#addIosTargetsWithXcFramework} registers for
 * one iOS target.
 *
 * <p>The Kotlin build script DSL passes the {@link KotlinNativeTarget} as {@code this}, so the block
 * can call the members of the target directly. The {@link Framework} is the only parameter.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   addIosTargetsWithXcFramework("Shared") { framework ->
 *     framework.export(project(":api"))
 *   }
 * }
 * </pre>
 */
@HasImplicitReceiver
@FunctionalInterface
interface XcFrameworkConfiguration {

    /**
     * Configures the framework of one iOS target.
     *
     * @param target the iOS target that owns the framework.
     * @param framework the framework that is bundled into the XCFramework.
     */
    void execute(KotlinNativeTarget target, Framework framework)
}
