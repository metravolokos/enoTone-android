package app.enotone.android

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.enotone.library.ArtistCoverNames
import app.enotone.library.ArtistCoverRegistry
import app.enotone.network.ArtistCoverFetchResult
import app.enotone.network.RemoteArtistCoverFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtistArtworkRepositoryTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val credentials = CredentialsProvider {
        StoredWebDavLogin("synthetic@example.test", "synthetic-secret")
    }
    private lateinit var directory: File
    private lateinit var registry: ArtistCoverRegistry

    // A real 1x1 PNG. The file is named `.jpg` to prove decoding is byte-driven.
    private val png = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
    )

    @Before
    fun clean() {
        directory = File(application.filesDir, ARTIST_ARTWORK_DIRECTORY).apply { deleteRecursively() }
        registry = ArtistCoverRegistry(directory)
        // The RAM cache is process-wide; every test starts from an empty one.
        ArtistArtworkRepository(application, credentials, registry).clearMemoryForTest()
    }

    private fun seed(
        name: String = "Band",
        fileName: String = "Band.jpg",
        size: Long? = png.size.toLong(),
        etag: String? = "\"v1\"",
        modified: String? = "Sun, 29 Nov 2026 10:00:00 GMT",
    ) {
        registry.reconcile(
            listOf(
                RemoteArtistCoverFile(
                    artistName = name,
                    fileName = fileName,
                    encodedPath = "/AllMusic/ArtistCover/$fileName",
                    etag = etag,
                    sizeBytes = size,
                    lastModified = modified,
                ),
            ),
        )
    }

    private fun newRepository(
        result: () -> ArtistCoverFetchResult,
        counter: IntArray,
    ) = ArtistArtworkRepository(application, credentials, registry) { _, _ ->
        counter[0]++
        result()
    }

    @Test fun pngNamedJpgIsDecodedAndCachedLocallyWithoutAnotherNetworkCall() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)

        assertNotNull(repository.artistCover("Band", 192))
        assertEquals(1, counter[0])
        val masters = directory.listFiles().orEmpty().filter { it.name.startsWith("art-") }
        assertEquals(1, masters.size)
        assertTrue(masters.single().name.endsWith(".webp"))

        repository.clearMemoryForTest()
        assertNotNull(repository.cachedArtistCover("  bAnD ", 96))
        assertEquals("cachedArtistCover must never touch the network", 1, counter[0])
    }

    @Test fun unknownPerformerNeverStartsANetworkRequest() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)

        assertNull(repository.artistCover("Nobody", 192))
        assertNull(repository.cachedArtistCover("Nobody", 192))
        assertEquals(0, counter[0])
    }

    @Test fun cachedLookupMissDoesNotDownload() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)

        assertNull(repository.cachedArtistCover("Band", 192))
        assertEquals(0, counter[0])
    }

    @Test fun changedVersionRefetchesOnTheNextView() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)

        assertNotNull(repository.artistCover("Band", 192))
        assertEquals(1, counter[0])

        // Same performer, new size/ETag/mtime: the registry change drops RAM copies
        // and the old disk reference is stale.
        seed(size = png.size + 1L, etag = "\"v2\"")
        repository.onRegistryChanged()
        assertNull(repository.cachedArtistCover("Band", 192))
        assertEquals(1, counter[0])

        assertNotNull(repository.artistCover("Band", 192))
        assertEquals(2, counter[0])
    }

    @Test fun networkFailureIsNotStoredAsNoCover() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val failing = newRepository({ ArtistCoverFetchResult.Failed }, counter)

        assertNull(failing.artistCover("Band", 192))
        assertEquals(1, counter[0])
        val key = registry.find("Band")!!.registryKey
        assertFalse("a network failure must not become a negative checkpoint",
            File(directory, "ref-$key.txt").isFile)

        val recovered = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)
        assertNotNull(recovered.artistCover("Band", 192))
        assertEquals(2, counter[0])
    }

    @Test fun definitiveAbsenceIsCheckpointedOnce() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Absent }, counter)

        assertNull(repository.artistCover("Band", 192))
        assertEquals(1, counter[0])
        assertTrue(repository.isArtistIndexed("Band"))

        assertNull(repository.artistCover("Band", 192))
        assertEquals("a definitive 404 is not retried on every view", 1, counter[0])
    }

    @Test fun forbiddenCharactersMatchTheUnderscoreServerFile() = runBlocking {
        seed(name = "AC_DC", fileName = "AC_DC.jpg")
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)

        assertNotNull(repository.artistCover("AC/DC", 192))
        assertEquals(1, counter[0])
        assertEquals(ArtistCoverNames.registryKeys("ac_dc").single(), registry.find("AC/DC")!!.registryKey)
    }

    @Test fun storedBytesAndClearAllCoverTheWholeCatalogue() = runBlocking {
        seed()
        val counter = intArrayOf(0)
        val repository = newRepository({ ArtistCoverFetchResult.Downloaded(png.copyOf()) }, counter)
        repository.artistCover("Band", 192)
        assertTrue(repository.storedBytes() > 0L)

        repository.clearAll()
        assertEquals(0L, repository.storedBytes())
        assertFalse(directory.exists())
    }
}
