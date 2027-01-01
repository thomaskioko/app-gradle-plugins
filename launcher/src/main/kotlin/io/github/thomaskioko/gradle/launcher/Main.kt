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
package io.github.thomaskioko.gradle.launcher

import com.github.ajalt.clikt.core.context
import com.github.ajalt.clikt.core.main

/**
 * Runs the launcher, which cold starts the Tv Maniac debug app on an Android emulator or an iOS
 * simulator and prints the launch arguments that the app reports. The process exits with a non zero
 * code when the app cannot be started, ignores an argument or does not report one in time.
 *
 * ## Usage
 * ```bash
 * java -jar launcher-<version>-all.jar --device emulator-5554 --scenario search
 * ```
 *
 * @param args The command line options, as `--help` lists them.
 */
public fun main(args: Array<String>) {
    LaunchCommand(ProcessHost())
        .context {
            exitProcess = { System.exit(it) }
            echoMessage = { _, message, trailingNewline, err ->
                val stream = if (err) System.err else System.out
                stream.print(if (trailingNewline) "$message\n" else message)
            }
        }
        .main(args)
}
