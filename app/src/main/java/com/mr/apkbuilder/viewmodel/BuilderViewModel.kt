package com.mr.apkbuilder.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mr.apkbuilder.model.*
import com.mr.apkbuilder.network.BuildFailedException
import com.mr.apkbuilder.network.GitHubBuilderService
import com.mr.apkbuilder.parser.ProjectScaffolder
import com.mr.apkbuilder.storage.ProjectStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class BuilderViewModel(application: Application) : AndroidViewModel(application) {

    val storage = ProjectStorage(application)
    private val builderService = GitHubBuilderService()

    private val _config = MutableStateFlow(storage.getGitHubConfig())
    val config: StateFlow<GitHubConfig> = _config.asStateFlow()

    private val _projects = MutableStateFlow(storage.getAllProjects())
    val projects: StateFlow<List<BuiltApkProject>> = _projects.asStateFlow()

    private val _buildState = MutableStateFlow(ActiveBuildUiState())
    val buildState: StateFlow<ActiveBuildUiState> = _buildState.asStateFlow()

    private var buildJob: Job? = null
    private var timerJob: Job? = null

    fun saveConfig(updated: GitHubConfig) {
        storage.saveGitHubConfig(updated)
        _config.value = updated
    }

    suspend fun testConnection(cfg: GitHubConfig): Result<String> = builderService.testConnection(cfg)

    fun startBuild(
        appName: String,
        projectId: String,
        rawFiles: Map<String, ByteArray>,
        mode: ProjectMode = ProjectMode.KOTLIN
    ) {
        val cfg = _config.value
        if (!cfg.isValid) return

        buildJob?.cancel()
        timerJob?.cancel()

        val startTime = System.currentTimeMillis()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                val sec = ((System.currentTimeMillis() - startTime) / 1000).toInt()
                _buildState.update { it.copy(elapsedSec = sec) }
            }
        }

        buildJob = viewModelScope.launch {
            _buildState.value = ActiveBuildUiState(
                stage = BuildStage.PARSING,
                message = "Scaffolding & saving project files...",
                progress = 0.1f
            )

            val preparedFiles = ProjectScaffolder.ensureBuildableProject(appName, rawFiles, mode)
            storage.saveProjectFiles(projectId, preparedFiles)
            val outFile = storage.getApkOutputFile(projectId)

            val result = builderService.buildProjectOnCloud(
                config = cfg,
                projectFiles = preparedFiles,
                outputApkFile = outFile,
                onRunStarted = { runId ->
                    _buildState.update { it.copy(activeRunId = runId) }
                },
                onProgress = { stage, msg, prog, steps ->
                    _buildState.update { prev ->
                        prev.copy(
                            stage = stage,
                            message = msg,
                            progress = prog,
                            steps = if (steps.isNotEmpty()) steps else prev.steps
                        )
                    }
                }
            )

            timerJob?.cancel()
            val duration = ((System.currentTimeMillis() - startTime) / 1000).toInt()

            result.onSuccess { apk ->
                val meta = BuiltApkProject(
                    id = projectId,
                    appName = appName.ifBlank { "MyKotlinApp" },
                    createdAt = System.currentTimeMillis(),
                    fileCount = preparedFiles.size,
                    apkPath = apk.absolutePath,
                    apkSizeBytes = apk.length(),
                    status = "SUCCESS",
                    buildDurationSec = duration
                )
                storage.saveOrUpdateProjectMeta(meta)
                _projects.value = storage.getAllProjects()
                _buildState.update {
                    it.copy(
                        stage = BuildStage.SUCCESS,
                        message = "Completed in ${duration}s! Ready to Install or Download.",
                        progress = 1.0f,
                        lastBuiltProject = meta
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                val logs = (err as? BuildFailedException)?.logs ?: (err.message ?: "Unknown Error")
                val meta = BuiltApkProject(
                    id = projectId,
                    appName = appName.ifBlank { "MyKotlinApp" },
                    createdAt = System.currentTimeMillis(),
                    fileCount = preparedFiles.size,
                    apkPath = null,
                    apkSizeBytes = 0L,
                    status = "FAILED",
                    buildDurationSec = duration
                )
                storage.saveOrUpdateProjectMeta(meta)
                _projects.value = storage.getAllProjects()
                _buildState.update {
                    it.copy(
                        stage = BuildStage.FAILED,
                        message = "Build failed after ${duration}s — tap Copy to inspect logs.",
                        progress = 1.0f,
                        errorLogs = logs
                    )
                }
            }
        }
    }

    fun cancelActiveBuild() {
        val runId = _buildState.value.activeRunId
        val cfg = _config.value
        buildJob?.cancel()
        timerJob?.cancel()
        if (runId != null && cfg.isValid) {
            viewModelScope.launch { builderService.cancelWorkflowRun(cfg, runId) }
        }
        _buildState.update {
            it.copy(stage = BuildStage.CANCELLED, message = "Build was cancelled by user.", progress = 0f)
        }
    }

    fun deleteProject(projectId: String) {
        storage.deleteProject(projectId)
        _projects.value = storage.getAllProjects()
    }

    fun installApk(apkFile: File): Result<Unit> = runCatching {
        storage.launchApkInstaller(apkFile)
    }

    fun exportApk(apkFile: File, appName: String): Result<String> = runCatching {
        storage.exportApkToDownloads(apkFile, appName)
    }
}
