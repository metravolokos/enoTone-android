package app.enotone.library

import app.enotone.database.RemoteTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTrackCatalogTest {
    private val key = LibrarySnapshotPlanner.accountKey("synthetic@example.test")
    private val other = LibrarySnapshotPlanner.accountKey("other@example.test")

    private fun track(
        id: Int, name: String, title: String? = null, artist: String? = null,
        album: String? = null, source: String = key, missing: Int = 0,
    ): RemoteTrackEntity = RemoteTrackEntity(
        id = "id-${id}", sourceKey = source,
        encodedPath = "/AllMusic/test_${id}.flac", fileName = name,
        remoteEtag = null, remoteSize = 123, remoteModified = null,
        title = title, artist = artist, album = album, albumArtist = null,
        lastSeenEpoch = 1, missingScans = missing,
    )

    @Test fun preservesFullLocalLibraryWithFilenameFallbackAndNoRemoteSecrets() {
        val rows = listOf(
            track(1, "fallback.track.flac"),
            track(2, "hidden.flac", source = other),
            track(3, "gone.flac", missing = 1),
            track(4, "tagged.mp3", title = "Actual title", artist = "Artist", album = "Album"),
        )
        val presented = OfflineTrackCatalog.build(key, rows)
        assertEquals(2, presented.size)
        assertEquals(listOf("Actual title", "fallback.track"), presented.map { it.title })
        assertEquals("Artist", presented.first().artist)
        assertEquals("Album", presented.first().album)
        assertFalse(presented.any { it.title.contains("/AllMusic") })
        assertTrue(presented.any { it.artist == null })
        assertEquals(1, OfflineTrackCatalog.search(presented, "artist album").size)
        assertEquals(1, OfflineTrackCatalog.search(presented, "fallback").size)
        assertTrue(OfflineTrackCatalog.search(presented, "no match").isEmpty())
    }

    @Test fun genreIsAvailableToLocalSearchAndUnambiguousAlbumHeader() {
        val rows = listOf(
            OfflineTrackRow("id1", "First", "Performer", "Album", genre = "Rock"),
            OfflineTrackRow("id2", "Second", "Performer", "Album", genre = "rock"),
        )
        assertEquals(2, OfflineTrackCatalog.search(rows, "rock").size)
        assertEquals("Rock", OfflineTrackCatalog.commonAlbumGenre(rows))
        assertEquals(null, OfflineTrackCatalog.commonAlbumGenre(
            rows + OfflineTrackRow("id3", "Third", "Performer", "Album",
                genre = "Jazz")))
    }

    @Test fun preparedKeyIsStableAcrossQueriesAndRebuiltForChangedMetadata() {
        val row = OfflineTrackRow("prepared", "Ёжик", "Café", "Альбом",
            albumArtist = "Orchêstra", genre = "Rock")
        val prepared = row.normalizedSearchKey
        assertEquals("ежик cafe альбом orchestra rock", prepared)
        repeat(10) {
            assertEquals(listOf(row), OfflineTrackCatalog.search(listOf(row), "ЕЖ CAFÉ"))
            assertSame(prepared, row.normalizedSearchKey)
        }
        assertEquals("другая cafe альбом orchestra rock",
            row.copy(title = "Другая").normalizedSearchKey)
        assertEquals(listOf(row), OfflineTrackCatalog.search(listOf(row), "orchestra rock"))
        assertTrue(OfflineTrackCatalog.search(listOf(row), "йож").isEmpty())
        assertEquals(listOf(row), OfflineTrackCatalog.search(listOf(row), ""))
        assertEquals(LibraryText.containsAllTerms(
            listOfNotNull(row.title, row.artist, row.album, row.albumArtist, row.genre)
                .joinToString(" "), "еж CAFÉ"),
            OfflineTrackCatalog.search(listOf(row), "еж CAFÉ").isNotEmpty())
    }

    @Test fun preparedSearchIsEquivalentToLegacyAcrossFieldsAndTerms() {
        val rows = listOf(
            OfflineTrackRow("r1", "Ёжик", "Café", "Album", "The Author", genre = "Jazz"),
            OfflineTrackRow("r2", "Мираж", "Rock", "Дорога", "Автор", genre = "Pop"),
            OfflineTrackRow("r3", "Summer", "Artist", "Café", genre = "Easy"),
        )
        val queries = listOf(
            "", " ", "ЕЖ", "еж café", "CAFE", "the author", "МИРА",
            "ираж", "ДОРОГА", "rock pop", "easy", "Й", "И", "not found",
        )
        for (query in queries) {
            val expected = rows.filter { row ->
                LibraryText.containsAllTerms(
                    listOfNotNull(row.title, row.artist, row.album, row.albumArtist, row.genre)
                        .joinToString(" "), query,
                )
            }
            assertEquals("query index=" + queries.indexOf(query),
                expected, OfflineTrackCatalog.search(rows, query))
        }
    }

    /** HTTP-дата `Last-Modified` открывает порядок «недавних» при первом импорте. */
    @Test fun serverFileDateIsParsedFromHttpLastModifiedAndBadValuesBecomeNull() {
        val rows = OfflineTrackCatalog.build(key, listOf(
            track(1, "dated.flac").copy(remoteModified = "Sun, 08 Nov 2026 08:00:00 GMT"),
            track(2, "blank.flac").copy(remoteModified = "  "),
            track(3, "garbage.flac").copy(remoteModified = "not-a-date"),
            track(4, "missing.flac"),
            // Невозможная календарная дата: SMART-резолвер молча превратил бы 31 Nov в 30 Nov.
            track(5, "impossible.flac").copy(remoteModified = "Mon, 31 Nov 2026 08:00:00 GMT"),
        )).associateBy { it.id }
        val expected = java.time.ZonedDateTime.parse(
            "Sun, 08 Nov 2026 08:00:00 GMT",
            java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME,
        ).toInstant().toEpochMilli()
        assertEquals(expected, rows.getValue("id-1").sourceModifiedEpochMs)
        assertEquals(null, rows.getValue("id-2").sourceModifiedEpochMs)
        assertEquals(null, rows.getValue("id-3").sourceModifiedEpochMs)
        assertEquals(null, rows.getValue("id-4").sourceModifiedEpochMs)
        assertEquals(null, rows.getValue("id-5").sourceModifiedEpochMs)
    }

    @Test fun durationFlowsIntoTheLocalTrackModelWithoutChangingItsUnknownValue() {
        val rows = OfflineTrackCatalog.build(key, listOf(
            track(1, "known.mp3").copy(durationMs = 187_000L),
            track(2, "unknown.mp3"),
        )).associateBy { it.id }
        assertEquals(187_000L, rows.getValue("id-1").durationMs)
        assertEquals(null, rows.getValue("id-2").durationMs)
    }

    @Test fun albumOrderUsesDiscAndTrackWhenAvailableWithStableFallback() {
        val rows = listOf(
            OfflineTrackRow("d2t2", "Coda", "Artist", "Album", year = 2024,
                trackNumber = 2, discNumber = 2),
            OfflineTrackRow("d1t3", "Prelude", "Artist", "Album", year = 2024,
                trackNumber = 3, discNumber = 1),
            OfflineTrackRow("d1t1", "Overture", "Artist", "Album", year = 2024,
                trackNumber = 1, discNumber = 1),
            OfflineTrackRow("untagged", "Late", "Artist", "Album"),
        )
        val sorted = OfflineTrackCatalog.albumOrder(rows)
        assertEquals(listOf("d1t1", "d1t3", "untagged", "d2t2"),
            sorted.map { it.id })
        assertEquals(2024, OfflineTrackCatalog.commonAlbumYear(rows))
        assertEquals(null, OfflineTrackCatalog.commonAlbumYear(
            rows + OfflineTrackRow("other", "Other", "Artist", "Album", year = 2022)))
    }

    @Test fun buildsAndSearches3590TracksWithoutTagsOrNetwork() {
        val tracks = (0 until 3590).map { i ->
            track(i, "track_${i.toString().padStart(4, '0')}.mp3")
        }
        val presented = OfflineTrackCatalog.build(key, tracks)
        assertEquals(3590, presented.size)
        assertEquals(1, OfflineTrackCatalog.search(presented, "track_3589").size)
        assertEquals(3590, OfflineTrackCatalog.search(presented, "").size)
        assertEquals(0, OfflineTrackCatalog.search(presented, "not-there").size)
    }
}
