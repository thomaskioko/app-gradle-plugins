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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.gradle.api.GradleException

final class CiCollector {

    private final GitHubActionsClient client
    private final File cacheDir
    private final Clock clock

    CiCollector(GitHubActionsClient client, File cacheDir) {
        this(client, cacheDir, Clock.systemUTC())
    }

    CiCollector(GitHubActionsClient client, File cacheDir, Clock clock) {
        this.client = client
        this.cacheDir = cacheDir
        this.clock = clock
    }

    List<Map<String, Object>> collectWorkflows(String repository, List<String> workflows, int days) {
        List<Map<String, Object>> jobs = []
        workflows.each { String workflow -> jobs.addAll(collect(repository, workflow, null, days, true)) }
        return jobs.toSorted { Map<String, Object> job -> (String) job.get('name') }
    }

    List<Map<String, Object>> collect(String repository, String workflow, String branch, int days, boolean withWorkflowName = false) {
        LocalDate createdFrom = LocalDate.now(clock).minusDays(days)
        Map<String, List<Map<String, Object>>> byName = new TreeMap<>()
        client.listRuns(repository, workflow, branch, createdFrom).each { WorkflowRun run ->
            for (int attempt = 1; attempt <= run.attempt; attempt++) {
                attemptEntries(repository, run, attempt).findAll { Map<String, Object> entry -> ranInAttempt(entry) }.each { Map<String, Object> entry ->
                    Map<String, Object> named = new LinkedHashMap<>(entry)
                    if (withWorkflowName) {
                        named.put('name', run.name + ' / ' + entry.get('name'))
                    }
                    named.put('headSha', run.headSha)
                    named.put('headBranch', run.headBranch)
                    named.put('event', run.event)
                    byName.computeIfAbsent((String) named.get('name')) { String key -> new ArrayList<Map<String, Object>>() }.add(named)
                }
            }
        }
        return byName.collect { String name, List<Map<String, Object>> entries ->
            List<Map<String, Object>> attempts = entries
                .toSorted { Map<String, Object> a, Map<String, Object> b -> compareAttempts(a, b) }
                .collect { Map<String, Object> entry ->
                    Map<String, Object> attempt = new LinkedHashMap<>(entry)
                    attempt.remove('name')
                    attempt.remove('createdAt')
                    return attempt
                } as List<Map<String, Object>>
            [name: name, attempts: attempts] as Map<String, Object>
        }
    }

    // A later attempt lists each job it did not run again, with the times of the attempt that ran it
    // and its own createdAt, so such a job starts before it was created.
    private static boolean ranInAttempt(Map<String, Object> entry) {
        Number queued = (Number) entry.get('queuedSeconds')
        return ((Number) entry.get('attempt')).intValue() == 1 || queued == null || queued.longValue() >= 0
    }

    private static int compareAttempts(Map<String, Object> a, Map<String, Object> b) {
        int byCreated = ((String) a.get('createdAt')).compareTo((String) b.get('createdAt'))
        if (byCreated != 0) {
            return byCreated
        }
        int byRun = Long.compare(((Number) a.get('runId')).longValue(), ((Number) b.get('runId')).longValue())
        if (byRun != 0) {
            return byRun
        }
        return Integer.compare(((Number) a.get('attempt')).intValue(), ((Number) b.get('attempt')).intValue())
    }

    private List<Map<String, Object>> attemptEntries(String repository, WorkflowRun run, int attempt) {
        File cached = new File(cacheDir, "${run.id}-${attempt}.json")
        if (cached.isFile()) {
            return readCache(cached)
        }
        List<Map<String, Object>> entries = client.listJobs(repository, run.id, attempt).collect { WorkflowJob job -> toEntry(job, run.id, attempt) }
        if (run.finished) {
            cacheDir.mkdirs()
            File temporary = File.createTempFile("${run.id}-${attempt}", '.tmp', cacheDir)
            temporary.setText(JsonOutput.toJson(entries), 'UTF-8')
            Files.move(temporary.toPath(), cached.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
        return entries
    }

    private static List<Map<String, Object>> readCache(File file) {
        Object parsed
        try {
            parsed = new JsonSlurper().parse(file)
        } catch (Exception e) {
            throw new GradleException("${file.path} is not valid JSON", e)
        }
        boolean isJobList = parsed instanceof List && ((List) parsed).every { Object entry ->
            entry instanceof Map &&
                ((Map) entry).get('name') instanceof String &&
                ((Map) entry).get('createdAt') instanceof String &&
                ((Map) entry).get('runId') instanceof Number &&
                ((Map) entry).get('attempt') instanceof Number
        }
        if (!isJobList) {
            throw new GradleException("${file.path} is not a list of jobs with a name, a createdAt, a runId and an attempt")
        }
        return (List<Map<String, Object>>) parsed
    }

    private static Map<String, Object> toEntry(WorkflowJob job, long runId, int attempt) {
        int dateEnd = job.createdAt.indexOf('T')
        Map<String, Object> entry = [:]
        entry.put('name', job.name)
        entry.put('createdAt', job.createdAt)
        entry.put('date', dateEnd < 0 ? job.createdAt : job.createdAt.substring(0, dateEnd))
        entry.put('runId', runId)
        entry.put('attempt', attempt)
        entry.put('conclusion', job.conclusion)
        entry.put('startedAt', job.startedAt)
        entry.put('completedAt', job.completedAt)
        entry.put('queuedSeconds', seconds(job.createdAt, job.startedAt))
        entry.put('durationSeconds', seconds(job.startedAt, job.completedAt))
        return entry
    }

    private static Long seconds(String from, String to) {
        return from == null || to == null ? null : Duration.between(Instant.parse(from), Instant.parse(to)).seconds
    }
}
