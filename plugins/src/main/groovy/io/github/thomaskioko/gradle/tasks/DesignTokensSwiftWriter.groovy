/*
 * Copyright 2027 Thomas Kioko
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

/**
 * Writes the Swift values of the design tokens: one file for each group. Each file ends in
 * {@code .generated.swift}, because Swift refuses two files with one name in a target, and a target
 * can hold a hand written file with the name of a type.
 */
final class DesignTokensSwiftWriter {

    private DesignTokensSwiftWriter() {
    }

    /**
     * Turns the tokens into the text of each Swift file.
     *
     * @param tokens the checked values of the token file.
     * @return the text of each file, by file name.
     */
    static Map<String, String> files(DesignTokens tokens) {
        Map<String, String> files = [:]
        if (!tokens.themes.isEmpty()) {
            files.put(fileName('Themes'), themes(tokens.themes))
        }
        tokens.groups.each { String group, Map<String, Long> colors ->
            List<String> lines = ["enum ${group} {".toString()]
            colors.each { String name, Long color ->
                lines.add("    static let ${escaped(name)}: UInt32 = ${hex(color)}".toString())
            }
            lines.add('}')
            files.put(fileName(group), text(lines))
        }
        return files
    }

    private static String fileName(String type) {
        return "${type}.generated.swift".toString()
    }

    private static String themes(Map<String, Map<String, Long>> themes) {
        Set<String> names = themes.values().first().keySet()
        List<String> lines = ['struct ThemeColors {']
        names.each { String name -> lines.add("    let ${escaped(name)}: UInt32".toString()) }
        lines.addAll(['}', '', 'enum Themes {'])
        themes.each { String theme, Map<String, Long> colors ->
            lines.add("    static let ${escaped(theme)} = ThemeColors(".toString())
            lines.add(names.collect { String name -> "        ${label(name)}: ${hex(colors.get(name))}".toString() }.join(',\n'))
            lines.add('    )')
        }
        lines.add('}')
        return text(lines)
    }

    private static String text(List<String> lines) {
        return ([DesignTokensHeader.SLASHES, ''] + lines).join('\n') + '\n'
    }

    private static String escaped(String name) {
        return SwiftStringKeys.ESCAPED_NAMES.contains(name) ? "`${name}`".toString() : name
    }

    private static String label(String name) {
        return name in ['inout', 'let', 'var'] ? "`${name}`".toString() : name
    }

    private static String hex(long color) {
        return String.format('0x%04X_%04X', color >> 16, color & 0xFFFF)
    }
}
