package com.example.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.BuildConfig
import com.example.util.NetworkMonitor
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseAssetDto(
    val name: String = "",
    @Json(name = "browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

interface GitHubReleaseApi {
    @Headers("Accept: application/vnd.github+json")
    @GET("repos/{repo}/releases")
    suspend fun listReleases(
        @Path(value = "repo", encoded = true) repo: String = BuildConfig.UPDATE_REPO,
        @Query("per_page") perPage: Int = 10
    ): List<GitHubReleaseDto>
}

data class SelectedUpdateRelease(
    val buildNumber: Int,
    val apkDownloadUrl: String,
    val assetSizeBytes: Long
)

object UpdateReleaseSelector {
    private val BUILD_TAG_REGEX = Regex("""^build-(\d+)$""")

    fun parseBuildNumber(tagName: String): Int? {
        val match = BUILD_TAG_REGEX.matchEntire(tagName.trim()) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    fun selectLatestApkRelease(
        releases: List<GitHubReleaseDto>,
        currentVersionCode: Int
    ): SelectedUpdateRelease? {
        val highestReleaseWithBuild = releases
            .asSequence()
            .filter { !it.draft }
            .mapNotNull { release ->
                val buildNum = parseBuildNumber(release.tagName) ?: return@mapNotNull null
                buildNum to release
            }
            .maxByOrNull { it.first } ?: return null

        val (buildNum, release) = highestReleaseWithBuild
        if (buildNum <= currentVersionCode) return null

        val apkAsset = release.assets.firstOrNull { asset ->
            asset.name.trim().endsWith(".apk", ignoreCase = true) &&
                asset.browserDownloadUrl.isNotBlank()
        } ?: return null

        return SelectedUpdateRelease(
            buildNumber = buildNum,
            apkDownloadUrl = apkAsset.browserDownloadUrl.trim(),
            assetSizeBytes = apkAsset.size
        )
    }
}

sealed class UpdateCheckState {
    data object Idle : UpdateCheckState()
    data object Checking : UpdateCheckState()
    data object Offline : UpdateCheckState()
    data object UpToDate : UpdateCheckState()
    data class UpdateAvailable(internal val apkDownloadUrl: String) : UpdateCheckState()
    data object Error : UpdateCheckState()
}

sealed class UpdateInstallState {
    data object Idle : UpdateInstallState()
    data class Downloading(val percent: Int) : UpdateInstallState()
    data class ReadyToInstall(val apkFilePath: String) : UpdateInstallState()
    data object Incompatible : UpdateInstallState()
    data object Failed : UpdateInstallState()
    data object PermissionRequired : UpdateInstallState()
}

class UpdaterRepository(
    private val api: GitHubReleaseApi,
    private val networkMonitor: NetworkMonitor,
    private val downloadClient: OkHttpClient = defaultDownloadClient()
) {
    private var cachedResult: UpdateCheckState? = null
    private var cachedAtMs: Long = 0L

    suspend fun checkForUpdate(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        forceRefresh: Boolean = false
    ): UpdateCheckState = withContext(Dispatchers.IO) {
        if (!networkMonitor.isOnline.value) return@withContext UpdateCheckState.Offline

        val now = System.currentTimeMillis()
        val cached = cachedResult
        if (!forceRefresh && cached != null && (now - cachedAtMs) < CACHE_TTL_MS) {
            return@withContext cached
        }

        try {
            val releases = api.listReleases(repo = BuildConfig.UPDATE_REPO, perPage = 10)
            val selected = UpdateReleaseSelector.selectLatestApkRelease(releases, currentVersionCode)
            val result = if (selected != null) {
                UpdateCheckState.UpdateAvailable(apkDownloadUrl = selected.apkDownloadUrl)
            } else {
                UpdateCheckState.UpToDate
            }
            cachedResult = result
            cachedAtMs = System.currentTimeMillis()
            result
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            UpdateCheckState.Error
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        apkDownloadUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!networkMonitor.isOnline.value) {
            return@withContext Result.failure(IllegalStateException("OFFLINE"))
        }

        val dir = updatesDirectory(context)
        val tempFile = File(dir, UPDATE_APK_TEMP_NAME)
        val targetFile = File(dir, UPDATE_APK_FILE_NAME)

        try {
            if (tempFile.exists()) tempFile.delete()
            val request = Request.Builder()
                .url(apkDownloadUrl)
                .header("Accept", "application/octet-stream")
                .build()

            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP_${response.code}"))
                }
                val body = response.body ?: return@withContext Result.failure(IllegalStateException("EMPTY_BODY"))
                val totalBytes = body.contentLength()
                val buffer = ByteArray(16 * 1024)
                var downloadedBytes = 0L
                var lastPercent = -1

                onProgress(0)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                val percent = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        output.fd.sync()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }

    fun verifyDownloadedApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() <= 0L) return false
        return runCatching {
            val pm = context.packageManager
            val archiveInfo = getPackageArchiveInfoCompat(pm, apkFile.absolutePath) ?: return false
            if (archiveInfo.packageName != context.packageName) return false

            val installedInfo = getInstalledPackageInfoCompat(pm, context.packageName) ?: return false
            val archiveVersion = PackageInfoCompat.getLongVersionCode(archiveInfo)
            val installedVersion = PackageInfoCompat.getLongVersionCode(installedInfo)
            if (archiveVersion <= installedVersion) return false

            val archiveSigners = extractSignerDigests(archiveInfo)
            val installedSigners = extractSignerDigests(installedInfo)
            archiveSigners.isNotEmpty() && archiveSigners == installedSigners
        }.getOrDefault(false)
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun findVerifiedCachedApk(context: Context): File? {
        val file = File(updatesDirectory(context), UPDATE_APK_FILE_NAME)
        if (!file.exists()) return null
        return if (verifyDownloadedApk(context, file)) {
            file
        } else {
            file.delete()
            null
        }
    }

    suspend fun cleanupStaleUpdates(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!dir.exists()) return@withContext
        val pm = context.packageManager
        val installedVersion = runCatching {
            getInstalledPackageInfoCompat(pm, context.packageName)
                ?.let { PackageInfoCompat.getLongVersionCode(it) }
                ?: BuildConfig.VERSION_CODE.toLong()
        }.getOrDefault(BuildConfig.VERSION_CODE.toLong())

        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            if (file.name == UPDATE_APK_TEMP_NAME) {
                file.delete()
                return@forEach
            }
            val archiveVersion = runCatching {
                getPackageArchiveInfoCompat(pm, file.absolutePath)
                    ?.let { PackageInfoCompat.getLongVersionCode(it) }
            }.getOrNull()
            if (archiveVersion == null || archiveVersion <= installedVersion) {
                file.delete()
            }
        }
    }

    private fun updatesDirectory(context: Context): File {
        return File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
    }

    @Suppress("DEPRECATION")
    private fun getPackageArchiveInfoCompat(pm: PackageManager, archivePath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                archivePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfoCompat(pm: PackageManager, packageName: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                info.signatures
            }
        } else {
            info.signatures
        } ?: return emptySet()

        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    companion object {
        const val CACHE_TTL_MS = 10L * 60L * 1000L
        const val SILENT_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
        private const val UPDATES_DIR_NAME = "updates"
        private const val UPDATE_APK_FILE_NAME = "MusicPro-update.apk"
        private const val UPDATE_APK_TEMP_NAME = "MusicPro-update.apk.tmp"

        private fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
