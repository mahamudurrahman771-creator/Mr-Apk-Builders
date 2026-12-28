package com.mr.apkbuilder.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.mr.apkbuilder.model.BuiltApkProject
import com.mr.apkbuilder.model.GitHubConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ProjectStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences("mr_apk_builder_v2", Context.MODE_PRIVATE)
    private val indexFile = File(context.filesDir, "projects_index.json")
    private val projectsRoot = File(context.filesDir, "projects").apply { mkdirs() }
    private val apksRoot = File(context.filesDir, "apks").apply { mkdirs() }

    fun saveGitHubConfig(config: GitHubConfig) {
        prefs.edit()
            .putString("token", config.token.trim())
            .putString("owner", config.owner.trim())
            .putString("repo", config.repo.trim())
            .putString("branch", config.branch.trim().ifEmpty { "main" })
            .apply()
    }

    fun getGitHubConfig(): GitHubConfig = GitHubConfig(
        token = prefs.getString("token", "") ?: "",
        owner = prefs.getString("owner", "") ?: "",
        repo = prefs.getString("repo", "") ?: "",
        branch = prefs.getString("branch", "main") ?: "main"
    )

    fun saveProjectFiles(projectId: String, files: Map<String, ByteArray>) {
        val dir = File(projectsRoot, projectId)
        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        for ((relPath, bytes) in files) {
            val target = File(dir, relPath)
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
        }
    }

    fun loadProjectFiles(projectId: String): Map<String, ByteArray> {
        val dir = File(projectsRoot, projectId)
        if (!dir.exists()) return emptyMap()
        val result = LinkedHashMap<String, ByteArray>()
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val rel = file.relativeTo(dir).path.replace("\\", "/")
            result[rel] = file.readBytes()
        }
        return result
    }

    fun updateSingleFile(projectId: String, relativePath: String, content: String) {
        val target = File(File(projectsRoot, projectId), relativePath)
        target.parentFile?.mkdirs()
        target.writeText(content, Charsets.UTF_8)
    }

    fun getApkOutputFile(projectId: String): File = File(apksRoot, "$projectId.apk")

    fun saveOrUpdateProjectMeta(project: BuiltApkProject) {
        val current = getAllProjects().filterNot { it.id == project.id }.toMutableList()
        current.add(0, project)
        writeIndex(current)
    }

    fun deleteProject(projectId: String) {
        File(projectsRoot, projectId).deleteRecursively()
        File(apksRoot, "$projectId.apk").delete()
        val current = getAllProjects().filterNot { it.id == projectId }
        writeIndex(current)
    }

    private fun writeIndex(list: List<BuiltApkProject>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("appName", p.appName)
                put("createdAt", p.createdAt)
                put("fileCount", p.fileCount)
                put("apkPath", p.apkPath ?: "")
                put("apkSizeBytes", p.apkSizeBytes)
                put("status", p.status)
                put("buildDurationSec", p.buildDurationSec)
            })
        }
        indexFile.writeText(arr.toString())
    }

    fun getAllProjects(): List<BuiltApkProject> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                BuiltApkProject(
                    id = obj.getString("id"),
                    appName = obj.getString("appName"),
                    createdAt = obj.getLong("createdAt"),
                    fileCount = obj.getInt("fileCount"),
                    apkPath = obj.optString("apkPath", "").ifBlank { null },
                    apkSizeBytes = obj.optLong("apkSizeBytes", 0L),
                    status = obj.getString("status"),
                    buildDurationSec = obj.optInt("buildDurationSec", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun exportApkToDownloads(sourceApk: File, displayFileName: String): String {
        val safeName = displayFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .let { if (it.endsWith(".apk")) it else "$it.apk" }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MR_Apk_Builder")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Cannot create file in Downloads")
        resolver.openOutputStream(uri)?.use { out ->
            sourceApk.inputStream().use { inp -> inp.copyTo(out) }
        } ?: throw IllegalStateException("Failed writing APK")
        return "Downloads/MR_Apk_Builder/$safeName"
    }

    fun launchApkInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
