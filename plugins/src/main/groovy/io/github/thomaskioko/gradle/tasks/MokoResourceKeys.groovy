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
package io.github.thomaskioko.gradle.tasks

import java.util.Arrays
import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.Pair

/**
 * Reads the string and plural keys that the {@code MR} sources of Moko Resources declare. Moko writes
 * the accessors with KotlinPoet, which puts a Kotlin keyword such as {@code in} or {@code object}
 * in backticks, and puts some other names in backticks too, such as a name that starts with a digit.
 * The reader accepts any backticked name and returns it bare. A name that is not in backticks can
 * hold any Unicode letter, mark or digit and an underscore. KotlinPoet also wraps a long
 * declaration after the colon, so the reader accepts any whitespace around the colon. Keys are
 * sorted by code point.
 */
final class MokoResourceKeys {

    /**
     * Orders strings by Unicode code point, not by UTF-16 unit, so a character above U+FFFF sorts
     * after every character of the basic plane.
     */
    static final Comparator<String> CODE_POINT_ORDER = (String first, String second) ->
        Arrays.compare(first.codePoints().toArray(), second.codePoints().toArray())

    private MokoResourceKeys() {
    }

    /**
     * Reads the string keys and the plural keys that the {@code MR} sources declare.
     *
     * @param sources the {@code MR} source files.
     * @return the sorted string keys, then the sorted plural keys.
     */
    static Pair<List<String>, List<String>> read(List<File> sources) {
        List<String> contents = sources.collect { File source -> source.getText('UTF-8') }
        new Pair<List<String>, List<String>>(
            keysOf(contents, 'strings', 'StringResource'),
            keysOf(contents, 'plurals', 'PluralsResource'),
        )
    }

    private static List<String> keysOf(List<String> contents, String accessor, String resourceType) {
        Pattern declaration = Pattern.compile("\\bval MR\\.${accessor}\\.(?:`([^`]+)`|([\\p{L}\\p{M}\\p{N}_]+))\\s*:\\s*${resourceType}\\b".toString())
        List<String> keys = []
        contents.each { String content ->
            Matcher matcher = declaration.matcher(content)
            while (matcher.find()) {
                keys.add(matcher.group(1) ?: matcher.group(2))
            }
        }
        keys.toSorted(CODE_POINT_ORDER)
    }
}
