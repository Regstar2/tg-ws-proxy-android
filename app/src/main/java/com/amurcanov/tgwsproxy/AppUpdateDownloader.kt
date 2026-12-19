package com.amurcanov.tgwsproxy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

private const val MAX_UPDATE_BYTES = 100L * 1024L * 1024L
private const val MAX_CHECKSUM_BYTES = 4096
internal const val UPDATE_STAGE_PREFIX = "release-"
internal const val UPDATE_STAGE_SUFFIX = ".apk.part"

internal enum class UpdateDownloadFailure {
    CACHE,
    SPACE,
    INTERRUPTED,
}

internal class UpdateDownloadFailureException(
    val failure: UpdateDownloadFailure,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** The installer supplies only official connections and verifies the Android APK before handoff. */
internal class AppUpdateDownloader(
    private val directory: File,
    private val openConnection: (String) -> HttpURLConnection,
    private val verifySignedPackage: (File) -> Unit,
    private val usableSpace: (File) -> Long = { it.usableSpace },
) {
    private val downloadMutex = Mutex()
    private val verifiedFile: File get() = File(directory, "release.apk")

    suspend fun download(
        selection: AppUpdateAssetSelection,
        onProgress: suspend (Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        // Startup and Updates share this downloader. A rejected second request must not
        // change the active download or the previously verified file.
        if (!downloadMutex.tryLock()) {
            throw UpdateInstallException("Update download is already in progress")
        }
        try {
            coroutineContext.ensureActive()
            val staged = stage(selection.apk.size)
            try {
                val expectedHash = resolveExpectedSha256(selection)
                val actualHash = downloadApk(selection.apk, staged, onProgress)
                coroutineContext.ensureActive()
                if (actualHash != expectedHash) throw UpdateInstallException("APK SHA-256 mismatch")
                verifySignedPackage(staged)
                coroutineContext.ensureActive()
                val target = verifiedFile
                // Keep the previous verified file through failed retries. Only publish
                // this attempt after both existing verification gates have passed.
                cacheIo("Unable to finalize verified APK in update cache") {
                    Files.move(staged.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                }
                target
            } finally {
                staged.delete()
            }
        } catch (error: IOException) {
            coroutineContext.ensureActive()
            throw error
        } finally {
            downloadMutex.unlock()
        }
    }

    private fun stage(expectedBytes: Long): File {
        if (expectedBytes !in 1..MAX_UPDATE_BYTES) {
            throw UpdateInstallException("Unexpected release APK size")
        }
        return cacheIo("Unable to write the update cache") {
            if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
                throw IOException("Update cache path is not a directory")
            }
            if (usableSpace(directory) < expectedBytes) {
                throw UpdateDownloadFailureException(
                    UpdateDownloadFailure.SPACE,
                    "Not enough space for the update APK",
                )
            }
            File.createTempFile(UPDATE_STAGE_PREFIX, UPDATE_STAGE_SUFFIX, directory)
        }
    }

    private suspend fun resolveExpectedSha256(selection: AppUpdateAssetSelection): String {
        val officialChecksum = selection.checksum?.let { asset ->
            val rawBytes = downloadBytes(asset.downloadUrl)
            asset.digest?.let { metadata ->
                val expected = metadata.takeIf {
                    it.matches(Regex("^sha256:[0-9a-fA-F]{64}$"))
                }?.substringAfter(':')?.lowercase()
                    ?: throw UpdateInstallException("Invalid checksum asset digest")
                if (sha256(rawBytes) != expected) {
                    throw UpdateInstallException("Checksum asset digest mismatch")
                }
            }
            AppUpdateAssetSelector.parseChecksum(
                String(rawBytes, Charsets.US_ASCII), selection.apk.name,
            )
                ?: throw UpdateInstallException("Invalid release checksum")
        }
        val expectedHash = selection.metadataSha256 ?: officialChecksum
            ?: throw UpdateInstallException("Missing official SHA-256")
        if (officialChecksum != null && selection.metadataSha256 != null &&
            officialChecksum != selection.metadataSha256
        ) throw UpdateInstallException("Release checksum disagreement")
        return expectedHash
    }

    private suspend fun downloadApk(
        apk: GitHubReleaseAsset,
        destination: File,
        onProgress: suspend (Long, Long) -> Unit,
    ): String = transferIo {
        coroutineContext.ensureActive()
        val digest = MessageDigest.getInstance("SHA-256")
        val response = openConnection(apk.downloadUrl)
        try {
            coroutineContext.ensureActive()
            if (response.responseCode != HttpURLConnection.HTTP_OK) {
                throw UpdateInstallException("APK download HTTP " + response.responseCode)
            }
            val length = response.contentLengthLong
            val mime = response.contentType?.substringBefore(';')?.trim()?.lowercase()
            if (mime !in setOf("application/octet-stream", "application/vnd.android.package-archive")) {
                throw UpdateInstallException("Unexpected APK MIME type")
            }
            if (length > MAX_UPDATE_BYTES || (length >= 0 && length != apk.size)) {
                throw UpdateInstallException("Unexpected APK content length")
            }
            val buffer = ByteArray(32 * 1024)
            var received = 0L
            response.inputStream.use { input ->
                cacheIo("Unable to write the update cache") {
                    destination.outputStream().buffered().use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = transferIo { input.read(buffer) }
                            coroutineContext.ensureActive()
                            if (count == -1) break
                            received += count
                            if (received > MAX_UPDATE_BYTES || received > apk.size) {
                                throw UpdateInstallException("APK size limit exceeded")
                            }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            onProgress(received, apk.size)
                        }
                    }
                }
            }
            if (received != apk.size) throw UpdateDownloadFailureException(
                UpdateDownloadFailure.INTERRUPTED,
                "Incomplete APK",
            )
            digest.digest().toHex()
        } finally {
            response.disconnect()
        }
    }

    private suspend fun downloadBytes(url: String): ByteArray = transferIo {
        coroutineContext.ensureActive()
        val connection = openConnection(url)
        try {
            coroutineContext.ensureActive()
            if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                connection.contentLengthLong > MAX_CHECKSUM_BYTES
            ) throw UpdateInstallException("Checksum download failed")
            connection.inputStream.use { input ->
                val bytes = ByteArray(MAX_CHECKSUM_BYTES + 1)
                var total = 0
                while (total < bytes.size) {
                    coroutineContext.ensureActive()
                    val count = input.read(bytes, total, bytes.size - total)
                    coroutineContext.ensureActive()
                    if (count < 0) break
                    total += count
                }
                if (total > MAX_CHECKSUM_BYTES) throw UpdateInstallException("Checksum too large")
                bytes.copyOf(total)
            }
        } finally {
            connection.disconnect()
        }
    }

    private inline fun <T> cacheIo(message: String, block: () -> T): T = try {
        block()
    } catch (error: IOException) {
        if (error is UpdateInstallException || error is UpdateDownloadFailureException) throw error
        throw UpdateDownloadFailureException(UpdateDownloadFailure.CACHE, message, error)
    } catch (error: SecurityException) {
        throw UpdateDownloadFailureException(UpdateDownloadFailure.CACHE, message, error)
    }

    private inline fun <T> transferIo(block: () -> T): T = try {
        block()
    } catch (error: IOException) {
        if (error is UpdateInstallException || error is UpdateDownloadFailureException) throw error
        throw UpdateDownloadFailureException(
            UpdateDownloadFailure.INTERRUPTED,
            "Update download was interrupted",
            error,
        )
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
