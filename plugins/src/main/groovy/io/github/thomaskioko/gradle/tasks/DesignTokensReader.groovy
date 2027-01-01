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

import groovy.json.JsonSlurper
import groovy.transform.PackageScope
import java.util.regex.Pattern
import javax.lang.model.SourceVersion
import org.gradle.api.GradleException

/**
 * The checked values of a token file. Each color is a number with alpha first, {@code 0xAARRGGBB}.
 */
final class DesignTokens {

    /** The colors of each theme, by theme name and color name. Every theme has the same color names. */
    final Map<String, Map<String, Long>> themes = [:]

    /** The colors of each other group, by the type name of the group and color name. */
    final Map<String, Map<String, Long>> groups = [:]

    /** The light Android color resources, by resource name. */
    final Map<String, Long> light = [:]

    /** The dark Android color resources, by resource name. */
    final Map<String, Long> dark = [:]
}

/**
 * Turns the text of a token file into {@link DesignTokens}. Each failure names the token.
 */
final class DesignTokensReader {

    private static final Pattern COLOR = Pattern.compile('#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})')
    private static final Pattern NAME = Pattern.compile('\\p{L}[\\p{L}\\p{N}]*')
    private static final Pattern RESOURCE_NAME = Pattern.compile('[A-Za-z][A-Za-z0-9_]*')

    private DesignTokensReader() {
    }

    /**
     * Reads the groups, tokens and references of a token file, and checks them.
     *
     * @param json the text of the token file.
     * @return the checked values.
     * @throws GradleException when the file breaks a rule of the token file.
     */
    static DesignTokens read(String json) {
        Map<String, Token> tokens = [:]
        Map<String, Object> root = (Map<String, Object>) new JsonSlurper().parseText(json)
        collect(root, [], null, tokens)

        DesignTokens result = new DesignTokens()
        Map<String, Map<String, String>> names = [:]
        Map<String, String> fileNames = [:]
        tokens.each { String key, Token token ->
            long color = resolve(key, tokens, [])
            List<String> path = token.path
            if (path[0] == 'theme') {
                if (path.size() < 3) {
                    throw new GradleException("${key} is not inside a theme".toString())
                }
                String themeToken = "theme.${path[1]}".toString()
                String theme = name([path[1]], themeToken)
                claim(names, 'theme', theme, themeToken)
                String colorName = name(path.drop(2), key)
                claim(names, themeToken, colorName, key)
                result.themes.computeIfAbsent(theme, { String ignored -> new LinkedHashMap<String, Long>() }).put(colorName, color)
            } else if (path[0] == 'resource') {
                if (path.size() != 3 || !(path[2] == 'light' || path[2] == 'dark')) {
                    throw new GradleException("${key} is not the light or dark value of a resource".toString())
                }
                if (!RESOURCE_NAME.matcher(path[1]).matches() || SourceVersion.isKeyword(path[1])) {
                    throw new GradleException("resource.${path[1]} gives no Android resource name".toString())
                }
                (path[2] == 'light' ? result.light : result.dark).put(path[1], color)
            } else {
                if (path.size() < 2) {
                    throw new GradleException("${key} is not inside a group".toString())
                }
                String group = name([path[0]], path[0]).capitalize() + 'Tokens'
                claim(names, '', group, path[0])
                String sameFile = fileNames.putIfAbsent(group.toLowerCase(Locale.ROOT), path[0])
                if (sameFile != null && sameFile != path[0]) {
                    throw new GradleException("${sameFile} and ${path[0]} give file names that differ only in case".toString())
                }
                String colorName = name(path.drop(1), key)
                claim(names, path[0], colorName, key)
                claim(names, path[0], constantName(colorName), key)
                result.groups.computeIfAbsent(group, { String ignored -> new LinkedHashMap<String, Long>() }).put(colorName, color)
            }
        }
        declared(root, 'theme').each { String theme ->
            String themeToken = "theme.${theme}".toString()
            claim(names, 'theme', name([theme], themeToken), themeToken)
            names.computeIfAbsent(themeToken, { String ignored -> new LinkedHashMap<String, String>() })
        }
        checkSameColorsInEachTheme(names)
        checkBothValuesOfEachResource(declared(root, 'resource'), result)
        return result
    }

    @PackageScope
    static String constantName(String name) {
        return name.replaceAll('(?<=[\\p{Ll}\\p{N}])(?=\\p{Lu})', '_').toUpperCase(Locale.ROOT)
    }

    private static void collect(Map<String, Object> node, List<String> path, Object type, Map<String, Token> tokens) {
        Object ownType = node.containsKey('$type') ? node.get('$type') : type
        if (node.containsKey('$value')) {
            tokens.put(path.join('.'), new Token(path, ownType, node.get('$value')))
            return
        }
        node.each { String name, Object child ->
            if (!name.startsWith('$')) {
                if (name.contains('.')) {
                    throw new GradleException("${(path + name).join('.')} has a name with a dot, ${name}".toString())
                }
                if (!(child instanceof Map)) {
                    throw new GradleException("${(path + name).join('.')} is not a token or a group".toString())
                }
                collect((Map<String, Object>) child, path + name, ownType, tokens)
            }
        }
    }

    private static List<String> declared(Map<String, Object> root, String group) {
        Map<String, Object> children = (Map<String, Object>) root.getOrDefault(group, [:])
        return children.keySet().findAll { String name -> !name.startsWith('$') }.toList()
    }

    private static long resolve(String key, Map<String, Token> tokens, List<String> chain) {
        Token token = tokens.get(key)
        if (token.type != null && token.type != 'color') {
            throw new GradleException("${key} has the unknown type ${token.type}".toString())
        }
        String value = String.valueOf(token.value)
        if (value.startsWith('{') && value.endsWith('}')) {
            String target = value.substring(1, value.length() - 1)
            if (!tokens.containsKey(target)) {
                throw new GradleException("${key} refers to ${value}, which is no token".toString())
            }
            List<String> visited = chain + key
            if (visited.contains(target)) {
                List<String> circle = visited.drop(visited.indexOf(target)) + target
                throw new GradleException("${target} is in a circle of references: ${circle.join(', ')}".toString())
            }
            return resolve(target, tokens, visited)
        }
        if (token.type == null) {
            throw new GradleException("${key} has no type".toString())
        }
        if (!COLOR.matcher(value).matches()) {
            throw new GradleException("${key} has the value ${value}, which is not a color. Write #RRGGBB or #RRGGBBAA".toString())
        }
        String hex = value.substring(1)
        String argb = hex.length() == 6 ? 'FF' + hex : hex.substring(6) + hex.substring(0, 6)
        return Long.parseLong(argb, 16)
    }

    private static String name(List<String> segments, String token) {
        List<String> words = segments.join(' ').split('[^\\p{L}\\p{N}]+').findAll { String word -> !word.isEmpty() }
        String name = words.withIndex().collect { String word, int index ->
            index == 0 ? word.uncapitalize() : word.capitalize()
        }.join('')
        if (!NAME.matcher(name).matches()) {
            throw new GradleException("${token} gives no Kotlin or Swift name".toString())
        }
        return name
    }

    private static void claim(Map<String, Map<String, String>> names, String scope, String name, String token) {
        String first = names.computeIfAbsent(scope, { String ignored -> new LinkedHashMap<String, String>() }).putIfAbsent(name, token)
        if (first != null && first != token) {
            throw new GradleException("${first} and ${token} give the same name ${name}".toString())
        }
    }

    private static void checkSameColorsInEachTheme(Map<String, Map<String, String>> names) {
        Collection<String> themes = names.getOrDefault('theme', [:]).values()
        if (!themes.isEmpty() && themes.every { String theme -> names.get(theme).isEmpty() }) {
            throw new GradleException("${themes.first()} has no color".toString())
        }
        themes.each { String theme ->
            themes.each { String other ->
                names.get(other).each { String colorName, String token ->
                    if (!names.get(theme).containsKey(colorName)) {
                        String missing = theme + token.substring(other.length())
                        throw new GradleException("${missing} is missing, and ${token} exists".toString())
                    }
                }
            }
        }
    }

    private static void checkBothValuesOfEachResource(List<String> resources, DesignTokens tokens) {
        resources.each { String resource ->
            if (!tokens.light.containsKey(resource)) {
                throw new GradleException("resource.${resource} has no light value".toString())
            }
            if (!tokens.dark.containsKey(resource)) {
                throw new GradleException("resource.${resource} has no dark value".toString())
            }
        }
    }

    private static final class Token {

        final List<String> path
        final Object type
        final Object value

        Token(List<String> path, Object type, Object value) {
            this.path = path
            this.type = type
            this.value = value
        }
    }
}
