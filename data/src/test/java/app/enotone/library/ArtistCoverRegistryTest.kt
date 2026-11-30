package app.enotone.library

import app.enotone.network.RemoteArtistCoverFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArtistCoverRegistryTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun file(
        name: String,
        etag: String? = "\"v1\"",
        size: Long? = 100L,
        modified: String? = "Sun, 29 Nov 2026 10:00:00 GMT",
    ) = RemoteArtistCoverFile(
        artistName = name,
        fileName = "$name.jpg",
        encodedPath = "/AllMusic/ArtistCover/$name.jpg",
        etag = etag,
        sizeBytes = size,
        lastModified = modified,
    )

    @Test fun reconcilePersistsAndFindsHashedNames() {
        val directory = temporary.newFolder()
        val registry = ArtistCoverRegistry(directory)
        val diff = registry.reconcile(listOf(file("Band"), file("Solo", etag = null)))

        assertEquals(2, diff.added)
        assertEquals(2, registry.read().size)
        assertEquals(listOf("Band", "Solo"), registry.artistNames())
        val band = registry.find(" band ")
        assertNotNull(band)
        assertEquals("/AllMusic/ArtistCover/Band.jpg", band!!.encodedPath)
        assertNull(registry.find("Nobody"))
        // Only hashed entry names and one fixed registry file exist; no raw performer name.
        val names = directory.listFiles().orEmpty().map { it.name }
        assertEquals(listOf("registry-v1.tsv"), names)
        assertTrue(names.none { it.contains("Band") })
    }

    @Test fun unchangedListingWritesNothingAndReportsOnlyUnchanged() {
        val directory = temporary.newFolder()
        val registry = ArtistCoverRegistry(directory)
        registry.reconcile(listOf(file("Band")))
        val saved = File(directory, "registry-v1.tsv")
        val before = saved.readBytes()

        val diff = registry.reconcile(listOf(file("Band")))

        assertEquals(0, diff.totalChanges)
        assertEquals(1, diff.unchanged)
        assertTrue(before.contentEquals(saved.readBytes()))
    }

    @Test fun anyComparableVersionChangeIsDetected() {
        val directory = temporary.newFolder()
        val registry = ArtistCoverRegistry(directory)
        registry.reconcile(listOf(file("Band")))
        val saved = File(directory, "registry-v1.tsv")
        val before = saved.readBytes()

        val sizeChanged = registry.reconcile(listOf(file("Band", size = 101L)))
        assertEquals(1, sizeChanged.changed)

        val etagChanged = registry.reconcile(listOf(file("Band", size = 101L, etag = "\"v2\"")))
        assertEquals(1, etagChanged.changed)

        val modifiedChanged = registry.reconcile(
            listOf(file("Band", size = 101L, etag = "\"v2\"", modified = "Mon, 30 Nov 2026 10:00:00 GMT")),
        )
        assertEquals(1, modifiedChanged.changed)

        // Every change was persisted atomically, so content advanced each time.
        assertFalse(before.contentEquals(saved.readBytes()))
        assertEquals("Mon, 30 Nov 2026 10:00:00 GMT", registry.find("Band")!!.lastModified)
    }

    @Test fun removedServerFilesDisappearFromTheRegistry() {
        val registry = ArtistCoverRegistry(temporary.newFolder())
        registry.reconcile(listOf(file("Band"), file("Solo")))
        val diff = registry.reconcile(listOf(file("Band")))

        assertEquals(1, diff.removed)
        assertNull(registry.find("Solo"))
        assertEquals(listOf("Band"), registry.artistNames())
    }

    @Test fun corruptRegistryIsTreatedAsEmptyAndRebuilt() {
        val directory = temporary.newFolder()
        File(directory, "registry-v1.tsv").writeText("not\ta\tvalid\trow", Charsets.UTF_8)
        val registry = ArtistCoverRegistry(directory)
        assertTrue(registry.read().isEmpty())

        val diff = registry.reconcile(listOf(file("Band")))
        assertEquals(1, diff.added)
        assertEquals(listOf("Band"), registry.artistNames())
    }

    @Test fun blankAndMalformedLinesAreSkippedWhileValidRowsSurvive() {
        val directory = temporary.newFolder()
        val registry = ArtistCoverRegistry(directory)
        registry.reconcile(listOf(file("Band")))
        val saved = File(directory, "registry-v1.tsv")
        // A blank line and a non-hex-key row must not drop the valid row or crash.
        saved.writeText(
            "\n" + saved.readText(Charsets.UTF_8) + "garbage\n",
            Charsets.UTF_8,
        )

        assertEquals(listOf("Band"), registry.artistNames())
        assertNotNull(registry.find("Band"))
    }

    @Test fun forbiddenCharactersMatchTheUnderscoreFileName() {
        val registry = ArtistCoverRegistry(temporary.newFolder())
        registry.reconcile(
            listOf(
                RemoteArtistCoverFile(
                    artistName = "AC_DC",
                    fileName = "AC_DC.jpg",
                    encodedPath = "/AllMusic/ArtistCover/AC_DC.jpg",
                    etag = null,
                    sizeBytes = 10L,
                    lastModified = null,
                ),
            ),
        )
        assertNotNull(registry.find("AC/DC"))
        assertNotNull(registry.find("ac_dc"))
        assertNull(registry.find("AC DC"))
    }
}
