package com.amurcanov.tgwsproxy

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.android.apksig.ApkVerifier
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val MAX_REDIRECTS = 5
private const val APK_MIME = "application/vnd.android.package-archive"

class UpdateInstallException(message: String) : IOException(message)

/** Never pass an APK to Android until its hash, signature and identity pass validation. */
class AppUpdateInstaller(private val context: Context) {
    private val directory: File get() = File(context.cacheDir, "verified-updates")
    private val verifiedFile: File get() = File(directory, "release.apk")
    private val downloader = AppUpdateDownloader(directory, ::openVerifiedConnection, ::verifySignedPackage)

    init {
        // Never reuse APKs left from an earlier process or release.
        discardPreviousProcessFiles()
    }

    suspend fun download(
        release: GitHubReleaseInfo,
        onProgress: suspend (Long, Long) -> Unit,
    ): File {
        val selection = AppUpdateAssetSelector.select(release, Build.SUPPORTED_ABIS.orEmpty().toList())
            ?: throw UpdateInstallException("No verifiable official APK for this release")
        return downloader.download(selection, onProgress)
    }

    @Suppress("DEPRECATION")
    private fun verifySignedPackage(file: File) {
        val result = ApkVerifier.Builder(file)
            .setMinCheckedPlatformVersion(Build.VERSION.SDK_INT)
            .build()
            .verify()
        if (!result.isVerified || result.signerCertificates.isEmpty()) {
            throw UpdateInstallException("APK signature validation failed")
        }
        val pm = context.packageManager
        val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, signingFlags)
            ?: throw UpdateInstallException("Invalid APK metadata")
        if (archive.packageName != context.packageName) {
            throw UpdateInstallException("APK belongs to another package")
        }
        val installed = pm.getPackageInfo(context.packageName, signingFlags)
        val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installed.longVersionCode
        } else installed.versionCode.toLong()
        val candidateCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else archive.versionCode.toLong()
        if (candidateCode <= installedCode) {
            throw UpdateInstallException("APK versionCode is not newer")
        }
        if ((archive.applicationInfo?.minSdkVersion ?: Int.MAX_VALUE) > Build.VERSION.SDK_INT) {
            throw UpdateInstallException("APK requires newer Android")
        }
        if (!AppUpdateApkAbi.isCompatible(file, Build.SUPPORTED_ABIS.toList())) {
            throw UpdateInstallException("APK native libraries are incompatible or incomplete")
        }
        val installedSigners = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installed.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else installed.signatures?.toList().orEmpty()
        val trusted = installedSigners.map { sha256(it.toByteArray()) }.toSet()
        val candidate = result.signerCertificates.map { sha256(it.encoded) }.toSet()
        if (trusted.isEmpty() || trusted != candidate) {
            // Key rotation is deliberately rejected until validated lineage support is added.
            throw UpdateInstallException("APK signer differs from installed application")
        }
    }

    fun installIntent(file: File): Intent {
        if (file.canonicalFile != verifiedFile.canonicalFile || !file.isFile) {
            throw UpdateInstallException("No verified update APK")
        }
        val uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun discardPreviousProcessFiles() {
        directory.listFiles { file ->
            file.isFile && (file.name == "release.apk.part" ||
                (file.name.startsWith(UPDATE_STAGE_PREFIX) && file.name.endsWith(UPDATE_STAGE_SUFFIX)))
        }?.forEach { it.delete() }
        verifiedFile.delete()
    }

    private fun openVerifiedConnection(url: String): HttpURLConnection {
        var target = URL(url)
        repeat(MAX_REDIRECTS + 1) { redirects ->
            if (target.protocol != "https" || target.host.lowercase() !in TRUSTED_HOSTS ||
                target.userInfo != null || target.port !in setOf(-1, 443)
            ) throw UpdateInstallException("Untrusted download URL")
            val connection = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "tg-ws-proxy-android-update")
            }
            val status = try { connection.responseCode } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
            if (status !in setOf(301, 302, 303, 307, 308)) return connection
            val location = connection.getHeaderField("Location")
                ?: throw UpdateInstallException("Redirect without Location")
            val next = URL(target, location)
            connection.disconnect()
            if (redirects == MAX_REDIRECTS) throw UpdateInstallException("Too many redirects")
            target = next
        }
        throw UpdateInstallException("Unable to follow redirects")
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it)
        }

    companion object {
        private val TRUSTED_HOSTS = setOf(
            "github.com",
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com",
            "github-releases.githubusercontent.com",
        )
    }
}

/**
 * Owns one installer for this process. The constructor clears files left from
 * an older process, so recreating it during a same-process UI handoff would
 * otherwise delete an APK the startup flow has already verified.
 */
internal object AppUpdateInstallerStore {
    @Volatile private var instance: AppUpdateInstaller? = null

    fun get(context: Context): AppUpdateInstaller =
        instance ?: synchronized(this) {
            instance ?: AppUpdateInstaller(context.applicationContext).also { instance = it }
        }
}
