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

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeNames
import com.squareup.kotlinpoet.TypeSpec

/**
 * Writes the Kotlin values of the design tokens: one file for each group, and one for each class.
 */
final class DesignTokensKotlinWriter {

    private static final String THEME_CLASS = 'ThemeColors'

    private DesignTokensKotlinWriter() {
    }

    /**
     * Turns the tokens into the text of each Kotlin file.
     *
     * @param tokens the checked values of the token file.
     * @param packageName the package of the Kotlin files.
     * @return the text of each file, by file name.
     */
    static Map<String, String> files(DesignTokens tokens, String packageName) {
        Map<String, String> files = [:]
        if (!tokens.themes.isEmpty()) {
            files.put('Themes.kt', themes(tokens.themes, packageName))
        }
        tokens.groups.each { String group, Map<String, Object> values ->
            TypeSpec.Builder object = TypeSpec.objectBuilder(group)
            values.each { String name, Object value -> object.addProperty(property(name, value, packageName)) }
            files.put("${group}.kt".toString(), text(packageName, group, [object.build()]))
        }
        tokens.classes().each { String name, TokenObject value ->
            Map<String, TypeName> properties = [:]
            value.parts.each { String part, Object partValue -> properties.put(part, type(partValue, packageName)) }
            files.put("${name}.kt".toString(), text(packageName, name, [classOf(name, properties).build()]))
        }
        return files
    }

    private static String themes(Map<String, Map<String, Long>> themes, String packageName) {
        Set<String> names = themes.values().first().keySet()
        ClassName themeClass = new ClassName(packageName, THEME_CLASS)
        Map<String, TypeName> properties = [:]
        names.each { String name -> properties.put(name, TypeNames.LONG) }

        TypeSpec.Builder object = TypeSpec.objectBuilder('Themes')
        themes.each { String theme, Map<String, Long> colors ->
            Map<String, Object> ordered = [:]
            names.each { String name -> ordered.put(name, colors.get(name)) }
            object.addProperty(
                PropertySpec.builder(theme, themeClass)
                    .initializer(ownLines(new TokenObject(THEME_CLASS, ordered), packageName))
                    .build(),
            )
        }

        return text(packageName, 'Themes', [classOf(THEME_CLASS, properties).addModifiers(KModifier.DATA).build(), object.build()])
    }

    private static TypeSpec.Builder classOf(String name, Map<String, TypeName> properties) {
        FunSpec.Builder constructor = FunSpec.constructorBuilder()
        TypeSpec.Builder type = TypeSpec.classBuilder(name)
        properties.each { String property, TypeName propertyType ->
            constructor.addParameter(ParameterSpec.builder(property, propertyType).build())
            type.addProperty(PropertySpec.builder(property, propertyType).initializer('%N', property).build())
        }
        return type.primaryConstructor(constructor.build())
    }

    private static PropertySpec property(String name, Object value, String packageName) {
        if (value instanceof TokenObject || value instanceof List) {
            return PropertySpec.builder(name, type(value, packageName)).initializer(ownLines(value, packageName)).build()
        }
        return PropertySpec.builder(DesignTokensReader.constantName(name), type(value, packageName))
            .addModifiers(KModifier.CONST)
            .initializer('%L', literal(value))
            .build()
    }

    private static CodeBlock ownLines(Object value, String packageName) {
        return CodeBlock.builder().add('\n⇤').add(instance(value, packageName)).add('⇥').build()
    }

    private static CodeBlock instance(Object value, String packageName) {
        CodeBlock.Builder block = CodeBlock.builder()
        if (value instanceof List) {
            block.add('listOf(\n⇥')
            ((List<Object>) value).each { Object item -> block.add(instance(item, packageName)).add(',\n') }
        } else {
            block.add('%T(\n⇥', type(value, packageName))
            ((TokenObject) value).parts.each { String part, Object partValue -> block.add('%N·=·%L,\n', part, literal(partValue)) }
        }
        return block.add('⇤)').build()
    }

    private static TypeName type(Object value, String packageName) {
        if (value instanceof TokenObject) {
            return new ClassName(packageName, ((TokenObject) value).className)
        }
        if (value instanceof List) {
            return ParameterizedTypeName.get(TypeNames.LIST, type(((List<Object>) value).first(), packageName))
        }
        if (value instanceof Long) {
            return TypeNames.LONG
        }
        return value instanceof Integer ? TypeNames.INT : TypeNames.FLOAT
    }

    private static String literal(Object value) {
        if (value instanceof Long) {
            return String.format('0x%08X', value)
        }
        return value instanceof BigDecimal ? "${((BigDecimal) value).toPlainString()}f".toString() : value.toString()
    }

    private static String text(String packageName, String fileName, List<TypeSpec> types) {
        FileSpec.Builder file = FileSpec.builder(packageName, fileName)
            .addFileComment('%L', DesignTokensHeader.LINE)
            .indent('    ')
            .addKotlinDefaultImports(true, false)
        types.each { TypeSpec type -> file.addType(type) }
        return joinWraps(file.build().toString())
    }

    private static String joinWraps(String text) {
        String joined = text.replaceAll('(?<=[\\p{L}\\p{N}_`:=])\n ++(?!\\p{L}++\\()', ' ')
        return joined.replace(' = \n', ' =\n')
    }
}
