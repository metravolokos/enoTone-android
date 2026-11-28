package app.enotone.android

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.enotone.android.core.ui.component.EnoAction
import app.enotone.android.core.ui.component.EnoActionSheet
import app.enotone.android.core.ui.component.EnoActionSheetHeader
import app.enotone.android.core.ui.component.EnoIcons
import app.enotone.library.LibraryPage
import app.enotone.library.OfflineTrackRow

/** Один лист для «⋮» и долгого нажатия во всех списках песен. */
@Composable
internal fun TrackActionsHost(
    track: OfflineTrackRow,
    groupIndex: LibraryGroupIndex,
    actions: LibraryScreenActions,
    currentDetail: LibraryDetail?,
    artworkCatalog: AlbumArtworkCatalog,
    artworkRepository: ArtworkPreviewRepository,
    accountEmail: String,
    appPassword: String,
    onDismiss: () -> Unit,
    onOpenDetail: (LibraryDetail) -> Unit,
    onRequestDetail: ((LibraryPage) -> Unit)? = null,
    /** Источник обложки: папка выбранного аккаунта, иначе обложка чужой папки не найдётся (ADR-0106). */
    endpoint: SourceEndpoint = SourceEndpoint.MAILRU_ALL_MUSIC,
) {
    val targets = remember(track, groupIndex, currentDetail) {
        TrackActionPlanner.targets(track, groupIndex, currentDetail)
    }
    val navigation = if (onRequestDetail != null) listOfNotNull(
        track.album?.takeIf { it.isNotBlank() }?.let {
            EnoAction(EnoIcons.ALBUMS, stringResource(R.string.song_action_go_album)) {
                onRequestDetail(LibraryPage.ALBUMS)
            }
        },
        track.artist?.takeIf { it.isNotBlank() }?.let {
            EnoAction(EnoIcons.ARTISTS, stringResource(R.string.song_action_go_artist)) {
                onRequestDetail(LibraryPage.ARTISTS)
            }
        },
    ) else listOfNotNull(
        targets.album?.let { group ->
            EnoAction(
                EnoIcons.ALBUMS,
                stringResource(R.string.song_action_go_album),
            ) { onOpenDetail(LibraryDetail.Album(group.key)) }
        },
        targets.artist?.let { group ->
            EnoAction(
                EnoIcons.ARTISTS,
                stringResource(R.string.song_action_go_artist),
            ) { onOpenDetail(LibraryDetail.Artist(group.key)) }
        },
    )
    EnoActionSheet(
        header = EnoActionSheetHeader(
            title = track.title,
            subtitle = listOfNotNull(track.artist, track.album).joinToString(" · "),
            artwork = {
                TrackArtworkThumbnail(
                    trackId = track.id,
                    artworkGroup = artworkCatalog.byTrackId[track.id],
                    repository = artworkRepository,
                    accountEmail = accountEmail,
                    appPassword = appPassword,
                    allowNetwork = false,
                    size = 56.dp,
                    endpoint = endpoint,
                )
            },
        ),
        groups = listOf(queueActions(listOf(track), actions), navigation),
        onDismiss = onDismiss,
    )
}
