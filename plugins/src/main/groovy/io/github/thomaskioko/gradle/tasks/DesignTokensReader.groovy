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

import groovy.json.JsonException
import groovy.json.JsonLexer
import groovy.json.JsonSlurper
import groovy.json.JsonSlurperClassic
import groovy.json.JsonToken
import groovy.json.JsonTokenType
import groovy.transform.PackageScope
import java.util.regex.Matcher
import java.util.regex.Pattern
import javax.lang.model.SourceVersion
import org.gradle.api.GradleException

/**
 * The checked values of a token file. Each color is a {@code Long} with alpha first,
 * {@code 0xAARRGGBB}. Each dimension and number is a {@code BigDecimal}, and each duration is an
 * {@code Integer} of milliseconds. Each typography and shadow value is a {@link TokenObject}, and
 * each gradient is a list of them.
 */
final class DesignTokens {

    /** The colors of each theme, by theme name and color name. Every theme has the same color names. */
    final Map<String, Map<String, Long>> themes = [:]

    /** The values of each other group, by the type name of the group and token name. */
    final Map<String, Map<String, Object>> groups = [:]

    /** The light Android color resources, by resource name. */
    final Map<String, Long> light = [:]

    /** The dark Android color resources, by resource name. */
    final Map<String, Long> dark = [:]

    /**
     * Finds the classes that the groups use.
     *
     * @return one value of each class, by class name.
     */
    Map<String, TokenObject> classes() {
        Map<String, TokenObject> classes = [:]
        groups.values().each { Map<String, Object> values ->
            values.values().each { Object value ->
                (value instanceof List ? (List<Object>) value : [value]).each { Object item ->
                    if (item instanceof TokenObject) {
                        classes.putIfAbsent(((TokenObject) item).className, (TokenObject) item)
                    }
                }
            }
        }
        return classes
    }

    /**
     * Tells a value that becomes a constant from one that becomes an instance of a class.
     *
     * @param value the value of a token.
     * @return true for a color, a dimension, a number and a duration.
     */
    @PackageScope
    static boolean isConstant(Object value) {
        return !(value instanceof TokenObject || value instanceof List)
    }
}

/**
 * A value with named parts, which the writers turn into an instance of a class.
 */
final class TokenObject {

    /** The name of the class in Kotlin and Swift. */
    final String className

    /** The value of each part, by part name, in the order of the class. */
    final Map<String, Object> parts

    /**
     * Creates a value of a class.
     *
     * @param className the name of the class.
     * @param parts the value of each part, by part name.
     */
    TokenObject(String className, Map<String, Object> parts) {
        this.className = className
        this.parts = parts
    }
}

/**
 * Turns the text of a token file into {@link DesignTokens}. A failure names the token or the group,
 * or {@code tokens.json} when the file as a whole is wrong.
 */
final class DesignTokensReader {

    private static final List<String> TYPES = ['color', 'dimension', 'number', 'duration', 'typography', 'shadow', 'gradient']
    private static final Pattern COLOR = Pattern.compile('#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})')
    private static final Pattern LEADING_CAPITALS = Pattern.compile('^(?:\\p{Lu}+(?!\\p{Ll})|\\p{Lu})')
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
        Map<String, Object> root = parse(json)
        List<String> emptyGroups = []
        collect(root, [], null, tokens, emptyGroups)

        DesignTokens result = new DesignTokens()
        Map<String, Map<String, String>> names = [:]
        Map<String, String> fileNames = [:]
        tokens.each { String key, Token token ->
            Value value = resolve(token, tokens, [])
            List<String> path = token.path
            if ((path[0] == 'theme' || path[0] == 'resource') && value.type != 'color') {
                throw new GradleException("${key} has the type ${value.type}, and theme and resource hold only colors".toString())
            }
            if (path[0] == 'theme') {
                if (path.size() < 3) {
                    throw new GradleException("${key} is not inside a theme".toString())
                }
                String themeToken = "theme.${path[1]}".toString()
                String theme = name([path[1]], themeToken)
                claim(names, 'theme', theme, themeToken)
                String colorName = name(path.drop(2), key)
                claim(names, themeToken, colorName, key)
                result.themes.computeIfAbsent(theme, { String ignored -> new LinkedHashMap<String, Long>() }).put(colorName, (Long) value.value)
            } else if (path[0] == 'resource') {
                if (path.size() != 3 || !(path[2] == 'light' || path[2] == 'dark')) {
                    throw new GradleException("${key} is not the light or dark value of a resource".toString())
                }
                if (!RESOURCE_NAME.matcher(path[1]).matches() || SourceVersion.isKeyword(path[1])) {
                    throw new GradleException("resource.${path[1]} gives no Android resource name".toString())
                }
                (path[2] == 'light' ? result.light : result.dark).put(path[1], (Long) value.value)
            } else {
                if (path.size() < 2) {
                    throw new GradleException("${key} is not inside a group".toString())
                }
                String group = name([path[0]], path[0], false) + 'Tokens'
                claim(names, '', group, path[0])
                String sameFile = fileNames.putIfAbsent(group.toLowerCase(Locale.ROOT), path[0])
                if (sameFile != null && sameFile != path[0]) {
                    throw new GradleException("${sameFile} and ${path[0]} give file names that differ only in case".toString())
                }
                String valueName = name(path.drop(1), key)
                claim(names, path[0], valueName, key)
                if (DesignTokens.isConstant(value.value)) {
                    claim(names, path[0], constantName(valueName), key)
                }
                result.groups.computeIfAbsent(group, { String ignored -> new LinkedHashMap<String, Object>() }).put(valueName, value.value)
            }
        }
        declared(root, 'theme').each { String theme ->
            String themeToken = "theme.${theme}".toString()
            claim(names, 'theme', name([theme], themeToken), themeToken)
            names.computeIfAbsent(themeToken, { String ignored -> new LinkedHashMap<String, String>() })
        }
        checkSameColorsInEachTheme(names)
        checkBothValuesOfEachResource(declared(root, 'resource'), result)
        if (!emptyGroups.isEmpty()) {
            throw new GradleException("${emptyGroups.first()} has no token".toString())
        }
        return result
    }

    @PackageScope
    static String constantName(String name) {
        return name.replaceAll('(?<=[\\p{Ll}\\p{N}])(?=\\p{Lu})', '_').toUpperCase(Locale.ROOT)
    }

    private static Map<String, Object> parse(String json) {
        Object exact
        Object ordered
        boolean textAfterRoot
        try {
            exact = new JsonSlurperClassic().parseText(json)
            ordered = new JsonSlurper().parseText(json)
            textAfterRoot = hasTextAfterRoot(json)
        } catch (JsonException | IllegalArgumentException exception) {
            throw new GradleException('tokens.json is not valid JSON', exception)
        }
        if (!(ordered instanceof Map)) {
            throw new GradleException('tokens.json is not a JSON object')
        }
        if (textAfterRoot) {
            throw new GradleException('tokens.json has text after its first object')
        }
        return (Map<String, Object>) inFileOrder(ordered, exact)
    }

    private static boolean hasTextAfterRoot(String json) {
        JsonLexer lexer = new JsonLexer(new StringReader(json))
        int depth = 0
        for (JsonToken token = lexer.nextToken(); token != null; token = lexer.nextToken()) {
            if (token.type == JsonTokenType.OPEN_CURLY || token.type == JsonTokenType.OPEN_BRACKET) {
                depth++
            } else if (token.type == JsonTokenType.CLOSE_CURLY || token.type == JsonTokenType.CLOSE_BRACKET) {
                depth--
            }
            if (depth == 0) {
                return lexer.nextToken() != null
            }
        }
        return false
    }

    private static Object inFileOrder(Object ordered, Object exact) {
        if (ordered instanceof Map) {
            Map<String, Object> result = [:]
            ((Map<String, Object>) ordered).each { String key, Object value ->
                result.put(key, inFileOrder(value, ((Map<String, Object>) exact).get(key)))
            }
            return result
        }
        if (ordered instanceof List) {
            return ((List<Object>) ordered).withIndex().collect { Object value, int index ->
                inFileOrder(value, ((List<Object>) exact).get(index))
            }
        }
        return exact
    }

    private static void collect(Map<String, Object> node, List<String> path, Object type, Map<String, Token> tokens, List<String> emptyGroups) {
        Object ownType = node.containsKey('$type') ? node.get('$type') : type
        if (node.containsKey('$value')) {
            tokens.put(path.join('.'), new Token(path, ownType, node.get('$value')))
            return
        }
        int tokensBefore = tokens.size()
        node.each { String name, Object child ->
            if (!name.startsWith('$')) {
                if (name.contains('.')) {
                    throw new GradleException("${(path + name).join('.')} has a name with a dot, ${name}".toString())
                }
                if (!(child instanceof Map)) {
                    throw new GradleException("${(path + name).join('.')} is not a token or a group".toString())
                }
                collect((Map<String, Object>) child, path + name, ownType, tokens, emptyGroups)
            }
        }
        if (!path.isEmpty() && tokens.size() == tokensBefore) {
            emptyGroups.add(path.join('.'))
        }
    }

    private static List<String> declared(Map<String, Object> root, String group) {
        Map<String, Object> children = (Map<String, Object>) root.getOrDefault(group, [:])
        return children.keySet().findAll { String name -> !name.startsWith('$') }.toList()
    }

    private static Value resolve(Token token, Map<String, Token> tokens, List<String> chain) {
        String key = token.path.join('.')
        if (token.type != null && !TYPES.contains(token.type)) {
            throw new GradleException("${key} has the unknown type ${token.type}".toString())
        }
        String text = token.value instanceof String ? (String) token.value : ''
        if (text.startsWith('{') && text.endsWith('}')) {
            String target = text.substring(1, text.length() - 1)
            if (!tokens.containsKey(target)) {
                throw new GradleException("${key} refers to ${text}, which is no token".toString())
            }
            List<String> visited = chain + key
            if (visited.contains(target)) {
                List<String> circle = visited.drop(visited.indexOf(target)) + target
                throw new GradleException("${target} is in a circle of references: ${circle.join(', ')}".toString())
            }
            Value resolved = resolve(tokens.get(target), tokens, visited)
            if (token.type != null && token.type != resolved.type) {
                throw new GradleException("${key} has the type ${token.type}, and ${text} has the type ${resolved.type}".toString())
            }
            return resolved
        }
        if (token.type == null) {
            throw new GradleException("${key} has no type".toString())
        }
        String type = (String) token.type
        return new Value(type, convert(token, type, tokens, chain))
    }

    private static Object convert(Token token, String type, Map<String, Token> tokens, List<String> chain) {
        String key = token.path.join('.')
        Object value = token.value
        switch (type) {
            case 'color':
                return color(key, value)
            case 'duration':
                return wholeNumber(key, value, 0, Integer.MAX_VALUE, 'a duration. Write whole milliseconds, 0 or more')
            case 'typography':
                return typography(key, value)
            case 'shadow':
                return shadow(token, tokens, chain)
            case 'gradient':
                return gradient(key, value)
            default:
                return number(key, value)
        }
    }

    private static TokenObject typography(String key, Object value) {
        Map<String, Object> parts = parts(key, value, 'typography', ['fontSize', 'lineHeight', 'letterSpacing', 'fontWeight'])
        return new TokenObject('TypographyToken', [
            fontSize     : number("${key}.fontSize", parts.fontSize),
            lineHeight   : number("${key}.lineHeight", parts.lineHeight),
            letterSpacing: number("${key}.letterSpacing", parts.letterSpacing),
            fontWeight   : wholeNumber("${key}.fontWeight", parts.fontWeight, 1, 1000, 'a font weight. Write a whole number from 1 to 1000'),
        ] as Map<String, Object>)
    }

    private static TokenObject shadow(Token token, Map<String, Token> tokens, List<String> chain) {
        String key = token.path.join('.')
        Map<String, Object> parts = parts(key, token.value, 'shadow', ['color', 'radius', 'x', 'y'])
        Token color = new Token(token.path + 'color', 'color', parts.color)
        return new TokenObject('ShadowToken', [
            color : resolve(color, tokens, chain + key).value,
            radius: number("${key}.radius", parts.radius, BigDecimal.ZERO, null, 'a radius. Write a number of 0 or more'),
            x     : number("${key}.x", parts.x),
            y     : number("${key}.y", parts.y),
        ] as Map<String, Object>)
    }

    private static List<TokenObject> gradient(String key, Object value) {
        if (!(value instanceof List) || ((List<Object>) value).size() < 2) {
            throw wrongValue(key, value, 'a gradient. Write a list of two or more stops')
        }
        BigDecimal above = BigDecimal.ZERO
        return ((List<Object>) value).withIndex().collect { Object stop, int index ->
            String stopKey = "${key}[${index}]"
            Map<String, Object> parts = parts(stopKey, stop, 'gradient stop', ['position', 'opacity'])
            BigDecimal position = fraction("${stopKey}.position", parts.position)
            if (position < above) {
                throw new GradleException("${stopKey}.position is ${position}, which is before the stop above it".toString())
            }
            above = position
            new TokenObject('GradientStop', [position: position, opacity: fraction("${stopKey}.opacity", parts.opacity)] as Map<String, Object>)
        }
    }

    private static Map<String, Object> parts(String key, Object value, String kind, List<String> names) {
        if (!(value instanceof Map)) {
            throw wrongValue(key, value, "a ${kind} value. Write ${names.init().join(', ')} and ${names.last()}")
        }
        Map<String, Object> parts = (Map<String, Object>) value
        String unknown = parts.keySet().find { String name -> !names.contains(name) }
        if (unknown != null) {
            throw new GradleException("${key} has the unknown part ${unknown}".toString())
        }
        String missing = names.find { String name -> !parts.containsKey(name) }
        if (missing != null) {
            throw new GradleException("${key} has no ${missing}".toString())
        }
        return parts
    }

    private static Long color(String key, Object value) {
        String text = String.valueOf(value)
        if (!COLOR.matcher(text).matches()) {
            throw wrongValue(key, value, 'a color. Write #RRGGBB or #RRGGBBAA')
        }
        String hex = text.substring(1)
        String argb = hex.length() == 6 ? 'FF' + hex : hex.substring(6) + hex.substring(0, 6)
        return Long.parseLong(argb, 16)
    }

    private static BigDecimal number(String key, Object value, BigDecimal min = null, BigDecimal max = null, String expected = 'a number') {
        BigDecimal number = decimal(key, value, min, max, expected)
        float narrowed = number.floatValue()
        if (Float.isInfinite(narrowed) || (narrowed == 0f && number.signum() != 0)) {
            throw wrongValue(key, value, 'a number that a Float can hold')
        }
        return number
    }

    private static BigDecimal decimal(String key, Object value, BigDecimal min, BigDecimal max, String expected) {
        BigDecimal number = value instanceof Number ? new BigDecimal(value.toString()) : null
        if (number == null || (min != null && number < min) || (max != null && number > max)) {
            throw wrongValue(key, value, expected)
        }
        return number
    }

    private static BigDecimal fraction(String key, Object value) {
        return number(key, value, BigDecimal.ZERO, BigDecimal.ONE, 'a number from 0 to 1')
    }

    private static Integer wholeNumber(String key, Object value, int min, int max, String expected) {
        BigDecimal number = decimal(key, value, BigDecimal.valueOf(min), BigDecimal.valueOf(max), expected)
        if (number.stripTrailingZeros().scale() > 0) {
            throw wrongValue(key, value, expected)
        }
        return number.intValue()
    }

    private static GradleException wrongValue(String key, Object value, String expected) {
        return new GradleException("${key} has the value ${value}, which is not ${expected}".toString())
    }

    private static String name(List<String> segments, String token, boolean startsInLowerCase = true) {
        List<String> words = segments.join(' ').split('[^\\p{L}\\p{N}]+').findAll { String word -> !word.isEmpty() }
        String name = words.withIndex().collect { String word, int index ->
            index == 0 && startsInLowerCase ? lowerLeadingCapitals(word) : word.capitalize()
        }.join('')
        if (!NAME.matcher(name).matches()) {
            throw new GradleException("${token} gives no Kotlin or Swift name".toString())
        }
        return name
    }

    private static String lowerLeadingCapitals(String word) {
        Matcher capitals = LEADING_CAPITALS.matcher(word)
        return capitals.find() ? capitals.group().toLowerCase(Locale.ROOT) + word.substring(capitals.end()) : word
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

    private static final class Value {

        final String type
        final Object value

        Value(String type, Object value) {
            this.type = type
            this.value = value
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
