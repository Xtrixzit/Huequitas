package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val commitSha: String,
    val mandatory: Boolean,
    val apkUrl: String,
    val releaseNotes: String,
    val sourceLabel: String
)

object GitHubUpdateManager {
    private const val PREFS_NAME = "huequitas_update_prefs"
    private const val KEY_GITHUB_REPO = "github_repo_slug"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_update_key"
    private val ALLOWED_GITHUB_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _pendingUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val pendingUpdate: StateFlow<AppUpdateInfo?> = _pendingUpdate.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    fun getConfiguredRepo(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_GITHUB_REPO, null)?.trim().orEmpty()
        if (isValidRepoSlug(saved)) return saved
        val buildRepo = BuildConfig.GITHUB_REPO.trim()
        return if (isValidRepoSlug(buildRepo)) buildRepo else ""
    }

    fun setConfiguredRepo(context: Context, rawInput: String): String {
        val normalized = normalizeRepoInput(rawInput)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_REPO, normalized)
            .apply()
        return normalized
    }

    fun normalizeRepoInput(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = trimmed.split('/').filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    fun isValidRepoSlug(slug: String): Boolean {
        if (slug.isBlank() || slug.contains("OWNER", ignoreCase = true) || slug.contains("REPO", ignoreCase = true)) {
            return false
        }
        return Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(slug)
    }

    suspend fun checkForMandatoryUpdate(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentCommitSha: String = BuildConfig.GIT_COMMIT_SHA
    ): AppUpdateInfo? {
        val repo = getConfiguredRepo(context)
        if (!isValidRepoSlug(repo)) {
            _pendingUpdate.value = null
            return null
        }
        _isChecking.value = true
        return try {
            val remote = withContext(Dispatchers.IO) {
                fetchFromVersionJson(repo, "main")
                    ?: fetchFromVersionJson(repo, "master")
                    ?: fetchFromLatestRelease(repo)
            }
            val update = if (remote != null && isUpdateAvailable(remote, currentVersionCode, currentCommitSha)) {
                remote
            } else {
                null
            }
            _pendingUpdate.value = update
            update
        } finally {
            _isChecking.value = false
        }
    }

    fun isUpdateAvailable(
        remote: AppUpdateInfo,
        currentVersionCode: Int,
        currentCommitSha: String
    ): Boolean {
        if (remote.versionCode > currentVersionCode) return true
        val cleanRemoteSha = remote.commitSha.trim()
        val cleanLocalSha = currentCommitSha.trim()
        if (cleanRemoteSha.isNotEmpty() &&
            cleanLocalSha.isNotEmpty() &&
            cleanRemoteSha != "initial-1.0" &&
            !cleanRemoteSha.equals(cleanLocalSha, ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    fun shouldNotifyForUpdate(context: Context, update: AppUpdateInfo): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val signature = "${update.versionCode}|${update.commitSha}|${update.versionName}"
        val last = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
        return last != signature
    }

    fun markUpdateNotified(context: Context, update: AppUpdateInfo) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val signature = "${update.versionCode}|${update.commitSha}|${update.versionName}"
        prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, signature).apply()
    }

    fun isAllowedUpdateUrl(rawUrl: String): Boolean {
        val parsed = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        val host = parsed.host?.lowercase() ?: return false
        return scheme == "https" && host in ALLOWED_GITHUB_HOSTS
    }

    fun launchUpdateDownload(context: Context, update: AppUpdateInfo) {
        val repo = getConfiguredRepo(context)
        val fallbackUrl = if (isValidRepoSlug(repo)) {
            "https://github.com/$repo/releases/latest"
        } else {
            "https://github.com"
        }
        val targetUrl = update.apkUrl.takeIf { isAllowedUpdateUrl(it) } ?: fallbackUrl
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "No se pudo abrir el navegador para descargar la actualización.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun fetchFromVersionJson(repo: String, branch: String): AppUpdateInfo? {
        val url = "https://raw.githubusercontent.com/$repo/$branch/version.json?t=${System.currentTimeMillis()}"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string() ?: return null
                parseVersionJson(raw, repo)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseVersionJson(rawJson: String, repo: String): AppUpdateInfo? {
        return try {
            val obj = JSONObject(rawJson)
            val versionCode = obj.optInt("versionCode", 0)
            val versionName = obj.optString("versionName", "1.0").trim()
            val commitSha = obj.optString("commitSha", "").trim()
            val mandatory = obj.optBoolean("mandatory", true)
            val rawUrl = obj.optString("apkUrl", "").trim()
            val apkUrl = if (rawUrl.isNotBlank() && !rawUrl.contains("OWNER/REPO") && isAllowedUpdateUrl(rawUrl)) {
                rawUrl
            } else {
                "https://github.com/$repo/releases/latest/download/Huequitas.apk"
            }
            val notes = obj.optString("releaseNotes", "Nueva actualización disponible en GitHub.").trim()
            if (versionCode <= 0 && commitSha.isBlank()) return null
            AppUpdateInfo(
                versionCode = versionCode,
                versionName = versionName,
                commitSha = commitSha,
                mandatory = mandatory,
                apkUrl = apkUrl,
                releaseNotes = notes,
                sourceLabel = "Git ($repo)"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLatestRelease(repo: String): AppUpdateInfo? {
        val url = "https://api.github.com/repos/$repo/releases/latest"
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string() ?: return null
                val obj = JSONObject(raw)
                val tagName = obj.optString("tag_name", "").trim()
                val versionCode = extractVersionCodeFromTag(tagName)
                val body = obj.optString("body", "Nueva versión publicada en GitHub Releases.").trim()
                val assets = obj.optJSONArray("assets")
                var apkUrl = obj.optString("html_url", "https://github.com/$repo/releases/latest")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            val candidateUrl = asset.optString("browser_download_url", "")
                            if (isAllowedUpdateUrl(candidateUrl)) {
                                apkUrl = candidateUrl
                            }
                            break
                        }
                    }
                }
                if (!isAllowedUpdateUrl(apkUrl)) {
                    apkUrl = "https://github.com/$repo/releases/latest"
                }
                if (versionCode <= 0 && tagName.isBlank()) return null
                AppUpdateInfo(
                    versionCode = versionCode,
                    versionName = tagName.removePrefix("v").ifBlank { "actualización" },
                    commitSha = tagName,
                    mandatory = true,
                    apkUrl = apkUrl,
                    releaseNotes = body.take(280),
                    sourceLabel = "GitHub Release ($repo)"
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractVersionCodeFromTag(tag: String): Int {
        val digits = Regex("(\\d+)").findAll(tag).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        return when {
            digits.isEmpty() -> 0
            digits.size == 1 -> digits[0]
            else -> digits[0] * 100 + digits[1]
        }
    }
}
