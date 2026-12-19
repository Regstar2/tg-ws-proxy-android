package com.amurcanov.tgwsproxy

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.ArrayDeque

class AppUpdateDownloadResilienceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun invalidCacheDirectoryFailsBeforeAnyHttpRequest() {
        val nonDirectory = folder.newFile("occupied")
        nonDirectory.writeText("leave this alone")
        val response = response()
        val fixture = Fixture(nonDirectory, responses = listOf(response))

        val failure = assertThrows(IOException::class.java) {
            runBlocking { fixture.download() }
        }

        assertEquals(UpdateDownloadFailure.CACHE, (failure as UpdateDownloadFailureException).failure)
        assertEquals(0, fixture.requests)
        assertEquals("leave this alone", nonDirectory.readText())
    }

    @Test fun knownInsufficientSpaceFailsBeforeEvenTheChecksumRequest() {
        val dir = folder.newFolder("updates")
        val fixture = Fixture(dir, available = payload.size.toLong() - 1, responses = listOf(response()))
        val selection = selection().copy(checksum = GitHubReleaseAsset(
            "payload.apk.sha256", "https://github.com/test/checksum", 80L, "text/plain", null,
        ))

        val failure = assertThrows(IOException::class.java) {
            runBlocking { fixture.download(selection) }
        }

        assertEquals(UpdateDownloadFailure.SPACE, (failure as UpdateDownloadFailureException).failure)
        assertEquals(0, fixture.requests)
        assertEquals(0, dir.listFiles()?.size)
    }

    @Test fun interruptedReadPreservesPriorFilesAndRetryVerifiesNewBytes() {
        val dir = folder.newFolder("updates")
        val prior = File(dir, "release.apk").apply { writeText("prior verified") }
        val unrelated = File(dir, "other-request.apk.part").apply { writeText("someone else") }
        val expectedBytes = payload.copyOfRange(0, 3)
        val broken = object : ByteArrayInputStream(expectedBytes) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                return super.read(b, off, len).also { if (it == -1) throw IOException("offline fixture read stopped") }
            }
        }
        val first = response(broken)
        val second = response()
        val fixture = Fixture(dir, responses = listOf(first, second))
        val progress = mutableListOf<Long>()

        val failure = assertThrows(IOException::class.java) {
            runBlocking { fixture.download(onProgress = { received, _ -> progress += received }) }
        }
        assertEquals(UpdateDownloadFailure.INTERRUPTED, (failure as UpdateDownloadFailureException).failure)
        assertEquals(listOf(3L), progress)
        assertEquals(0, fixture.verifications)
        assertTrue(first.disconnected)
        assertEquals("prior verified", prior.readText())
        assertEquals("someone else", unrelated.readText())
        assertEquals(setOf(prior.name, unrelated.name), dir.list()!!.toSet())

        val apk = runBlocking { fixture.download() }
        assertEquals(prior.canonicalFile, apk.canonicalFile)
        assertArrayEquals(payload, apk.readBytes())
        assertEquals(1, fixture.verifications)
        assertEquals(2, fixture.requests)
        assertTrue(second.disconnected)
        assertEquals(setOf(prior.name, unrelated.name), dir.list()!!.toSet())
    }

    @Test fun earlyEofCannotReachVerifierOrLeaveAnApk() {
        val dir = folder.newFolder("updates")
        val first = response(ByteArrayInputStream(payload.copyOfRange(0, 3)))
        val fixture = Fixture(dir, responses = listOf(first))
        val failure = assertThrows(IOException::class.java) { runBlocking { fixture.download() } }

        assertEquals(UpdateDownloadFailure.INTERRUPTED, (failure as UpdateDownloadFailureException).failure)
        assertEquals(0, fixture.verifications)
        assertTrue(first.disconnected)
        assertEquals(0, dir.listFiles()?.size)
    }

    @Test fun cancelDuringProgressClosesPartialAndNextAttemptCanRun() = runBlocking {
        withTimeout(10_000) {
            val dir = folder.newFolder("updates")
            val unrelated = File(dir, "other-request.apk.part").apply { writeText("someone else") }
            val first = response()
            val fixture = Fixture(dir, responses = listOf(first, response()))
            val started = CompletableDeferred<Unit>()
            val attempt = async { fixture.download(onProgress = { _, _ ->
                started.complete(Unit)
                awaitCancellation()
            }) }
            started.await()
            attempt.cancel()
            try {
                attempt.await()
                fail("Cancelled download returned an APK")
            } catch (_: CancellationException) {
                // Cancellation must remain cancellation, not generic failure.
            }
            assertEquals(0, fixture.verifications)
            assertTrue(first.disconnected)
            assertEquals(setOf(unrelated.name), dir.list()!!.toSet())

            val apk = fixture.download()
            assertArrayEquals(payload, apk.readBytes())
            assertEquals(1, fixture.verifications)
        }
    }

    @Test fun cancellationDuringVerificationCannotPublishStagedBytes() = runBlocking {
        withTimeout(10_000) {
            val dir = folder.newFolder("updates")
            val reached = CompletableDeferred<Unit>()
            val release = java.util.concurrent.CountDownLatch(1)
            val previous = File(dir, "release.apk").apply { writeText("prior verified") }
            val fixture = Fixture(dir, responses = listOf(response()), verify = {
                reached.complete(Unit)
                check(release.await(5L, java.util.concurrent.TimeUnit.SECONDS))
            })
            val attempt = async { fixture.download() }
            try {
                reached.await()
                attempt.cancel()
            } finally {
                release.countDown()
            }
            try {
                attempt.await()
                fail("Cancelled verification returned an APK")
            } catch (_: CancellationException) {
                // A concurrent cancellation after hashing must not publish the staged bytes.
            }
            assertEquals("prior verified", previous.readText())
            assertEquals(1, fixture.verifications)
            assertEquals(setOf(previous.name), dir.list()!!.toSet())
        }
    }

    @Test fun failedHashDoesNotTouchPriorApkOrCallVerifier() {
        val dir = folder.newFolder("updates")
        val prior = File(dir, "release.apk").apply { writeText("prior verified") }
        val fixture = Fixture(dir, responses = listOf(response()))

        val failure = assertThrows(IOException::class.java) {
            runBlocking { fixture.download(selection().copy(metadataSha256 = "0".repeat(64))) }
        }

        assertTrue(failure.message.orEmpty(), failure.message.orEmpty().contains("APK SHA-256 mismatch"))
        assertEquals(0, fixture.verifications)
        assertEquals("prior verified", prior.readText())
        assertEquals(setOf(prior.name), dir.list()!!.toSet())
    }

    @Test fun verifierRejectionPreservesPriorApkAndCleansStaging() {
        val dir = folder.newFolder("updates")
        val prior = File(dir, "release.apk").apply { writeText("prior verified") }
        val fixture = Fixture(dir, responses = listOf(response()), verify = {
            throw UpdateInstallException("APK signature validation failed")
        })
        val failure = assertThrows(UpdateInstallException::class.java) {
            runBlocking { fixture.download() }
        }

        assertEquals("APK signature validation failed", failure.message)
        assertEquals(1, fixture.verifications)
        assertEquals("prior verified", prior.readText())
        assertEquals(setOf(prior.name), dir.list()!!.toSet())
    }

    @Test fun simultaneousRequestDoesNotTouchActiveStaging() = runBlocking {
        withTimeout(10_000) {
            val dir = folder.newFolder("updates")
            val fixture = Fixture(dir, responses = listOf(response()))
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            val active = async { fixture.download(onProgress = { _, _ ->
                started.complete(Unit)
                finish.await()
            }) }
            started.await()
            val activeFiles = dir.list()!!.toSet()
            assertEquals(1, activeFiles.size)
            try {
                fixture.download()
                fail("Duplicate request started another transfer")
            } catch (failure: UpdateInstallException) {
                assertEquals("Update download is already in progress", failure.message)
            }
            assertEquals(activeFiles, dir.list()!!.toSet())
            assertEquals(1, fixture.requests)
            finish.complete(Unit)
            assertArrayEquals(payload, active.await().readBytes())
            assertEquals(1, fixture.verifications)
            assertEquals(setOf("release.apk"), dir.list()!!.toSet())
        }
    }

    private class Fixture(
        dir: File,
        available: Long = Long.MAX_VALUE,
        responses: List<FakeHttp>,
        verify: () -> Unit = {},
    ) {
        var requests = 0
            private set
        var verifications = 0
            private set
        private val queued = ArrayDeque(responses)
        private val downloader = AppUpdateDownloader(
            directory = dir,
            openConnection = {
                requests++
                queued.removeFirst()
            },
            verifySignedPackage = { staged ->
                assertArrayEquals(payload, staged.readBytes())
                verifications++
                verify()
            },
            usableSpace = { available },
        )
        suspend fun download(
            selected: AppUpdateAssetSelection = selection(),
            onProgress: suspend (Long, Long) -> Unit = { _, _ -> },
        ) = downloader.download(selected, onProgress)
    }

    private class FakeHttp(private val input: InputStream) :
        HttpURLConnection(URL("https://github.com/test/payload.apk")) {
        var disconnected = false
            private set
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = HTTP_OK
        override fun getContentType() = "application/vnd.android.package-archive"
        override fun getContentLengthLong() = payload.size.toLong()
        override fun getInputStream() = input
    }

    companion object {
        private val payload = "offline synthetic apk bytes".toByteArray(Charsets.UTF_8)
        private fun response(input: InputStream = ByteArrayInputStream(payload)) = FakeHttp(input)
        private fun selection(): AppUpdateAssetSelection {
            val sha256 = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") {
                "%02x".format(it)
            }
            return AppUpdateAssetSelection(
                GitHubReleaseAsset(
                    "payload.apk", "https://github.com/test/payload.apk",
                    payload.size.toLong(), "application/vnd.android.package-archive", null,
                ),
                null,
                sha256,
            )
        }
    }
}
