package app.enotone.android

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.enotone.android.core.ui.component.BanditPose
import app.enotone.android.core.ui.component.EnoBlurState
import app.enotone.android.core.ui.component.EnoCollapsingStrip
import app.enotone.android.core.ui.component.EnoIcons
import app.enotone.android.core.ui.component.EnoPill
import app.enotone.android.core.ui.component.EnoRoundButton
import app.enotone.android.core.ui.component.EnoStateAction
import app.enotone.android.core.ui.component.EnoStateView
import app.enotone.android.core.ui.component.EnoTrackRow
import app.enotone.android.core.ui.component.EnoTrackRowVariant
import app.enotone.android.core.ui.component.enoBlurSource
import app.enotone.android.core.ui.component.enoTopBarBackground
import app.enotone.android.core.ui.component.rememberEnoBlurState
import app.enotone.android.core.ui.theme.EnoColors
import app.enotone.android.core.ui.theme.EnoRadii
import app.enotone.library.LibraryPage
import java.text.NumberFormat
import androidx.compose.foundation.lazy.grid.items as gridItems

/**
 * Медиатека внутри каркаса D3. На вкладках «Песни», «Альбомы», «Артисты», «Авторы» заголовок
 * (название, поиск, счётчик, на «Песнях» — кнопки) закреплён, список прокручивается под ним
 * (D3.2, владелец). На экранах альбома и исполнителя шапка прокручивается со списком, а при её
 * уходе вверх появляется полоска (вариант B). Нижняя панель и мини-плеер — в каркасе (AppShell);
 * содержимое строк прежнее до D4.
 */
// Один draw-only Compose-узел на все страницы до D4: разбиение по экранам — в D4 (альбом, исполнитель).
@Suppress("CyclomaticComplexMethod", "ComplexCondition", "LongMethod")
@Composable
internal fun LibraryScreenContent(
    state: LibraryUiState,
    actions: LibraryScreenActions,
    artworkRepository: ArtworkPreviewRepository,
    accountEmail: String,
    appPassword: String,
    artistArtworkRepository: ArtistArtworkRepository? = null,
    contentPadding: PaddingValues = PaddingValues(),
    scrollToTop: Int = 0,
    blur: EnoBlurState? = null,
    detail: LibraryDetail? = null,
    onOpenDetail: (LibraryDetail) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** Shown when a tap cannot start playback yet because the service is still binding. */
    onPlaybackNotReady: () -> Unit = {},
    /**
     * Refresh the library from here instead of sending the user to Settings: someone who
     * added an album in the cloud has no way to guess that the action lives there.
     * Null hides the action (previews, screenshots).
     */
    onRefreshLibrary: (() -> Unit)? = null,
    /** Источник обложек: папка выбранного аккаунта (ADR-0106). */
    endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
) {
    androidx.compose.runtime.SideEffect { LibraryAlbumDiagnostics.record(state) }
    val section = state.section
    val visiblePages = state.visiblePages
    val tracks = state.tracks
    val groups = state.groups
    val shownGroups = state.shownGroups
    val selectedGroup = state.selectedGroup
    val selectedGroupKey = state.selectedGroupKey
    val visible = state.visible
    val albumTracks = state.albumTracks
    val albumYear = state.albumYear
    val albumGenre = state.albumGenre
    val search = state.search
    val loading = state.loading
    val failed = state.failed
    val selecting = state.selecting
    val albumRefreshBusy = state.albumRefreshBusy
    val albumRefreshSampleIds = state.albumRefreshSampleIds
    val albumRefreshFeedback = state.albumRefreshFeedback
    val managedIndexStatus = state.managedScanStatus
    val artworkCatalog = state.artworkCatalog
    val playbackState = state.playbackState
    var openedActions by remember { mutableStateOf<app.enotone.library.OfflineTrackRow?>(null) }
    // Saveable: the app-level Now Playing screen removes the library from
    // composition; MainActivity keeps these states in a SaveableStateHolder so
    // Back returns to the same scroll position (Huawei regression after #92).
    // Без ключа по поиску: поле поиска теперь внутри списка (вариант B), новый state на каждую
    // букву пересоздавал бы список вместе с полем.
    val libraryListState = rememberSaveable(section, selectedGroupKey,
        saver = LazyListState.Saver) { LazyListState() }
    val albumGridState = rememberSaveable(section,
        saver = LazyGridState.Saver) { LazyGridState() }

    val albumRequest = state.confirmAlbumRefresh
    if (albumRequest != null) {
        AlertDialog(
            onDismissRequest = { actions.onDismissAlbumRefresh() },
            title = { Text(stringResource(R.string.album_refresh_confirm_title)) },
            text = { Text(stringResource(R.string.album_refresh_confirm_text,
                albumRequest.second.size)) },
            confirmButton = {
                TextButton(onClick = { actions.onConfirmAlbumRefresh() }) {
                    Text(stringResource(R.string.album_refresh_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { actions.onDismissAlbumRefresh() }) {
                    Text(stringResource(R.string.album_refresh_cancel))
                }
            },
        )
    }

    val ownBlur = rememberEnoBlurState()
    val blurState = blur ?: ownBlur
    // Вкладка-категория (не альбом и не исполнитель): заголовок закреплён (D3.2).
    val pinnedHeader = selectedGroupKey == null
    val density = LocalDensity.current
    val stripAfterPx = with(density) { STRIP_AFTER.toPx() }
    val stripVisible by remember(libraryListState, albumGridState, section, selectedGroup) {
        derivedStateOf {
            val grid = section == LibraryPage.ALBUMS && selectedGroup == null
            if (grid) albumGridState.firstVisibleItemIndex > 0 ||
                albumGridState.firstVisibleItemScrollOffset > stripAfterPx
            else libraryListState.firstVisibleItemIndex > 0 ||
                libraryListState.firstVisibleItemScrollOffset > stripAfterPx
        }
    }
    // Закреплённый заголовок получает размытие и линию, как только под ним оказался список.
    val listScrolled by remember(libraryListState, albumGridState, section, selectedGroup) {
        derivedStateOf {
            val grid = section == LibraryPage.ALBUMS && selectedGroup == null
            if (grid) albumGridState.canScrollBackward else libraryListState.canScrollBackward
        }
    }
    var pinnedHeaderPx by remember { mutableIntStateOf(0) }
    val layoutDirection = LocalLayoutDirection.current
    val listPadding = if (pinnedHeader) {
        PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection),
            end = contentPadding.calculateEndPadding(layoutDirection),
            top = contentPadding.calculateTopPadding() + with(density) { pinnedHeaderPx.toDp() },
            bottom = contentPadding.calculateBottomPadding(),
        )
    } else {
        contentPadding
    }
    // Повтор активной вкладки: из группы — к списку, иначе — в начало. Обработанный номер сохраняется,
    // чтобы возврат из «Сейчас играет» (тот же номер) не прокручивал список заново.
    var handledScroll by rememberSaveable { mutableIntStateOf(scrollToTop) }
    LaunchedEffect(scrollToTop) {
        if (scrollToTop == handledScroll) return@LaunchedEffect
        handledScroll = scrollToTop
        if (selectedGroupKey != null) {
            actions.onGroupSelected(null)
        } else {
            libraryListState.animateScrollToItem(0)
            albumGridState.animateScrollToItem(0)
        }
    }
    // Поиск раскрывается по значку (макеты 02/04/06/07), а не висит постоянным полем; открыт,
    // пока в нём есть текст. Закрытие — крестик или системное «Назад»; фильтр сбрасывается.
    var searchOpen by rememberSaveable(section) { mutableStateOf(search.isNotEmpty()) }
    val searchFocus = remember { FocusRequester() }
    val closeSearch = {
        searchOpen = false
        actions.onSearch("")
    }
    // Back принадлежит корневому диспетчеру; уходящий AnimatedContent не регистрируется.
    val backRegistry = LocalAppSearchBackRegistry.current
    val activeRoute = LocalActiveAppRoute.current
    val currentClose = rememberUpdatedState(closeSearch)
    DisposableEffect(backRegistry, activeRoute, searchOpen, selectedGroupKey, detail) {
        if (backRegistry != null && activeRoute != null &&
            searchOpen && selectedGroupKey == null && detail == null) {
            val unregister = backRegistry.register(activeRoute) { currentClose.value() }
            onDispose(unregister)
        } else onDispose {}
    }
    // Заголовок закреплён — поиск всегда на виду, прокручивать список при открытии не нужно.
    val openSearch: () -> Unit = { searchOpen = true }
    // «Играть»/«Перемешать» — только «Песни» и альбом (на «Альбомах», «Артистах», «Авторах» их нет).
    val canPlayPage = section == LibraryPage.TRACKS && selectedGroup == null && tracks.isNotEmpty() &&
        search.isBlank()
    val canPlayAlbum = section == LibraryPage.ALBUMS && selectedGroup != null && albumTracks.isNotEmpty()
    val playEnabled = state.playbackConnected && !selecting && appPassword.isNotBlank()
    val header: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = HEADER_EXTRA_PADDING)) {
            if (selectedGroupKey == null) {
                // D3.4: раскрытие поля из правого края значка без изменения конечной вёрстки.
                AnimatedContent(
                    targetState = searchOpen,
                    transitionSpec = {
                        (expandHorizontally(tween(AppMotionSpec.SEARCH_EXPAND_MS), expandFrom = Alignment.End) +
                            fadeIn(tween(AppMotionSpec.SEARCH_EXPAND_MS))).togetherWith(
                            shrinkHorizontally(tween(AppMotionSpec.SEARCH_EXPAND_MS), shrinkTowards = Alignment.End) +
                                fadeOut(tween(AppMotionSpec.SEARCH_COLLAPSE_MS)),
                        )
                    },
                    label = "librarySearch",
                ) { searchExpanded ->
                if (searchExpanded) {
                    LibrarySearchField(
                        value = search,
                        hint = stringResource(when (section) {
                            LibraryPage.TRACKS -> R.string.ui_search_songs
                            LibraryPage.ALBUMS -> R.string.ui_search_albums
                            LibraryPage.ARTISTS, LibraryPage.ALBUM_ARTISTS -> R.string.ui_search_artists
                        }),
                        focusRequester = searchFocus,
                        onValueChange = { actions.onSearch(it) },
                        onClose = closeSearch,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = stringResource(sectionTitle(section)),
                            style = MaterialTheme.typography.headlineLarge,
                            color = EnoColors.text,
                            maxLines = if (section == LibraryPage.ALBUM_ARTISTS) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(top = 8.dp),
                        )
                        EnoRoundButton(
                            icon = EnoIcons.SEARCH,
                            contentDescription = stringResource(R.string.ui_search),
                            onClick = openSearch,
                            filled = false,
                            iconSize = 26.dp,
                        )
                    }
                }
                }
                // Счётчик под заголовком; при поиске — «Найдено N альбомов/артистов/…» (D3.2).
                val countText = when {
                    search.isNotBlank() ->
                        foundCount(section, if (section == LibraryPage.TRACKS) visible.size else shownGroups.size)
                    else -> sectionCount(section, if (section == LibraryPage.TRACKS) tracks.size else groups.size)
                }
                val searchResultCount = if (section == LibraryPage.TRACKS) visible.size else shownGroups.size
                if (search.isBlank() || searchResultCount > 0) {
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                        color = EnoColors.textSecondary,
                        modifier = Modifier.padding(top = 2.dp, bottom = 18.dp),
                    )
                }
            }
            if (canPlayPage) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EnoPill(
                        label = stringResource(R.string.ui_play), accent = true, icon = EnoIcons.PLAY,
                        enabled = playEnabled, modifier = Modifier.weight(1f),
                        onClick = { actions.onPlayAll() },
                    )
                    EnoPill(
                        label = stringResource(R.string.library_shuffle_all), icon = EnoIcons.SHUFFLE,
                        enabled = playEnabled, modifier = Modifier.weight(1f),
                        onClick = { actions.onShuffleAll() },
                    )
                }
                // Выключенная кнопка без причины читается как поломка: пока служба
                // привязывается, объясняем это текстом, а не молчанием.
                if (!playEnabled && !selecting) {
                    Text(
                        text = stringResource(R.string.library_play_connecting),
                        color = EnoColors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 18.dp),
                    )
                }
            }
        }
    }
    LaunchedEffect(searchOpen) {
        if (searchOpen) searchFocus.requestFocus()
    }
    val stripTitle = selectedGroup?.name ?: stringResource(sectionTitle(section))

    Box(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        val emptySearchResults = search.isNotBlank() && selectedGroupKey == null &&
            (if (section == LibraryPage.TRACKS) visible.isEmpty() else shownGroups.isEmpty())
        val completedEmptyLibrary = tracks.isEmpty() &&
            managedIndexStatus.state == ManagedScanState.COMPLETE && !managedIndexStatus.terminating
        when {
            loading -> { header(); Text(stringResource(R.string.library_loading)) }
            failed -> {
                header()
                // Dead end before: only a text line, no way to retry without restarting
                // the app. Now the failure state offers the same single action pattern
                // as every other empty state.
                Box(
                    modifier = Modifier.fillMaxSize()
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LibraryFailedState(
                        onRetry = actions::onRetryLibrary,
                        modifier = Modifier.fillMaxWidth().padding(top = MUSIC_MISSING_STATE_TOP),
                    )
                }
            }
            emptySearchResults -> {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    SearchNotFoundState(
                        modifier = Modifier.fillMaxWidth().padding(top = SEARCH_NOT_FOUND_STATE_TOP),
                    )
                }
            }
            completedEmptyLibrary -> {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .padding(bottom = contentPadding.calculateBottomPadding()),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    MusicMissingState(
                        onOpenSettings = onOpenSettings,
                        onRefreshLibrary = onRefreshLibrary,
                        modifier = Modifier.fillMaxWidth().padding(top = MUSIC_MISSING_STATE_TOP),
                    )
                }
            }
            // Only the album page uses a cover grid; performers remain
            // readable lists until their detailed views are implemented.
            section == LibraryPage.ALBUMS && selectedGroup == null -> {
                // Пустой результат поиска — внутри того же списка: поле поиска не пересоздаётся
                // и не теряет фокус, пока пользователь печатает.
                run {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = albumGridState,
                        contentPadding = listPadding,
                        modifier = Modifier.fillMaxWidth().weight(1f).enoBlurSource(blurState),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (shownGroups.isEmpty() && search.isBlank()) {
                            item(key = EMPTY_KEY, span = { GridItemSpan(maxLineSpan) }) {
                                Text(stringResource(R.string.library_groups_empty))
                            }
                        }
                        gridItems(shownGroups, key = { it.key }) { group ->
                            AlbumArtworkTile(
                                group = group,
                                artworkGroup = artworkCatalog.byGroupKey[group.key],
                                repository = artworkRepository,
                                accountEmail = accountEmail,
                                appPassword = appPassword,
                                onOpen = { onOpenDetail(LibraryDetail.Album(group.key)) },
                                endpoint = endpoint,
                            )
                        }
                    }
                }
            }
            section != LibraryPage.TRACKS && selectedGroup == null -> {
                run {
                    LazyColumn(
                        state = libraryListState,
                        contentPadding = listPadding,
                        modifier = Modifier.fillMaxWidth().weight(1f).enoBlurSource(blurState),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (shownGroups.isEmpty() && search.isBlank()) {
                            item(key = EMPTY_KEY) { Text(stringResource(R.string.library_groups_empty)) }
                        }
                        items(shownGroups, key = { it.key }) { group ->
                            LibraryPerformerRow(
                                section = section,
                                group = group,
                                artistPlan = state.artistPlans[group.key],
                                albumCount = state.groupIndex.albumArtistAlbumCounts[group.key] ?: 0,
                                artistArtworkRepository = artistArtworkRepository,
                                onClick = {
                                    when (section) {
                                        LibraryPage.ARTISTS -> onOpenDetail(LibraryDetail.Artist(group.key))
                                        LibraryPage.ALBUM_ARTISTS ->
                                            onOpenDetail(LibraryDetail.AlbumArtist(group.key))
                                        else -> actions.onGroupSelected(group.key)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            else -> LazyColumn(
                state = libraryListState,
                contentPadding = listPadding,
                modifier = Modifier.fillMaxWidth().weight(1f).enoBlurSource(blurState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!pinnedHeader) item(key = HEADER_KEY) { header() }
                if (section == LibraryPage.ALBUMS && selectedGroup != null) {
                    item(key = "album-detail-header") {
                        AlbumDetailHeader(
                            group = selectedGroup,
                            year = albumYear,
                            genre = albumGenre,
                            artworkGroup = artworkCatalog.byGroupKey[selectedGroup.key],
                            repository = artworkRepository,
                            accountEmail = accountEmail,
                            appPassword = appPassword,
                            canPlay = albumTracks.isNotEmpty() && !selecting &&
                                !albumRefreshBusy &&
                                state.playbackConnected && appPassword.isNotBlank(),
                            onPlayAll = { actions.onAlbumPlayAll() },
                            onShuffleAll = { actions.onAlbumShuffleAll() },
                            queueTracks = albumTracks,
                            queueActions = actions,
                            onOpenArtist = selectedGroup.subtitle?.let { name ->
                                state.groupIndex.artists.firstOrNull {
                                    it.name.equals(name, ignoreCase = true)
                                }?.let { artist -> { onOpenDetail(LibraryDetail.Artist(artist.key)) } }
                            },
                            refreshingTags = albumRefreshBusy,
                            canRefreshTags = !albumRefreshBusy &&
                                albumRefreshSampleIds.isNotEmpty() &&
                                appPassword.isNotBlank() &&
                                managedIndexStatus.state != ManagedScanState.RUNNING &&
                                !managedIndexStatus.terminating &&
                                playbackState !in setOf("PLAYING", "BUFFERING", "LOADING"),
                            refreshMessage = albumRefreshFeedback
                                ?.takeIf { it.first == selectedGroup.key }?.second.orEmpty(),
                            onRefreshTags = { actions.onRequestAlbumRefresh(selectedGroup.key, albumRefreshSampleIds) },
                            endpoint = endpoint,
                        )
                    }
                }
                items(visible, key = { it.id }) { track ->
                    EnoTrackRow(
                        title = track.title,
                        subtitle = if (section == LibraryPage.ALBUMS && selectedGroup != null) {
                            "" // В эталоне 05_album одна строка названия, без второй подписи.
                        } else {
                            listOfNotNull(track.artist, track.album).joinToString(" · ")
                        },
                        onClick = {
                            // A silent no-op reads as a broken app. While the service is
                            // still binding, the tap must reconnect and answer; the
                            // connection layer retries the bind on its own timeout too.
                            if (!selecting) {
                                if (state.playbackConnected) {
                                    actions.onTrackClicked(track, visible)
                                } else {
                                    onPlaybackNotReady()
                                }
                            }
                        },
                        onMore = { openedActions = track },
                        onLongClick = { openedActions = track },
                        onLongClickLabel = stringResource(R.string.song_actions_long_press),
                        moreContentDescription = stringResource(R.string.song_actions_description, track.title),
                        playingDescription = stringResource(R.string.song_playing_description),
                        variant = if (section == LibraryPage.ALBUMS && selectedGroup != null)
                            EnoTrackRowVariant.ALBUM else EnoTrackRowVariant.LIBRARY,
                        trackNumber = track.trackNumber?.toString().orEmpty(),
                        duration = if (section == LibraryPage.ALBUMS && selectedGroup != null)
                            AlbumDuration.trackTime(track.durationMs) else null,
                        isCurrent = track.id == state.currentTrackId,
                        isPlaying = playbackState == "PLAYING",
                        artwork = {
                            TrackArtworkThumbnail(
                                trackId = track.id,
                                artworkGroup = artworkCatalog.byTrackId[track.id],
                                repository = artworkRepository,
                                accountEmail = accountEmail,
                                appPassword = appPassword,
                                allowNetwork = playbackState !in setOf("LOADING", "BUFFERING"),
                                endpoint = endpoint,
                            )
                        },
                    )
                    HorizontalDivider(
                        color = EnoColors.line,
                        modifier = Modifier.padding(start = 56.dp),
                        thickness = 0.5.dp,
                    )
                }
            }
        }
    }
    // Закреплённый заголовок вкладки поверх списка: список уходит под него (D3.2).
    if (pinnedHeader && !loading && !failed && (tracks.isNotEmpty() || search.isNotBlank())) {
        val frostBackground = MaterialTheme.colorScheme.background
        val line = EnoColors.line.copy(alpha = LINE_ALPHA)
        Column(
            modifier = Modifier.fillMaxWidth()
                .then(
                    if (listScrolled) {
                        Modifier.enoTopBarBackground(blurState, frostBackground, FROST_ALPHA, FROST_BLUR)
                            .drawBehind {
                                val y = size.height - 0.5.dp.toPx()
                                drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                            }
                    } else {
                        Modifier
                    },
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .onSizeChanged { pinnedHeaderPx = it.height },
        ) { header() }
    }
    EnoCollapsingStrip(
        visible = stripVisible && !pinnedHeader,
        title = stripTitle,
        blur = blurState,
    ) {
        if (canPlayPage || canPlayAlbum) {
            EnoRoundButton(
                icon = EnoIcons.SHUFFLE,
                contentDescription = stringResource(R.string.library_shuffle_all),
                enabled = playEnabled,
                onClick = { if (canPlayAlbum) actions.onAlbumShuffleAll() else actions.onShuffleAll() },
            )
            EnoRoundButton(
                icon = EnoIcons.PLAY,
                contentDescription = stringResource(R.string.ui_play),
                accent = true,
                enabled = playEnabled,
                onClick = { if (canPlayAlbum) actions.onAlbumPlayAll() else actions.onPlayAll() },
            )
        }
    }
    }
    openedActions?.let { track ->
        TrackActionsHost(
            track = track,
            groupIndex = state.groupIndex,
            actions = actions,
            currentDetail = detail,
            artworkCatalog = artworkCatalog,
            artworkRepository = artworkRepository,
            accountEmail = accountEmail,
            appPassword = appPassword,
            onDismiss = { openedActions = null },
            onOpenDetail = onOpenDetail,
            endpoint = endpoint,
        )
    }
}

private fun sectionTitle(section: LibraryPage): Int = when (section) {
    LibraryPage.TRACKS -> R.string.ui_songs_title
    LibraryPage.ALBUMS -> R.string.library_tab_albums
    LibraryPage.ARTISTS -> R.string.library_tab_artists
    LibraryPage.ALBUM_ARTISTS -> R.string.library_tab_album_artists
}

private const val HEADER_KEY = "library-header"
private const val EMPTY_KEY = "library-empty"

/** Закреплённый заголовок при прокрученном списке: как полоска — 84 % фона, размытие 18 dp, линия 70 %. */
private const val FROST_ALPHA = 0.84f
private val FROST_BLUR = 18.dp
private const val LINE_ALPHA = 0.7f

/** Полоска появляется, когда крупный заголовок (≈ 56 dp) ушёл под системную строку. */
private val STRIP_AFTER = 56.dp

/** Поля шапки как в макетах: 28 dp от края (16 — у списка, ещё 12 — у шапки до D4). */
private val HEADER_EXTRA_PADDING = 12.dp

/** «Найдено 12 песен / 136 альбомов / 56 артистов / 20 авторов», «Ничего не нашлось» (D3.2). */
@Composable
private fun foundCount(section: LibraryPage, count: Int): String {
    if (count == 0) return stringResource(R.string.library_found_nothing)
    val formatted = remember(count) { NumberFormat.getIntegerInstance().format(count) }
    return pluralStringResource(
        when (section) {
            LibraryPage.TRACKS -> R.plurals.library_found_songs
            LibraryPage.ALBUMS -> R.plurals.library_found_albums
            LibraryPage.ARTISTS -> R.plurals.library_found_artists
            LibraryPage.ALBUM_ARTISTS -> R.plurals.library_found_album_artists
        },
        count,
        formatted,
    )
}

@Composable
private fun SearchNotFoundState(modifier: Modifier = Modifier) {
    EnoStateView(
        pose = BanditPose.THINKING,
        title = stringResource(R.string.state_not_found_title),
        message = stringResource(R.string.state_not_found_message),
        modifier = modifier,
    )
}

@Composable
private fun MusicMissingState(
    onOpenSettings: () -> Unit,
    onRefreshLibrary: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Refreshing in place is strictly better than sending the user to Settings: the
    // empty library is exactly the moment they suspect the app missed new files.
    val refresh = onRefreshLibrary
    EnoStateView(
        pose = BanditPose.BOOKS,
        title = stringResource(R.string.state_music_missing_title),
        message = stringResource(R.string.state_music_missing_message),
        secondaryAction = EnoStateAction(
            label = stringResource(
                if (refresh != null) R.string.state_music_missing_refresh
                else R.string.state_music_missing_action,
            ),
            onClick = refresh ?: onOpenSettings,
        ),
        modifier = modifier,
    )
}

@Composable
private fun LibraryFailedState(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    EnoStateView(
        pose = BanditPose.THINKING,
        title = stringResource(R.string.state_library_failed_title),
        message = stringResource(R.string.state_library_failed_message),
        secondaryAction = EnoStateAction(
            label = stringResource(R.string.state_library_failed_action),
            onClick = onRetry,
        ),
        modifier = modifier,
    )
}

private val SEARCH_NOT_FOUND_STATE_TOP = 176.dp
private val MUSIC_MISSING_STATE_TOP = 126.dp

@Composable
private fun sectionCount(section: LibraryPage, count: Int): String {
    val formatted = remember(count) { NumberFormat.getIntegerInstance().format(count) }
    return pluralStringResource(
        when (section) {
            LibraryPage.TRACKS -> R.plurals.library_songs_count
            LibraryPage.ALBUMS -> R.plurals.library_albums_count
            LibraryPage.ARTISTS -> R.plurals.library_artists_count
            LibraryPage.ALBUM_ARTISTS -> R.plurals.library_album_artists_count
        },
        count,
        formatted,
    )
}

/** Раскрытое поле поиска на месте заголовка: пилюля `surface2` 48 dp, значок, крестик. */
@Composable
private fun LibrarySearchField(
    value: String,
    hint: String,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp).height(52.dp)
            .background(EnoColors.surface2, EnoRadii.full)
            .padding(start = 16.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(EnoIcons.SEARCH.outline),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = EnoColors.textSecondary,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = EnoColors.text),
            cursorBrush = SolidColor(EnoColors.accentText),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(hint, style = MaterialTheme.typography.bodyLarge, color = EnoColors.textSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        EnoRoundButton(
            icon = EnoIcons.CLOSE,
            contentDescription = stringResource(R.string.ui_search_close),
            filled = false,
            onClick = onClose,
        )
    }
}
