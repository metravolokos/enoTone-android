package app.enotone.library

import app.enotone.android.SourceEndpoint
import app.enotone.database.RemoteTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCatalogMapperTest {
    private fun row(
        id: String,
        source: String,
        size: Long?,
        missing: Int = 0,
        firstSeen: Long? = null,
    ) =
        RemoteTrackEntity(
            id = id, sourceKey = source, encodedPath = "/AllMusic/$id.mp3",
            fileName = "$id.mp3", remoteEtag = null, remoteSize = size,
            remoteModified = null, lastSeenEpoch = 0L, missingScans = missing,
            title = "Song $id",
            firstSeenEpochMs = firstSeen,
        )

    private fun rowAt(id: String, source: String, path: String, size: Long?) =
        RemoteTrackEntity(
            id = id, sourceKey = source, encodedPath = path,
            fileName = path.substringAfterLast('/'), remoteEtag = null, remoteSize = size,
            remoteModified = null, lastSeenEpoch = 0L, missingScans = 0,
            title = "Song $id", firstSeenEpochMs = null,
        )

    @Test fun mapperKeepsOnlyPlayableCurrentSourceInQueue() {
        val result = LibraryCatalogMapper.map("one", listOf(
            row("a", "one", 100L),
            row("b", "one", null),
            row("c", "one", 20L, missing = 1),
            row("d", "two", 100L),
        ))
        assertEquals(setOf("a", "b"), result.tracks.map { it.id }.toSet())
        assertEquals(setOf("a"), result.preparedById.keys)
        assertEquals("Song a", result.preparedById.getValue("a").title)
        assertFalse("c" in result.preparedById)
        assertTrue(result.preparedById.values.all { it.remoteSize > 0L })
    }

    @Test fun queueTrackCarriesStoredArtistAndAlbumForPlayerMetadata() {
        val tagged = row("a", "one", 100L).copy(artist = "Исполнитель", album = "Альбом")
        val result = LibraryCatalogMapper.map("one", listOf(tagged))
        val queued = result.preparedById.getValue("a")
        assertEquals("Исполнитель", queued.artist)
        assertEquals("Альбом", queued.album)
    }

    /**
     * R-1 regression guard (ADR-0106): a playable row counts only under the endpoint
     * that owns its path. Dropping the endpoint from [LibraryCatalogMapper.map] would
     * silently accept a foreign-folder row (or reject the configured one).
     */
    @Test fun playableRowsFollowTheConfiguredEndpointFolderNotTheHistoricDefault() {
        val custom = LibraryCatalogMapper.map(
            "one",
            listOf(
                rowAt("custom", "one", "/MP3/Collection/song.mp3", 100L),
                rowAt("mailru", "one", "/AllMusic/other.mp3", 100L),
            ),
            SourceEndpoint("https://webdav.cloud.mail.ru", "/MP3/Collection"),
        )
        assertEquals(setOf("custom"), custom.preparedById.keys)

        val honeypot = LibraryCatalogMapper.map(
            "one",
            listOf(rowAt("custom", "one", "/MP3/Collection/song.mp3", 100L)),
        )
        assertTrue("default endpoint must not claim a custom-folder row", honeypot.preparedById.isEmpty())
    }

    @Test fun catalogKeepsFirstSeenDateOnlyForPresentRows() {
        val result = LibraryCatalogMapper.map("one", listOf(
            row("dated", "one", 100L, firstSeen = 123L),
            row("undated", "one", 100L),
            row("missing", "one", 100L, missing = 1, firstSeen = 456L),
        ))

        assertEquals(123L, result.tracks.single { it.id == "dated" }.firstSeenEpochMs)
        assertEquals(null, result.tracks.single { it.id == "undated" }.firstSeenEpochMs)
        assertFalse(result.tracks.any { it.id == "missing" })
    }
}
