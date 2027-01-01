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
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeNames
import com.squareup.kotlinpoet.TypeSpec

/**
 * Writes the Kotlin values of the design tokens: one file for each group.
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
        tokens.groups.each { String group, Map<String, Long> colors ->
            TypeSpec.Builder object = TypeSpec.objectBuilder(group)
            colors.each { String name, Long color ->
                object.addProperty(
                    PropertySpec.builder(DesignTokensReader.constantName(name), TypeNames.LONG)
                        .addModifiers(KModifier.CONST)
                        .initializer('%L', hex(color))
                        .build(),
                )
            }
            files.put("${group}.kt".toString(), text(packageName, group, [object.build()]))
        }
        return files
    }

    private static String themes(Map<String, Map<String, Long>> themes, String packageName) {
        Set<String> names = themes.values().first().keySet()
        ClassName themeClass = new ClassName(packageName, THEME_CLASS)

        FunSpec.Builder constructor = FunSpec.constructorBuilder()
        TypeSpec.Builder data = TypeSpec.classBuilder(THEME_CLASS).addModifiers(KModifier.DATA)
        names.each { String name ->
            constructor.addParameter(ParameterSpec.builder(name, TypeNames.LONG).build())
            data.addProperty(PropertySpec.builder(name, TypeNames.LONG).initializer('%N', name).build())
        }
        data.primaryConstructor(constructor.build())

        TypeSpec.Builder object = TypeSpec.objectBuilder('Themes')
        themes.each { String theme, Map<String, Long> colors ->
            CodeBlock.Builder value = CodeBlock.builder().add('\n⇤%T(\n⇥', themeClass)
            names.each { String name -> value.add('%N·=·%L,\n', name, hex(colors.get(name))) }
            value.add('⇤)⇥')
            object.addProperty(PropertySpec.builder(theme, themeClass).initializer(value.build()).build())
        }

        return text(packageName, 'Themes', [data.build(), object.build()])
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
        String joined = text.replaceAll("(?<=[\\p{L}\\p{N}_`:=])\n ++(?!${THEME_CLASS}\\()".toString(), ' ')
        return joined.replace(' = \n', ' =\n')
    }

    private static String hex(long color) {
        return String.format('0x%08X', color)
    }
}
