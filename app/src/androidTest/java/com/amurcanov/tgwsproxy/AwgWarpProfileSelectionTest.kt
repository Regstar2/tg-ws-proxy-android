package com.amurcanov.tgwsproxy

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AwgWarpProfileSelectionTest {
    private lateinit var directory: File
    private lateinit var context: Context

    @Before
    fun isolatedStorage() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        directory = Files.createTempDirectory(target.cacheDir.toPath(), "warp-profile-selection-").toFile()
        context = object : ContextWrapper(target) {
            override fun getFilesDir(): File = directory
        }
    }

    @After
    fun removeFixture() {
        if (::directory.isInitialized) directory.deleteRecursively()
    }

    @Test
    fun firstCreatedProfileIsSelectedAndSurvivesARepositoryReload() {
        val repository = AwgWarpProfileRepository(context)
        assertNull(repository.selectedProfileId())
        val first = repository.saveProfile("First", AwgWarpProfileSource.CONSUMER_WARP, config).getOrThrow()
        val reloaded = AwgWarpProfileRepository(context)
        assertEquals(first.id, reloaded.selectedProfileId())
        assertEquals(first.id, reloaded.configPath()?.let { File(it).parentFile?.name })
        assertEquals(listOf(first.id), reloaded.listProfiles().filter { it.selected }.map { it.metadata.id })
    }

    @Test
    fun firstImportSelectsButLaterImportsDoNotReplaceAnExplicitChoice() {
        val uri = fixtureUri()
        AwgWarpConfigStore.importConfig(context, uri).getOrThrow()
        val repository = AwgWarpProfileRepository(context)
        val first = repository.listProfiles().single().metadata
        assertEquals(first.id, repository.selectedProfileId())
        val second = repository.importProfile(uri, "Second").getOrThrow()
        assertEquals(first.id, repository.selectedProfileId())
        repository.selectProfile(second.id).getOrThrow()
        AwgWarpConfigStore.importConfig(context, uri).getOrThrow()
        assertEquals(3, repository.listProfiles().size)
        assertEquals(second.id, repository.selectedProfileId())
    }

    @Test
    fun deleteDoesNotSelectAnotherStoredProfileAndEmptyStorageCanSelectAgain() {
        val repository = AwgWarpProfileRepository(context)
        val first = repository.saveProfile("First", AwgWarpProfileSource.CONSUMER_WARP, config).getOrThrow()
        val second = repository.saveProfile("Second", AwgWarpProfileSource.CONSUMER_WARP, config).getOrThrow()
        repository.deleteProfile(first.id).getOrThrow()
        assertNull(repository.selectedProfileId())
        val third = repository.saveProfile("Third", AwgWarpProfileSource.CONSUMER_WARP, config).getOrThrow()
        assertNull(repository.selectedProfileId())
        repository.deleteProfile(second.id).getOrThrow()
        repository.deleteProfile(third.id).getOrThrow()
        val fresh = repository.saveProfile("Fresh", AwgWarpProfileSource.IMPORTED, config).getOrThrow()
        assertEquals(fresh.id, repository.selectedProfileId())
    }

    @Test
    fun rejectedImportLeavesSelectionAndStorageEmpty() {
        val repository = AwgWarpProfileRepository(context)
        val uri = Uri.fromFile(File(directory, "bad.conf").apply { writeText("invalid fixture") })
        assertTrue(repository.importProfile(uri, "Broken").isFailure)
        assertNull(repository.selectedProfileId())
        assertTrue(repository.listProfiles().isEmpty())
    }

    @Test
    fun concurrentFirstSavesProduceOnePersistentSelection() {
        val firstRepository = AwgWarpProfileRepository(context)
        val secondRepository = AwgWarpProfileRepository(context)
        val start = CountDownLatch(1)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val names = listOf(firstRepository, secondRepository).mapIndexed { index, repository ->
                workers.submit<String> {
                    check(start.await(5, TimeUnit.SECONDS))
                    repository.saveProfile("Profile $index", AwgWarpProfileSource.IMPORTED, config).getOrThrow().id
                }
            }
            start.countDown()
            val savedIds = names.map { it.get(10, TimeUnit.SECONDS) }.toSet()
            val reloaded = AwgWarpProfileRepository(context)
            val summaries = reloaded.listProfiles()
            assertEquals(2, summaries.size)
            assertEquals(savedIds, summaries.map { it.metadata.id }.toSet())
            assertEquals(reloaded.selectedProfileId(), summaries.single { it.selected }.metadata.id)
        } finally {
            workers.shutdownNow()
        }
    }

    private fun fixtureUri(): Uri = Uri.fromFile(File(directory, "example.conf").apply { writeText(config) })

    // Inert, public fixtures and RFC 5737 endpoints. No tunnel is created by these tests.
    private val config = """
        [Interface]
        PrivateKey = AgICAgICAgICAgICAgICAgICAgICAgICAgICAgICAgI=
        Address = 192.0.2.2/32
        MTU = 1280
        [Peer]
        PublicKey = AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=
        Endpoint = 192.0.2.1:51820
        AllowedIPs = 192.0.2.0/24
    """.trimIndent()
}
