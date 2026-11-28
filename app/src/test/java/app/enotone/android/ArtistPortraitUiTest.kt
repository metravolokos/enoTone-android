package app.enotone.android

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.enotone.library.ArtistCoverRegistry
import app.enotone.library.LibraryPage
import app.enotone.library.OfflineLibraryGrouping
import app.enotone.library.OfflineTrackRow
import app.enotone.network.ArtistCoverFetchResult
import app.enotone.network.RemoteArtistCoverFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Base64

/**
 * Поведение портретов исполнителей в строках библиотеки: плейсхолдер, локальный мастер
 * и синтетическая группа. Запрос подменяется локальным загрузчиком, сеть не используется.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-rRU-w377dp-h816dp-xxxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtistPortraitUiTest {
    @get:Rule val rule = createComposeRule()

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val credentials = CredentialsProvider {
        StoredWebDavLogin("synthetic@example.test", "synthetic-secret")
    }
    private val png = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
    )

    /**
     * Реальный репозиторий с подменённым загрузчиком: мастер уже на диске, память очищена,
     * поэтому экран обязан показать портрет через cachedArtistCover без нового GET.
     */
    private fun repositoryWithPreparedCover(name: String, getCount: IntArray): ArtistArtworkRepository {
        val directory = File(application.filesDir, ARTIST_ARTWORK_DIRECTORY).apply { deleteRecursively() }
        val registry = ArtistCoverRegistry(directory)
        registry.reconcile(
            listOf(
                RemoteArtistCoverFile(
                    artistName = name,
                    fileName = "cover.jpg",
                    encodedPath = "/AllMusic/ArtistCover/cover.jpg",
                    etag = "\"v1\"",
                    sizeBytes = png.size.toLong(),
                    lastModified = "Sun, 29 Nov 2026 10:00:00 GMT",
                ),
            ),
        )
        val repository = ArtistArtworkRepository(application, credentials, registry) { _, _ ->
            getCount[0]++
            ArtistCoverFetchResult.Downloaded(png.copyOf())
        }
        // RAM is process-wide: drop earlier tests' variants before seeding this master.
        repository.clearMemoryForTest()
        runBlocking {
            checkNotNull(repository.artistCover(name, 96)) { "seed download failed" }
            repository.clearMemoryForTest()
            checkNotNull(repository.cachedArtistCover(name, 96)) { "disk master unavailable" }
            repository.clearMemoryForTest()
        }
        return repository
    }

    private fun song(id: String, artist: String, album: String, albumArtist: String?) =
        OfflineTrackRow(id, id, artist, album, albumArtist, hasStoredTagData = true)

    @Test fun rowShowsPortraitFromLocalMasterWithoutAnotherGet() {
        val index = LibraryGroupIndex.build(
            listOf(song("first", "Вымышленный певец", "Первый альбом", "Вымышленный певец")),
            "Неизвестный альбом",
        )
        val artist = index.artists.single()
        val getCount = intArrayOf(0)
        val repository = repositoryWithPreparedCover(artist.name, getCount)
        rule.setContent {
            EnoToneTheme {
                LibraryPerformerRow(
                    section = LibraryPage.ARTISTS,
                    group = artist,
                    artistPlan = ArtistDetailPlanner.plan(artist, index),
                    albumCount = 1,
                    artistArtworkRepository = repository,
                    onClick = {},
                )
            }
        }
        rule.onAllNodesWithTag(ARTIST_AVATAR_TAG).assertCountEquals(0)
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(1)
        rule.runOnIdle { assertEquals(1, getCount[0]) }
    }

    @Test fun rowKeepsLetterAvatarWhenThisPerformerHasNoPortrait() {
        val index = LibraryGroupIndex.build(
            listOf(song("first", "Вымышленный певец", "Первый альбом", "Вымышленный певец")),
            "Неизвестный альбом",
        )
        val artist = index.artists.single()
        val getCount = intArrayOf(0)
        val repository = repositoryWithPreparedCover("Другой исполнитель", getCount)
        rule.setContent {
            EnoToneTheme {
                LibraryPerformerRow(
                    section = LibraryPage.ARTISTS,
                    group = artist,
                    artistPlan = ArtistDetailPlanner.plan(artist, index),
                    albumCount = 1,
                    artistArtworkRepository = repository,
                    onClick = {},
                )
            }
        }
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(0)
        rule.onNodeWithContentDescription(artist.name).assertExists()
        rule.runOnIdle { assertEquals(1, getCount[0]) }
    }

    @Test fun detailHeaderAndActionSheetReuseTheSameCachedPortrait() {
        val track = song("one", "Вымышленный певец", "Первый альбом", "Вымышленный певец")
        val index = LibraryGroupIndex.build(listOf(track), "Неизвестный альбом")
        val artist = index.artists.single()
        val plan = ArtistDetailPlan(emptyList(), listOf(track), compilationsOnly = true)
        val getCount = intArrayOf(0)
        val repository = repositoryWithPreparedCover(artist.name, getCount)
        val state = LibraryUiState(
            section = LibraryPage.ARTISTS,
            selectedGroupKey = artist.key,
            derivedRoute = LibraryPage.ARTISTS to artist.key,
            selectedGroup = artist,
            groupIndex = index,
            tracks = listOf(track),
            visible = listOf(track),
            playbackConnected = true,
            playbackState = "LOADING",
            loading = false,
        )
        rule.setContent {
            EnoToneTheme {
                val context = LocalContext.current
                ArtistDetailScreen(
                    state = state,
                    artist = artist,
                    actions = PreviewLibraryActions,
                    artworkRepository = remember(context) { ArtworkPreviewRepository(context) },
                    accountEmail = "synthetic@example.test",
                    appPassword = "synthetic-secret",
                    artistArtworkRepository = repository,
                    contentPadding = PaddingValues(),
                    onOpenDetail = {},
                    plans = mapOf(artist.key to plan),
                )
            }
        }
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(1)
        rule.onNodeWithContentDescription("Действия исполнителя").performClick()
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(2)
        rule.runOnIdle { assertEquals(1, getCount[0]) }
    }

    @Test fun nullAndEmptyNamesNeverStartALookup() {
        val getCount = intArrayOf(0)
        val repository = repositoryWithPreparedCover("Вымышленный певец", getCount)
        rule.setContent {
            EnoToneTheme {
                ArtistPortrait(name = null, repository = repository, sidePx = 96, size = 48.dp)
                ArtistPortrait(name = "", repository = repository, sidePx = 96, size = 48.dp)
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(0)
        rule.runOnIdle { assertEquals(1, getCount[0]) }
    }

    @Test fun compilationGroupStaysOnItsIconEvenWithAMatchingCoverFile() {
        val rows = listOf(
            song("one", "Первый", "Сборник", "Various Artists"),
            song("two", "Второй", "Сборник", "Various Artists"),
        )
        val index = LibraryGroupIndex.build(rows, "Неизвестный альбом")
        val group = index.albumArtists.single { it.key == OfflineLibraryGrouping.COMPILATIONS_KEY }
        val getCount = intArrayOf(0)
        val repository = repositoryWithPreparedCover("Разные исполнители", getCount)
        rule.setContent {
            EnoToneTheme {
                LibraryPerformerRow(
                    section = LibraryPage.ALBUM_ARTISTS,
                    group = group,
                    artistPlan = null,
                    albumCount = 2,
                    artistArtworkRepository = repository,
                    onClick = {},
                )
            }
        }
        rule.onAllNodesWithTag(ARTIST_PORTRAIT_TAG).assertCountEquals(0)
        rule.onNodeWithContentDescription("Разные исполнители").assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, getCount[0]) }
    }
}
