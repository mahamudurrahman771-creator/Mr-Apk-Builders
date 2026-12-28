package com.mr.apkbuilder.model

enum class ProjectMode {
    KOTLIN,
    HTML
}

enum class BuildStage(val label: String, val baseProgress: Float) {
    IDLE("Ready to Build", 0f),
    PARSING("Preparing & Validating Project", 0.12f),
    UPLOADING("Uploading Source Code to Cloud", 0.30f),
    QUEUED("Queued on GitHub Build Server", 0.48f),
    BUILDING("Compiling & Building Debug APK", 0.72f),
    DOWNLOADING("Fetching Compiled APK", 0.92f),
    SUCCESS("APK Built Successfully!", 1.0f),
    FAILED("Build Failed — Check Logs", 1.0f),
    CANCELLED("Build Cancelled", 0f)
}

data class BuildStepItem(
    val name: String,
    val status: String,
    val conclusion: String?
)

data class BuiltApkProject(
    val id: String,
    val appName: String,
    val createdAt: Long,
    val fileCount: Int,
    val apkPath: String?,
    val apkSizeBytes: Long,
    val status: String,
    val buildDurationSec: Int = 0
)

data class GitHubConfig(
    val token: String = "",
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main"
) {
    val isValid: Boolean
        get() = token.isNotBlank() && owner.isNotBlank() && repo.isNotBlank()
}

data class ActiveBuildUiState(
    val stage: BuildStage = BuildStage.IDLE,
    val message: String = "",
    val progress: Float = 0f,
    val elapsedSec: Int = 0,
    val steps: List<BuildStepItem> = emptyList(),
    val errorLogs: String? = null,
    val lastBuiltProject: BuiltApkProject? = null,
    val activeRunId: Long? = null
)
