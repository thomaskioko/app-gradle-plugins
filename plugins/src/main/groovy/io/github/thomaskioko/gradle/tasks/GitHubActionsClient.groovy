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

import groovy.json.JsonSlurper
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.util.regex.Matcher
import java.util.regex.Pattern
import org.gradle.api.GradleException

final class WorkflowRun {

    final long id
    final int attempt
    final boolean finished
    final String name
    final String headSha
    final String headBranch
    final String event

    WorkflowRun(long id, int attempt, boolean finished, String name, String headSha, String headBranch, String event) {
        this.id = id
        this.attempt = attempt
        this.finished = finished
        this.name = name
        this.headSha = headSha
        this.headBranch = headBranch
        this.event = event
    }
}

final class WorkflowJob {

    final String name
    final String conclusion
    final String createdAt
    final String startedAt
    final String completedAt

    WorkflowJob(String name, String conclusion, String createdAt, String startedAt, String completedAt) {
        this.name = name
        this.conclusion = conclusion
        this.createdAt = createdAt
        this.startedAt = startedAt
        this.completedAt = completedAt
    }
}

final class GitHubActionsClient implements AutoCloseable {

    private static final int PAGE_SIZE = 100
    private static final int HTTP_PORT = 80
    private static final int HTTPS_PORT = 443
    private static final String API_VERSION = '2022-11-28'
    private static final Set<Integer> RATE_LIMIT_STATUSES = Set.of(403, 429)
    private static final Pattern NEXT_LINK = Pattern.compile('<([^>]+)>\\s*;\\s*rel="next"')

    private final String apiUrl
    private final String token
    private final HttpClient http

    GitHubActionsClient(String apiUrl, String token) {
        this(apiUrl, token, HttpClient.newHttpClient())
    }

    GitHubActionsClient(String apiUrl, String token, HttpClient http) {
        this.apiUrl = apiUrl
        this.token = token
        this.http = http
    }

    List<WorkflowRun> listRuns(String repository, String workflow, String branch, LocalDate createdFrom) {
        String created = encode(">=${createdFrom}")
        String branchQuery = branch == null ? '' : "branch=${encode(branch)}&"
        String first = "${apiUrl}/repos/${repository}/actions/workflows/${workflow}/runs?${branchQuery}created=${created}&per_page=${PAGE_SIZE}"
        List<Map> found = pages(first, 'workflow_runs')
        List<WorkflowRun> runs = []
        found.each { Map page ->
            ((List) page.get('workflow_runs')).each { Object item ->
                Map run = (Map) item
                Object name = run.get('name')
                runs.add(new WorkflowRun(
                    ((Number) run.get('id')).longValue(),
                    ((Number) run.get('run_attempt')).intValue(),
                    run.get('status') == 'completed',
                    name instanceof String ? (String) name : workflow,
                    text('A run', run, 'head_sha', false, first),
                    text('A run', run, 'head_branch', false, first),
                    text('A run', run, 'event', false, first),
                ))
            }
        }
        Object total = found.first().get('total_count')
        if (total instanceof Number && ((Number) total).intValue() > runs.size()) {
            throw new GradleException(
                "GitHub lists ${((Number) total).intValue()} runs for ${first} but returns ${runs.size()}. Lower the days of the ci block so that the window holds fewer runs.",
            )
        }
        return runs
    }

    List<WorkflowJob> listJobs(String repository, long runId, int attempt) {
        String first = "${apiUrl}/repos/${repository}/actions/runs/${runId}/attempts/${attempt}/jobs?per_page=${PAGE_SIZE}"
        List<WorkflowJob> jobs = []
        pages(first, 'jobs').each { Map page ->
            ((List) page.get('jobs')).each { Object item ->
                Map job = (Map) item
                jobs.add(new WorkflowJob(
                    text('A job', job, 'name', true, first),
                    text('A job', job, 'conclusion', false, first),
                    text('A job', job, 'created_at', true, first),
                    text('A job', job, 'started_at', false, first),
                    text('A job', job, 'completed_at', false, first),
                ))
            }
        }
        return jobs
    }

    private static String text(String item, Map fields, String key, boolean required, String url) {
        Object value = fields.get(key)
        if (value instanceof String || (value == null && !required)) {
            return (String) value
        }
        throw new GradleException("${item} in the response of GitHub for ${url} has a ${key} that is not a string")
    }

    @Override
    void close() {
        http.close()
    }

    private List<Map> pages(String firstUrl, String key) {
        List<Map> result = []
        String url = firstUrl
        while (url != null) {
            HttpResponse<String> response = send(url)
            Object page = new JsonSlurper().parseText(response.body())
            if (!(page instanceof Map) || !(((Map) page).get(key) instanceof List)) {
                throw new GradleException("The response of GitHub for ${url} is not an object with a ${key} list")
            }
            result.add((Map) page)
            Optional<String> link = response.headers().firstValue('link')
            url = link.isPresent() ? nextLink(link.get()) : null
            if (url != null && origin(url) != origin(apiUrl)) {
                throw new GradleException("The Link header of GitHub for ${firstUrl} points to ${url}, which is not the origin of ${apiUrl}")
            }
        }
        return result
    }

    private static List<Object> origin(String url) {
        URI uri = URI.create(url)
        String scheme = uri.scheme?.toLowerCase(Locale.ROOT)
        int port
        if (uri.port != -1) {
            port = uri.port
        } else if (scheme == 'https') {
            port = HTTPS_PORT
        } else {
            port = HTTP_PORT
        }
        List<Object> parts = [scheme, uri.host?.toLowerCase(Locale.ROOT), port]
        return parts
    }

    private HttpResponse<String> send(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
            .header('Authorization', 'Bearer ' + token)
            .header('Accept', 'application/vnd.github+json')
            .header('X-GitHub-Api-Version', API_VERSION)
            .GET()
            .build()
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString())
        int status = response.statusCode()
        if (status in RATE_LIMIT_STATUSES) {
            Optional<String> reset = response.headers().firstValue('x-ratelimit-reset')
            String hint = reset.isPresent() ?
                "The rate limit resets at ${Instant.ofEpochSecond(Long.parseLong(reset.get()))}." :
                'The response has no x-ratelimit-reset header.'
            throw new GradleException("GitHub API returned ${status} for ${url}. ${hint}")
        }
        if (status < 200 || status > 299) {
            throw new GradleException("GitHub API returned ${status} for ${url}")
        }
        return response
    }

    private static String nextLink(String header) {
        Matcher matcher = NEXT_LINK.matcher(header)
        return matcher.find() ? matcher.group(1) : null
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
    }
}
