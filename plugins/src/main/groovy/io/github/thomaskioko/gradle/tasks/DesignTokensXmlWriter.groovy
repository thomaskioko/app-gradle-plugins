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

import groovy.transform.PackageScope

/**
 * Writes the Android color resources of the design tokens: a light and a dark file.
 */
final class DesignTokensXmlWriter {

    @PackageScope
    static final String FILE_NAME = 'design_tokens.xml'

    private DesignTokensXmlWriter() {
    }

    /**
     * Turns the resource colors into the text of each resource file.
     *
     * @param tokens the checked values of the token file.
     * @return the text of each file, by path below the resource folder.
     */
    static Map<String, String> files(DesignTokens tokens) {
        if (tokens.light.isEmpty()) {
            return [:]
        }
        return [
            ("values/${FILE_NAME}".toString()): text(tokens.light),
            ("values-night/${FILE_NAME}".toString()): text(tokens.dark),
        ]
    }

    private static String text(Map<String, Long> colors) {
        List<String> lines = ['<?xml version="1.0" encoding="utf-8"?>', DesignTokensHeader.XML, '<resources>']
        colors.each { String name, Long color ->
            lines.add("    <color name=\"${name}\">${String.format('#%08X', color)}</color>".toString())
        }
        lines.add('</resources>')
        return lines.join('\n') + '\n'
    }
}
