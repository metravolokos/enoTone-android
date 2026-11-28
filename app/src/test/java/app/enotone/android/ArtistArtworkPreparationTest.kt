package app.enotone.android

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * ADR-0107: the performer-cover pass is the same bounded runner as the album
 * pass, so it must not start before tag indexing finishes. This exercises the
 * generic runner with performer names, not a string-in-source check.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArtistArtworkPreparationTest {
    private val login = StoredWebDavLogin("synthetic@example.test", "synthetic-secret")

    private class FakeArtistPort(var names: List<String> = listOf("Band", "Solo")) :
        ArtworkPreparationPort<String> {
        val prepared = mutableListOf<String>()
        val indexed = mutableSetOf<String>()
        var tagsActive = false

        override suspend fun groups(login: StoredWebDavLogin) = names
        override suspend fun isIndexed(login: StoredWebDavLogin, group: String) = group in indexed
        override suspend fun prepare(login: StoredWebDavLogin, group: String) {
            prepared += group
            indexed += group
        }
        override fun tagsRunning() = tagsActive
        override suspend fun publish(completed: Int, total: Int) = Unit
    }

    @Before fun reset() {
        ArtworkScanRuntime.status.value = ArtworkScanStatus(ArtworkScanState.RUNNING)
    }

    @After fun clear() {
        ArtworkScanRuntime.status.value = ArtworkScanStatus()
    }

    @Test fun artistCoversWaitUntilTagIndexingIsFinished() = runTest {
        val port = FakeArtistPort().apply { tagsActive = true }
        var waits = 0
        val runner = ArtworkPreparationRunner(
            port = port,
            signOutPending = { false },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sleep = {
                if (port.tagsActive) {
                    assertTrue("no performer cover may start during tag indexing", port.prepared.isEmpty())
                    waits++
                    port.tagsActive = false
                }
            },
        )

        assertTrue(runner.run(login))
        assertEquals(1, waits)
        assertEquals(listOf("Band", "Solo"), port.prepared)
        assertEquals(ArtworkScanState.COMPLETE, ArtworkScanRuntime.status.value.state)
    }

    @Test fun alreadyPreparedPerformersAreSkipped() = runTest {
        val port = FakeArtistPort(listOf("Band")).apply { indexed += "Band" }
        val runner = ArtworkPreparationRunner(
            port = port,
            signOutPending = { false },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sleep = {},
        )

        assertTrue(runner.run(login))
        assertTrue(port.prepared.isEmpty())
    }

    @Test fun artistPassOpensOnlyAfterGenuineAlbumCompletion() {
        ArtworkScanRuntime.status.value =
            ArtworkScanStatus(ArtworkScanState.COMPLETE, 3, 3, terminating = true)
        assertTrue(ArtworkScanRuntime.continueAfterComplete())
        assertEquals(ArtworkScanState.RUNNING, ArtworkScanRuntime.status.value.state)

        ArtworkScanRuntime.status.value =
            ArtworkScanStatus(ArtworkScanState.STOPPED, 2, 3, terminating = true)
        assertTrue(!ArtworkScanRuntime.continueAfterComplete())
        assertEquals(ArtworkScanState.STOPPED, ArtworkScanRuntime.status.value.state)

        ArtworkScanRuntime.status.value =
            ArtworkScanStatus(ArtworkScanState.PAUSED, 1, 3, terminating = false)
        assertTrue(!ArtworkScanRuntime.continueAfterComplete())
        assertEquals(ArtworkScanState.PAUSED, ArtworkScanRuntime.status.value.state)
    }
}
