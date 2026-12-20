package com.amurcanov.tgwsproxy

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProxyStartupWakeLockTest {
    @Test
    fun startupAcquiresOnlyDuringNativeStartAndReleasesWhenReady() {
        val fixture = Fixture()
        assertTrue(fixture.handles.isEmpty())

        val result = fixture.policy.duringStartup {
            assertTrue(fixture.handles.single().held)
            assertEquals(10_000L, fixture.handles.single().timeoutMs)
            "frontend ready"
        }

        assertEquals("frontend ready", result)
        assertFalse(fixture.handles.single().held)
        assertEquals(1, fixture.handles.single().releaseCount)
    }

    @Test
    fun hangingStartupExpiresWithoutPeriodicRenewal() {
        val fixture = Fixture()
        fixture.policy.duringStartup {
            val lease = fixture.handles.single()
            fixture.nowMs = 9_999
            assertTrue(lease.held)
            fixture.nowMs = 10_000
            assertFalse(lease.held)
            fixture.policy.duringStartup {
                assertFalse(lease.held)
            }
            assertEquals(1, fixture.handles.size)
            assertEquals(1, lease.acquireCount)
        }
        fixture.policy.duringStartup {
            assertTrue(fixture.handles.last().held)
        }
        assertEquals(2, fixture.handles.size)
        assertFalse(fixture.handles.last().held)
    }

    @Test
    fun frontendFailureReleasesAndPreservesOriginalError() {
        val fixture = Fixture()
        val failure = IllegalArgumentException("native start failed")

        try {
            fixture.policy.duringStartup<Unit> { throw failure }
            fail("Expected the original frontend error")
        } catch (error: IllegalArgumentException) {
            assertSame(failure, error)
        }

        assertFalse(fixture.handles.single().held)
        assertEquals(1, fixture.handles.single().releaseCount)
    }

    @Test
    fun stopDoesNotAcquireAndLateCompletionDoesNotReleaseRestartLease() {
        val fixture = Fixture()
        fixture.policy.releaseCurrent()
        assertTrue(fixture.handles.isEmpty())
        val workers = Executors.newSingleThreadExecutor()
        val entered = CountDownLatch(1)
        val finish = CountDownLatch(1)
        try {
            val initial = workers.submit {
                fixture.policy.duringStartup {
                    entered.countDown()
                    check(finish.await(5, TimeUnit.SECONDS))
                }
            }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val old = fixture.handles.single()

            fixture.policy.releaseCurrent()
            assertFalse(old.held)
            fixture.policy.duringStartup {
                val next = fixture.handles.last()
                assertTrue(next.held)
                finish.countDown()
                initial.get(5, TimeUnit.SECONDS)
                assertTrue(next.held)
                assertEquals(1, old.releaseCount)
            }

            val next = fixture.handles.last()
            assertFalse(next.held)
            assertEquals(1, next.releaseCount)
        } finally {
            finish.countDown()
            workers.shutdownNow()
        }
    }

    @Test
    fun destroyReleasesAndDisallowsSubsequentAcquisition() {
        val fixture = Fixture()
        fixture.policy.duringStartup {
            val lease = fixture.handles.single()
            assertTrue(lease.held)
            fixture.policy.close()
            assertFalse(lease.held)
            fixture.policy.close()
        }
        assertEquals(7, fixture.policy.duringStartup { 7 })
        assertEquals(1, fixture.handles.size)
        assertEquals(1, fixture.handles.single().releaseCount)
    }

    @Test
    fun missingPowerServiceOrDeniedAcquisitionDoesNotPreventNativeStart() {
        val unavailable = ProxyStartupWakeLock(createHandle = { null })
        assertEquals("started", unavailable.duringStartup { "started" })
        val fixture = Fixture(failAcquire = true)

        assertEquals("started", fixture.policy.duringStartup { "started" })

        assertEquals(1, fixture.errors.size)
        assertTrue(fixture.errors.single() is SecurityException)
        assertFalse(fixture.handles.single().held)
        assertEquals(1, fixture.handles.single().releaseCount)
    }

    @Test
    fun failureCreatingOrReleasingPlatformLockDoesNotMaskNativeResult() {
        val unavailable = ProxyStartupWakeLock(createHandle = { throw IllegalStateException() })
        assertEquals("started", unavailable.duringStartup { "started" })
        val fixture = Fixture(failRelease = true)

        assertEquals("started", fixture.policy.duringStartup { "started" })
        assertEquals(1, fixture.errors.size)
        assertEquals(1, fixture.handles.single().releaseCount)
    }

    private class Fixture(
        private val failAcquire: Boolean = false,
        private val failRelease: Boolean = false,
    ) {
        var nowMs = 0L
        val handles = mutableListOf<FakeHandle>()
        val errors = mutableListOf<RuntimeException>()
        val policy = ProxyStartupWakeLock(
            createHandle = { FakeHandle().also(handles::add) },
            onFailure = { errors.add(it) },
        )

        inner class FakeHandle : ProxyStartupWakeLock.Handle {
            var timeoutMs = 0L
            var acquireCount = 0
            var releaseCount = 0
            private var expiryMs: Long? = null
            val held: Boolean get() = expiryMs?.let { nowMs < it } ?: false

            override fun acquire(timeoutMs: Long) {
                this.timeoutMs = timeoutMs
                acquireCount++
                expiryMs = nowMs + timeoutMs
                if (failAcquire) throw SecurityException()
            }

            override fun release() {
                releaseCount++
                expiryMs = null
                if (failRelease) throw IllegalStateException()
            }
        }
    }
}
