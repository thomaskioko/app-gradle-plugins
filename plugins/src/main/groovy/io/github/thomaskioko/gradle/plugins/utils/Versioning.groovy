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
package io.github.thomaskioko.gradle.plugins.utils

import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.text.StringsKt

/**
 * Computes, raises and stores the version name and the build number of the {@code version.txt}
 * file.
 */
final class Versioning {

    private static final Pattern VERSION_REGEX = Pattern.compile('VERSION_NUMBER\\s*=\\s*(\\S+)')
    private static final Pattern BUILD_REGEX = Pattern.compile('BUILD_NUMBER\\s*=\\s*(\\S+)')

    private Versioning() {
    }

    /**
     * Computes the version code of a semantic version.
     *
     * @param versionName the semantic version in {@code major.minor.patch} format.
     * @return the version code of the version.
     * @throws IllegalArgumentException when the version is malformed, or when a part is out of
     *   range.
     */
    static int compute(String versionName) {
        int[] parts = parseSemver(versionName)
        int major = parts[0]
        int minor = parts[1]
        int patch = parts[2]
        if (major < 0 || major > 209) {
            throw new IllegalArgumentException("Major version must be 0-209, got: ${major}")
        }
        if (minor < 0 || minor > 99) {
            throw new IllegalArgumentException("Minor version must be 0-99, got: ${minor}")
        }
        if (patch < 0 || patch > 99) {
            throw new IllegalArgumentException("Patch version must be 0-99, got: ${patch}")
        }
        int result = (major * 10_000_000) + (minor * 100_000) + (patch * 1_000)
        if (result < 0) {
            throw new IllegalArgumentException("Version code overflow: ${versionName} produces ${result}")
        }
        return result
    }

    /**
     * Raises one part of a semantic version and resets the parts after it.
     *
     * @param versionName the semantic version in {@code major.minor.patch} format.
     * @param bumpType the part to raise: {@code major}, {@code minor} or {@code patch}.
     * @return the new semantic version.
     * @throws IllegalArgumentException when the version is malformed, when the bump type is
     *   unknown, or when the new version is out of range.
     */
    static String bump(String versionName, String bumpType) {
        int[] parts = parseSemver(versionName)
        int major = parts[0]
        int minor = parts[1]
        int patch = parts[2]
        int newMajor
        int newMinor
        int newPatch
        if ('major' == bumpType) {
            newMajor = major + 1
            newMinor = 0
            newPatch = 0
        } else if ('minor' == bumpType) {
            newMajor = major
            newMinor = minor + 1
            newPatch = 0
        } else if ('patch' == bumpType) {
            newMajor = major
            newMinor = minor
            newPatch = patch + 1
        } else {
            throw new IllegalArgumentException("bumpType must be major, minor, or patch, got: ${bumpType}")
        }
        String newVersion = "${newMajor}.${newMinor}.${newPatch}".toString()
        compute(newVersion)
        return newVersion
    }

    /**
     * Returns the next beta build number for a version.
     *
     * @param versionName the current semantic version, used to derive the base build number.
     * @param currentBuild the build number recorded in {@code version.txt}.
     * @return the next build number.
     * @throws IllegalArgumentException when {@code currentBuild} sits below the base for
     *   {@code versionName}, or when the next build would pass the 999 beta ceiling.
     */
    static int nextBeta(String versionName, int currentBuild) {
        int baseBuild = compute(versionName)
        if (currentBuild < baseBuild) {
            throw new IllegalArgumentException(
                "BUILD_NUMBER (${currentBuild}) is less than the base for version ${versionName} (${baseBuild}). " +
                    "Run 'bumpVersion -Ptype=patch' to reset, or fix version.txt manually.",
            )
        }
        int newBuild = currentBuild + 1
        if (newBuild > baseBuild + 999) {
            throw new IllegalArgumentException(
                "Beta number exceeded 999 for version ${versionName}. Bump patch/minor/major to continue.",
            )
        }
        return newBuild
    }

    /**
     * Reads {@code VERSION_NUMBER} from the content of the version file.
     *
     * @param content the content of the version file.
     * @param path the path of the version file, used in the error message.
     * @return the version name.
     * @throws IllegalStateException when the content has no {@code VERSION_NUMBER}.
     */
    static String parseVersion(String content, String path) {
        Matcher match = VERSION_REGEX.matcher(content)
        if (!match.find()) {
            throw new IllegalStateException("VERSION_NUMBER not found in ${path}")
        }
        return match.group(1)
    }

    /**
     * Reads {@code BUILD_NUMBER} from the content of the version file.
     *
     * @param content the content of the version file.
     * @param path the path of the version file, used in the error message.
     * @return the build number.
     * @throws IllegalStateException when the content has no {@code BUILD_NUMBER}, or when it is not
     *   an integer.
     */
    static int parseBuildNumber(String content, String path) {
        Matcher match = BUILD_REGEX.matcher(content)
        if (!match.find()) {
            throw new IllegalStateException("BUILD_NUMBER not found in ${path}")
        }
        Integer build = StringsKt.toIntOrNull(match.group(1))
        if (build == null) {
            throw new IllegalStateException("BUILD_NUMBER is not a valid integer in ${path}")
        }
        return build
    }

    /**
     * Writes the new version and build number into the version file, and keeps the rest of its
     * content.
     *
     * @param file the version file to write.
     * @param content the current content of the version file.
     * @param newVersion the version name to write.
     * @param newBuild the build number to write.
     * @throws IllegalArgumentException when the content has no {@code BUILD_NUMBER}.
     */
    static void writeVersionFile(File file, String content, String newVersion, int newBuild) {
        if (!BUILD_REGEX.matcher(content).find()) {
            throw new IllegalArgumentException("BUILD_NUMBER not found in ${file.path}")
        }
        String versionReplaced = VERSION_REGEX.matcher(content).replaceAll("VERSION_NUMBER = ${newVersion}".toString())
        String updated = BUILD_REGEX.matcher(versionReplaced).replaceAll("BUILD_NUMBER = ${newBuild}".toString())
        file.setText(updated, 'UTF-8')
    }

    private static int[] parseSemver(String versionName) {
        List<String> parts = StringsKt.split((CharSequence) versionName, new String[] { '.' }, false, 0)
        if (parts.size() != 3) {
            throw new IllegalArgumentException("Version must be in major.minor.patch format, got: ${versionName}")
        }
        int[] numbers = new int[3]
        for (int index = 0; index < 3; index++) {
            Integer number = StringsKt.toIntOrNull(parts.get(index))
            if (number == null) {
                throw new IllegalArgumentException("Version components must be integers, got: '${parts.get(index)}' in '${versionName}'")
            }
            numbers[index] = number
        }
        return numbers
    }
}
