package com.mr.apkbuilder.network

import android.util.Base64
import com.mr.apkbuilder.model.BuildStage
import com.mr.apkbuilder.model.BuildStepItem
import com.mr.apkbuilder.model.GitHubConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class GitHubBuilderService {

    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(false) // Handle cross-origin redirects cleanly without leaking Bearer token
        .build()

    private val rawDownloadClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val defaultWorkflowYaml = """
        name: MR Cloud APK Build
        on:
          push:
            branches: [ "main", "master" ]
          workflow_dispatch:
        jobs:
          build:
            runs-on: ubuntu-latest
            steps:
              - uses: actions/checkout@v7
              - uses: actions/setup-java@v6
                with:
                  distribution: 'temurin'
                  java-version: '17'
              - uses: gradle/actions/setup-gradle@v6
                with:
                  gradle-version: '8.14.3'
              - name: Build Debug APK
                run: |
                  if [ -f "./gradlew" ]; then
                    chmod +x ./gradlew
                    ./gradlew assembleDebug --stacktrace
                  else
                    gradle assembleDebug --stacktrace
                  fi
              - name: Upload APK
                uses: actions/upload-artifact@v7
                with:
                  name: built-apk
                  path: "**/build/outputs/apk/debug/*.apk"
    """.trimIndent()

    suspend fun testConnection(config: GitHubConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val repoInfo = apiGet(config, "https://api.github.com/repos/${config.owner}/${config.repo}")
            val defaultBranch = repoInfo.getString("default_branch")
            val perms = repoInfo.optJSONObject("permissions")
            val canPush = perms?.optBoolean("push", true) ?: true
            if (!canPush) error("Token does not have write/push access to this repository.")
            defaultBranch
        }
    }

    suspend fun cancelWorkflowRun(config: GitHubConfig, runId: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.github.com/repos/${config.owner}/${config.repo}/actions/runs/$runId/cancel"
            apiPost(config, url, JSONObject())
        }
    }

    suspend fun buildProjectOnCloud(
        config: GitHubConfig,
        projectFiles: Map<String, ByteArray>,
        outputApkFile: File,
        onRunStarted: (Long) -> Unit,
        onProgress: (BuildStage, String, Float, List<BuildStepItem>) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = "https://api.github.com/repos/${config.owner}/${config.repo}"

            val filesToPush = LinkedHashMap(projectFiles)
            val hasWorkflow = filesToPush.keys.any { it.startsWith(".github/workflows/") && it.endsWith(".yml") }
            if (!hasWorkflow) {
                filesToPush[".github/workflows/mr-build.yml"] = defaultWorkflowYaml.toByteArray(Charsets.UTF_8)
            }

            // 1. Get Branch Head
            val refJson = apiGet(config, "$baseUrl/git/ref/heads/${config.branch}")
            val headCommitSha = refJson.getJSONObject("object").getString("sha")

            // 2. Upload Blobs
            val treeItems = JSONArray()
            val total = filesToPush.size.coerceAtLeast(1)
            var count = 0
            for ((path, bytes) in filesToPush) {
                count++
                val uploadProgress = 0.15f + (count.toFloat() / total) * 0.25f
                onProgress(BuildStage.UPLOADING, "Uploading ($count/$total): $path", uploadProgress, emptyList())

                val blobPayload = JSONObject().apply {
                    put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    put("encoding", "base64")
                }
                val blobRes = apiPost(config, "$baseUrl/git/blobs", blobPayload)
                treeItems.put(JSONObject().apply {
                    put("path", path)
                    put("mode", if (path.endsWith("gradlew")) "100755" else "100644")
                    put("type", "blob")
                    put("sha", blobRes.getString("sha"))
                })
            }

            // 3. Create clean tree & commit
            val treeRes = apiPost(config, "$baseUrl/git/trees", JSONObject().apply { put("tree", treeItems) })
            val commitRes = apiPost(config, "$baseUrl/git/commits", JSONObject().apply {
                put("message", "MR Apk Builder Cloud Build (${System.currentTimeMillis()})")
                put("tree", treeRes.getString("sha"))
                put("parents", JSONArray().put(headCommitSha))
            })
            val newCommitSha = commitRes.getString("sha")

            // 4. Move branch pointer
            apiPatch(config, "$baseUrl/git/refs/heads/${config.branch}", JSONObject().apply {
                put("sha", newCommitSha)
                put("force", true)
            })

            onProgress(BuildStage.QUEUED, "Waiting for GitHub Actions runner...", 0.45f, emptyList())

            // 5. Find run matching commit
            var runId: Long? = null
            for (attempt in 1..25) {
                delay(2800)
                val runsJson = apiGet(config, "$baseUrl/actions/runs?head_sha=$newCommitSha")
                val runs = runsJson.getJSONArray("workflow_runs")
                if (runs.length() > 0) {
                    runId = runs.getJSONObject(0).getLong("id")
                    onRunStarted(runId)
                    break
                }
            }
            if (runId == null) error("Workflow did not start. Verify Actions are enabled on your repo.")

            // 6. Poll Steps
            var finalConclusion = ""
            var lastJobId: Long? = null
            while (true) {
                delay(3200)
                val runInfo = apiGet(config, "$baseUrl/actions/runs/$runId")
                val status = runInfo.getString("status")
                val conclusion = runInfo.optString("conclusion", "")

                val jobsJson = apiGet(config, "$baseUrl/actions/runs/$runId/jobs")
                val jobs = jobsJson.getJSONArray("jobs")
                val stepsList = mutableListOf<BuildStepItem>()
                if (jobs.length() > 0) {
                    val job = jobs.getJSONObject(0)
                    lastJobId = job.getLong("id")
                    val steps = job.optJSONArray("steps") ?: JSONArray()
                    for (i in 0 until steps.length()) {
                        val s = steps.getJSONObject(i)
                        stepsList.add(
                            BuildStepItem(
                                name = s.getString("name"),
                                status = s.getString("status"),
                                conclusion = s.optString("conclusion").ifBlank { null }
                            )
                        )
                    }
                }

                val doneCount = stepsList.count { it.status == "completed" }
                val stepRatio = if (stepsList.isNotEmpty()) doneCount.toFloat() / stepsList.size else 0.1f
                val progress = (0.50f + stepRatio * 0.40f).coerceIn(0.50f, 0.90f)
                val stage = if (status == "queued") BuildStage.QUEUED else BuildStage.BUILDING
                val activeStep = stepsList.lastOrNull { it.status == "in_progress" }?.name ?: "Running Gradle compile..."
                onProgress(stage, activeStep, progress, stepsList)

                if (status == "completed") {
                    finalConclusion = conclusion
                    break
                }
            }

            if (finalConclusion != "success") {
                val logs = if (lastJobId != null) fetchErrorLogs(config, "$baseUrl/actions/jobs/$lastJobId/logs")
                else "Build ended with status: $finalConclusion"
                throw BuildFailedException(logs)
            }

            // 7. Download APK Artifact cleanly
            onProgress(BuildStage.DOWNLOADING, "Downloading & unpacking APK...", 0.94f, emptyList())
            val artifactsJson = apiGet(config, "$baseUrl/actions/runs/$runId/artifacts")
            val artifacts = artifactsJson.getJSONArray("artifacts")
            if (artifacts.length() == 0) error("Build succeeded, but no APK artifact found.")

            val artifactId = artifacts.getJSONObject(0).getLong("id")
            val zipBytes = downloadWithRedirectSafe(config, "$baseUrl/actions/artifacts/$artifactId/zip")

            var extracted = false
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                        outputApkFile.parentFile?.mkdirs()
                        outputApkFile.writeBytes(zis.readBytes())
                        extracted = true
                        break
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (!extracted) error("No .apk file found inside downloaded artifact.")

            onProgress(BuildStage.SUCCESS, "APK ready to install or download!", 1.0f, emptyList())
            outputApkFile
        }
    }

    private fun fetchErrorLogs(config: GitHubConfig, url: String): String {
        return runCatching {
            val fullText = downloadWithRedirectSafe(config, url).toString(Charsets.UTF_8)
            val lines = fullText.lines()
            val errorLines = lines.filter {
                it.contains("FAILURE:", true) ||
                    it.contains("e: file://", true) ||
                    it.contains("Execution failed", true) ||
                    it.contains("Exception", true) ||
                    it.contains("ERROR:", true)
            }
            if (errorLines.isNotEmpty()) {
                (errorLines.take(40) + "\n--- Tail of Build Log ---" + lines.takeLast(50)).joinToString("\n")
            } else {
                lines.takeLast(90).joinToString("\n")
            }
        }.getOrElse { "Could not download logs: ${it.message}" }
    }

    private fun downloadWithRedirectSafe(config: GitHubConfig, url: String): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (resp.code in 300..399) {
                val redirectUrl = resp.header("Location")
                    ?: error("Redirect missing Location header")
                val cleanReq = Request.Builder().url(redirectUrl).build()
                rawDownloadClient.newCall(cleanReq).execute().use { dlResp ->
                    if (!dlResp.isSuccessful) error("Redirect download failed (${dlResp.code})")
                    return dlResp.body?.bytes() ?: ByteArray(0)
                }
            }
            if (!resp.isSuccessful) error("Download failed (${resp.code})")
            return resp.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun apiGet(config: GitHubConfig, url: String): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("GitHub API (${resp.code}): $body")
            return JSONObject(body)
        }
    }

    private fun apiPost(config: GitHubConfig, url: String, payload: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("GitHub API (${resp.code}): $body")
            return if (body.isBlank()) JSONObject() else JSONObject(body)
        }
    }

    private fun apiPatch(config: GitHubConfig, url: String, payload: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .patch(payload.toString().toRequestBody(jsonType))
            .build()
        apiClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("GitHub API (${resp.code}): $body")
            return JSONObject(body)
        }
    }
}

class BuildFailedException(val logs: String) : Exception("Build failed")
