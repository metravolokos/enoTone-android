package app.enotone.android

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.enotone.android.core.ui.component.EnoBlurState
import app.enotone.library.LibraryPage
import app.enotone.library.LibraryPageVisibility
import app.enotone.library.OfflineTrackRow

/**
 * ViewModel медиатеки уровня Activity: общий для «Домой» (число песен, «Перемешать всё») и вкладок.
 * Ключ содержит только хеши, не сами данные входа; контейнер не пересоздаётся рекомпозицией.
 * Живёт ровно один экземпляр для текущего аккаунта/папки: при смене ключа предыдущий
 * очищается и перестаёт читать Room (#317).
 */
@Composable
internal fun rememberLibraryViewModel(
    accountEmail: String,
    appPassword: String,
    endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
): LibraryViewModel {
    val context = LocalContext.current.applicationContext
    val container = (context as EnoToneApplication).container
    val pages = remember(context) {
        LibraryPageVisibility.visible(LibraryPagePreferences(context).hiddenPages())
    }
    val factory = remember(accountEmail, appPassword, endpoint) {
        LibraryViewModel.factory(
            email = accountEmail,
            password = appPassword,
            initialPage = pages.firstOrNull() ?: LibraryPage.TRACKS,
            container = container,
            unknownAlbumName = context.getString(R.string.library_unknown_album),
            compilationsName = context.getString(R.string.library_compilations_name),
            endpoint = endpoint,
            messages = AlbumRefreshMessages(
                done = context.getString(R.string.album_refresh_done),
                retry = context.getString(R.string.album_refresh_retry_needed),
                backoff = context.getString(R.string.album_refresh_backoff),
                budget = context.getString(R.string.album_refresh_budget),
                failed = context.getString(R.string.album_refresh_failed),
            ),
            visiblePages = pages,
        )
    }
    return rememberKeyedViewModel(
        key = libraryViewModelKey(accountEmail, appPassword, endpoint),
        factory = factory,
        viewModelClass = LibraryViewModel::class.java,
    )
}

/**
 * Collision-resistant ViewModel key: a 32-bit hash of the URL is not an identity
 * (`Aa`/`BB` collide), so switching folders could reuse the previous instance and
 * keep loading the old source. The key is a SHA-256 of the credential/endpoint
 * tuple, never the raw secrets, and changes when the folder changes.
 */
internal fun libraryViewModelKey(
    accountEmail: String,
    appPassword: String,
    endpoint: SourceEndpoint,
): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(
        (accountEmail + "\u0000" + appPassword + "\u0000" + endpoint.rootUrl).toByteArray(Charsets.UTF_8)
    )
    val hex = StringBuilder(bytes.size * 2)
    for (b in bytes) hex.append("%02x".format(b))
    return "library:$hex"
}

/** Вкладка медиатеки в каркасе D3: страница выбирается вкладкой, видимость — из «Настроек». */
@Composable
internal fun OfflineLibraryScreen(
    model: LibraryViewModel,
    page: LibraryPage,
    detail: LibraryDetail? = null,
    onOpenDetail: (LibraryDetail) -> Unit = {},
    visiblePages: List<LibraryPage>,
    accountEmail: String,
    appPassword: String,
    contentPadding: PaddingValues,
    scrollToTop: Int,
    blur: EnoBlurState? = null,
    routeActive: Boolean = true,
    routeSnapshot: LibraryUiState? = null,
    onOpenSettings: () -> Unit = {},
    /** Источник обложек: папка выбранного аккаунта (ADR-0106). */
    endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
) {
    val context = LocalContext.current.applicationContext
    val container = (context as EnoToneApplication).container
    // Обновление медиатеки доступно и отсюда: кнопка в «Настройках» — единственный путь,
    // и пользователь, добавивший альбом в облако, не догадывается её искать (П-6).
    val sessionModel: SettingsSessionViewModel = viewModel(factory = SettingsSessionFactory)
    val indexingModel: LibraryIndexingViewModel = viewModel(
        factory = remember(container, sessionModel) {
            SettingsViewModelFactory(container, sessionModel.session)
        },
    )
    val indexing by indexingModel.state.collectAsStateWithLifecycle()
    val refreshLibrary: (() -> Unit)? = if (indexing.hasLogin) {
        { indexingModel.updateLibrary() }
    } else {
        null
    }
    // Аудит п. 3: ViewModel живёт дольше экрана — страница и видимость передаются событиями.
    LaunchedEffect(model, visiblePages) { model.onVisiblePagesChanged(visiblePages) }
    LaunchedEffect(model, page, detail, routeActive) {
        if (!routeActive) return@LaunchedEffect
        val targetPage = when (detail) {
            is LibraryDetail.Album -> LibraryPage.ALBUMS
            is LibraryDetail.Artist -> LibraryPage.ARTISTS
            is LibraryDetail.AlbumArtist -> LibraryPage.ALBUM_ARTISTS
            is LibraryDetail.RecentlyAdded -> LibraryPage.TRACKS
            null -> page
        }
        model.onRouteSelected(targetPage, detail?.key)
    }
    val live by model.state.collectAsStateWithLifecycle()
    val state = routeSnapshot ?: live
    // The album-artist screen is the artist screen (owner decision 2026-11-24): same
    // composition, its own plans and detail type. The synthetic "Разные исполнители"
    // group falls into the approved ARS-04 compilations-only mode by itself, because no
    // album subtitle matches that name.
    val performer = performerDetailOf(state, detail)
    if (performer != null) {
        ArtistDetailScreen(
            state = state,
            artist = requireNotNull(state.selectedGroup),
            actions = model,
            artworkRepository = container.artworkPreviewRepository,
            accountEmail = accountEmail,
            appPassword = appPassword,
            artistArtworkRepository = container.artistArtworkRepository,
            contentPadding = contentPadding,
            onOpenDetail = onOpenDetail,
            blur = blur,
            onPlaybackNotReady = model::onPlaybackNotReady,
            plans = performer.plans,
            detail = performer.detail,
            headerTag = performer.headerTag,
            endpoint = endpoint,
        )
    } else LibraryScreenContent(
        state = state,
        actions = model,
        detail = detail,
        onOpenDetail = onOpenDetail,
        artworkRepository = container.artworkPreviewRepository,
        accountEmail = accountEmail,
        appPassword = appPassword,
        artistArtworkRepository = container.artistArtworkRepository,
        onOpenSettings = onOpenSettings,
        onPlaybackNotReady = model::onPlaybackNotReady,
        onRefreshLibrary = refreshLibrary,
        contentPadding = contentPadding,
        scrollToTop = scrollToTop,
        blur = blur,
        endpoint = endpoint,
    )
}

/** Пустые действия для превью и снимков экранов: без binder, Room и WebDAV. */
// Preview dispatches all actions as no-ops; not production behavior.
@Suppress("TooManyFunctions")
internal object PreviewLibraryActions : LibraryScreenActions {
    override fun onSearch(query: String) = Unit
    override fun onPageSelected(page: LibraryPage) = Unit
    override fun onGroupSelected(key: String?) = Unit
    override fun onTrackClicked(track: OfflineTrackRow, context: List<OfflineTrackRow>) = Unit
    override fun onPlayNext(tracks: List<OfflineTrackRow>) = Unit
    override fun onAppendToQueue(tracks: List<OfflineTrackRow>) = Unit
    override fun onPlayAll() = Unit
    override fun onShuffleAll() = Unit
    override fun onAlbumPlayAll() = Unit
    override fun onAlbumShuffleAll() = Unit
    override fun onRequestAlbumRefresh(key: String, ids: List<String>) = Unit
    override fun onDismissAlbumRefresh() = Unit
    override fun onConfirmAlbumRefresh() = Unit
    override fun onPlayerDetails(visible: Boolean) = Unit
    override fun onPlayPause() = Unit
    override fun onNext() = Unit
    override fun onPrevious() = Unit
    override fun onRepeat() = Unit
    override fun onShuffle() = Unit
    override fun onSeekFraction(fraction: Float) = Unit
}

@Composable
private fun PreviewLibrary(state: LibraryUiState) {
    val context = LocalContext.current
    EnoToneTheme {
        LibraryScreenContent(
            state = state,
            actions = PreviewLibraryActions,
            artworkRepository = remember(context) { ArtworkPreviewRepository(context) },
            accountEmail = "",
            appPassword = "",
        )
    }
}

@Preview(name = "Медиатека: загрузка", showBackground = true)
@Composable
@Suppress("UnusedPrivateMember") // Invoked by Compose tooling, not from Kotlin.
private fun PreviewLibraryLoading() = PreviewLibrary(LibraryUiState(loading = true))

@Preview(name = "Медиатека: пусто", showBackground = true)
@Composable
@Suppress("UnusedPrivateMember") // Invoked by Compose tooling, not from Kotlin.
private fun PreviewLibraryEmpty() = PreviewLibrary(LibraryUiState(loading = false))

@Preview(name = "Медиатека: ошибка", showBackground = true)
@Composable
@Suppress("UnusedPrivateMember") // Invoked by Compose tooling, not from Kotlin.
private fun PreviewLibraryError() =
    PreviewLibrary(LibraryUiState(loading = false, failed = true))

@Preview(name = "Медиатека: данные", showBackground = true)
@Composable
@Suppress("UnusedPrivateMember") // Invoked by Compose tooling, not from Kotlin.
private fun PreviewLibraryData() {
    val row = OfflineTrackRow(id = "preview", title = "Sample track",
        artist = "Sample artist", album = "Sample album")
    PreviewLibrary(LibraryUiState(loading = false, tracks = listOf(row),
        visible = listOf(row)))
}

/** What the shared performer screen needs, derived once from the route detail. */
private class PerformerRoute(
    val plans: Map<String, ArtistDetailPlan>,
    val detail: (String) -> LibraryDetail,
    val headerTag: String,
)

/**
 * Both performer screens share one composition; only the plan source, the detail type and
 * the test tag differ. Returns null when the route is not a performer detail or the group
 * has not loaded yet — the caller must keep protecting the fade-through from a blank header.
 */
private fun performerDetailOf(state: LibraryUiState, detail: LibraryDetail?): PerformerRoute? {
    val loadedKey = state.selectedGroup?.key
    return when (detail) {
        is LibraryDetail.Artist -> if (loadedKey == detail.key) {
            PerformerRoute(state.artistPlans, { LibraryDetail.Artist(it) }, "artist-detail-header")
        } else {
            null
        }
        is LibraryDetail.AlbumArtist -> if (loadedKey == detail.key) {
            PerformerRoute(
                state.albumArtistPlans,
                { LibraryDetail.AlbumArtist(it) },
                "album-artist-detail-header",
            )
        } else {
            null
        }
        else -> null
    }
}
