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
 * Writes the Swift values of the design tokens: one file for each group, and one for each struct.
 * Each file ends in {@code .generated.swift}, because Swift refuses two files with one name in a target, and a target
 * can hold a hand written file with the name of a type.
 */
final class DesignTokensSwiftWriter {

    private static final String THEME_STRUCT = 'ThemeColors'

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
        tokens.groups.each { String group, Map<String, Object> values ->
            List<String> lines = ["enum ${group} {".toString()]
            values.each { String name, Object value -> lines.add("    static let ${escaped(name)}${declaration(value)}".toString()) }
            lines.add('}')
            files.put(fileName(group), text(lines))
        }
        tokens.classes().each { String name, TokenObject value -> files.put(fileName(name), text(struct(name, value.parts))) }
        return files
    }

    private static String fileName(String type) {
        return "${type}.generated.swift".toString()
    }

    private static String themes(Map<String, Map<String, Long>> themes) {
        Set<String> names = themes.values().first().keySet()
        List<Map<String, Object>> ordered = themes.values().collect { Map<String, Long> colors ->
            Map<String, Object> parts = [:]
            names.each { String name -> parts.put(name, colors.get(name)) }
            return (Map<String, Object>) parts
        }
        List<String> lines = struct(THEME_STRUCT, ordered.first())
        lines.addAll(['', 'enum Themes {'])
        themes.keySet().eachWithIndex { String theme, int index ->
            lines.add("    static let ${escaped(theme)} = ${instance(new TokenObject(THEME_STRUCT, ordered.get(index)), '    ')}".toString())
        }
        lines.add('}')
        return text(lines)
    }

    private static List<String> struct(String name, Map<String, Object> parts) {
        List<String> lines = ["struct ${name} {".toString()]
        parts.each { String part, Object value -> lines.add("    let ${escaped(part)}: ${type(value)}".toString()) }
        lines.add('}')
        return lines
    }

    private static String declaration(Object value) {
        if (value instanceof TokenObject) {
            return " = ${instance((TokenObject) value, '    ')}".toString()
        }
        if (value instanceof List) {
            List<TokenObject> items = (List<TokenObject>) value
            String lines = items.collect { TokenObject item -> "        ${instance(item, '        ')},\n".toString() }.join('')
            return ": [${items.first().className}] = [\n${lines}    ]".toString()
        }
        return ": ${type(value)} = ${literal(value)}".toString()
    }

    private static String instance(TokenObject value, String indent) {
        String arguments = value.parts
            .collect { String name, Object part -> "${indent}    ${label(name)}: ${literal(part)}".toString() }
            .join(',\n')
        return "${value.className}(\n${arguments}\n${indent})".toString()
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

    private static String type(Object value) {
        if (value instanceof Long) {
            return 'UInt32'
        }
        return value instanceof Integer ? 'Int' : 'Double'
    }

    private static String literal(Object value) {
        if (value instanceof Long) {
            long color = (Long) value
            return String.format('0x%04X_%04X', color >> 16, color & 0xFFFF)
        }
        return value instanceof BigDecimal ? ((BigDecimal) value).toPlainString() : value.toString()
    }
}
