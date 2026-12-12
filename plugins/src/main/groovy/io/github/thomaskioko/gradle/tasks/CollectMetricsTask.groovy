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

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

@UntrackedTask(because = 'The output depends on the GitHub Actions API, which Gradle cannot track')
abstract class CollectMetricsTask extends DefaultTask {

    static final String OVERVIEW = 'overview.json'
    static final String CI = 'ci.json'
    static final long WEEKS_IN_OVERVIEW = 52L
    private static final char BACKSLASH = '\\'
    private static final char QUOTE = '"'
    private static final char OPEN_BRACKET = '['
    private static final char OPEN_BRACE = '{'
    private static final char CLOSE_BRACKET = ']'
    private static final char CLOSE_BRACE = '}'
    static final Map<String, List<String>> DEFAULT_SECTIONS = [
        'benchmarks.json' : ['performance/benchmarks.json', 'performance/baseline-profile.json'],
        'size.json'       : ['size/ios-framework.json', 'size/ios-modules.json', 'size/android.json', 'performance/r8.json'],
        'build-times.json': ['build-times/gradle-profiler.json'],
    ]

    @InputFiles
    @Optional
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getSeriesDir()

    @OutputDirectory
    abstract DirectoryProperty getOutputDir()

    @Input
    @Optional
    abstract Property<String> getRepository()

    @Input
    abstract Property<String> getWorkflow()

    @Input
    abstract Property<String> getBranch()

    @Input
    abstract MapProperty<String, List<String>> getSections()

    @Input
    abstract MapProperty<String, List<String>> getWorkflowGroups()

    @Input
    abstract Property<Integer> getDays()

    @Input
    abstract Property<String> getApiUrl()

    @Internal
    abstract DirectoryProperty getCacheDir()

    @Internal
    abstract Property<String> getGithubToken()

    CollectMetricsTask() {
        sections.set(DEFAULT_SECTIONS)
    }

    @TaskAction
    void collect() {
        List<String> reserved = [OVERVIEW, CI]
        List<String> names = reserved + new ArrayList<String>(sections.get().keySet()) + new ArrayList<String>(workflowGroups.get().keySet())
        String duplicate = names.find { String name -> names.count(name) > 1 }
        if (duplicate != null) {
            throw new GradleException(
                "metrics writes ${duplicate} twice. Give each section and each workflow group its own file name, other than ${reserved.join(', ')}.",
            )
        }
        File root = seriesDir.asFile.getOrNull()
        String generated = Instant.now().toString()
        Map<String, Map<String, List<Map<String, Object>>>> series = [:]
        sections.get().values().each { List<String> paths ->
            paths.each { String path ->
                if (!series.containsKey(path)) {
                    series.put(path, readSeries(root, path))
                }
            }
        }
        Tuple2<List<Map<String, Object>>, Map<String, List<Map<String, Object>>>> jobs = readJobs()

        sections.get().each { String section, List<String> paths ->
            Map<String, Object> sectionSeries = [:]
            paths.each { String path -> sectionSeries.put(path, series.get(path)) }
            write(section, [generated: generated, series: sectionSeries])
        }
        Map<String, Object> overview = [:]
        series.each { String path, Map<String, List<Map<String, Object>>> metrics ->
            Map<String, Object> latest = [:]
            metrics.each { String metric, List<Map<String, Object>> points -> latest.put(metric, firstOfLastYearAndLatest(points)) }
            overview.put(path, latest)
        }
        write(OVERVIEW, [generated: generated, series: overview])
        write(CI, [generated: generated, jobs: jobs.v1])
        jobs.v2.each { String file, List<Map<String, Object>> groupJobs -> write(file, [generated: generated, jobs: groupJobs]) }
    }

    private Tuple2<List<Map<String, Object>>, Map<String, List<Map<String, Object>>>> readJobs() {
        String token = githubToken.getOrNull()
        if (token != null && StringsKt.isBlank(token)) {
            token = null
        }
        String repositoryName = repository.getOrNull()
        if (token == null || repositoryName == null) {
            String missing = token == null ? 'The GITHUB_TOKEN environment variable is not set' : 'metrics.ci.repository is not set'
            logger.warn("${missing}. Writing ${CI} and the workflow group files without jobs.")
            Map<String, List<Map<String, Object>>> empty = [:]
            workflowGroups.get().keySet().each { String file -> empty.put(file, []) }
            return new Tuple2<>([], empty)
        }
        try (GitHubActionsClient client = new GitHubActionsClient(apiUrl.get(), token)) {
            CiCollector collector = new CiCollector(client, cacheDir.get().asFile)
            List<Map<String, Object>> jobs = collector.collect(repositoryName, workflow.get(), branch.get(), days.get())
            Map<String, List<Map<String, Object>>> groupJobs = [:]
            workflowGroups.get().each { String file, List<String> workflows ->
                groupJobs.put(file, collector.collectWorkflows(repositoryName, workflows, days.get()))
            }
            return new Tuple2<>(jobs, groupJobs)
        }
    }

    private static Map<String, List<Map<String, Object>>> readSeries(File root, String path) {
        File file = root == null ? null : FilesKt.resolve(root, path)
        if (file == null || !file.isFile()) {
            return [:]
        }
        Map<String, List<Map<String, Object>>> metrics = [:]
        readEntries(file).toSorted { Map entry -> String.valueOf(entry.get('date')) }.each { Map entry ->
            ((Map) entry.get('values')).each { Object metric, Object value ->
                metrics.computeIfAbsent(String.valueOf(metric)) { String key -> new ArrayList<Map<String, Object>>() }
                    .add([date: entry.get('date'), commit: entry.get('commit'), value: value] as Map<String, Object>)
            }
        }
        return metrics
    }

    private static List<Map> readEntries(File file) {
        String text = file.getText('UTF-8')
        Object parsed
        try {
            parsed = new JsonSlurper().parseText(text)
        } catch (Exception e) {
            throw new GradleException("${file.path} is not valid JSON", e)
        }
        if (!text.substring(endOfFirstValue(text) + 1).matches('[ \\t\\n\\r]*')) {
            throw new GradleException("${file.path} has content after the list of entries")
        }
        if (!(parsed instanceof List)) {
            throw notAList(file)
        }
        return ((List) parsed).collect { Object entry ->
            if (!isEntry(entry)) {
                throw notAList(file)
            }
            (Map) entry
        }
    }

    private static boolean isEntry(Object entry) {
        if (!(entry instanceof Map)) {
            return false
        }
        Map map = (Map) entry
        Object date = map.get('date')
        if (!(date instanceof String)) {
            return false
        }
        try {
            toDay((String) date)
        } catch (Exception ignored) {
            return false
        }
        return map.get('commit') instanceof String && map.get('values') instanceof Map
    }

    private static List<Map<String, Object>> firstOfLastYearAndLatest(List<Map<String, Object>> points) {
        Map<String, Object> latest = points.last()
        LocalDate windowStart = day(latest).minusWeeks(WEEKS_IN_OVERVIEW)
        Map<String, Object> first = points.find { Map<String, Object> point -> !day(point).isBefore(windowStart) }
        return new ArrayList<>(new LinkedHashSet<>([first, latest]))
    }

    private static LocalDate day(Map<String, Object> point) {
        return toDay(String.valueOf(point.get('date')))
    }

    private static LocalDate toDay(String date) {
        try {
            return LocalDate.parse(date)
        } catch (Exception ignored) {
            return OffsetDateTime.parse(date).toLocalDate()
        }
    }

    private static int endOfFirstValue(String text) {
        int depth = 0
        boolean inString = false
        boolean escaped = false
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index)
            if (escaped) {
                escaped = false
            } else if (inString && c == BACKSLASH) {
                escaped = true
            } else if (inString) {
                inString = c != QUOTE
            } else if (c == QUOTE) {
                inString = true
            } else if (c == OPEN_BRACKET || c == OPEN_BRACE) {
                depth++
            } else if ((c == CLOSE_BRACKET || c == CLOSE_BRACE) && --depth == 0) {
                return index
            }
        }
        return text.length() - 1
    }

    private void write(String section, Map<String, Object> content) {
        String json = JsonOutput.prettyPrint(JsonOutput.toJson(content))
        File dir = outputDir.get().asFile
        dir.mkdirs()
        FilesKt.resolve(dir, section).setText(json, 'UTF-8')
    }

    private static GradleException notAList(File file) {
        return new GradleException("${file.path} is not a list of entries with a date, a commit and values")
    }
}
