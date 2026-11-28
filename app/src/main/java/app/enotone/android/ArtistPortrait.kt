package app.enotone.android

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.enotone.android.core.ui.component.EnoLetterAvatar

/** Semantic markers of the two portrait states; neither changes the visual design. */
internal const val ARTIST_PORTRAIT_TAG = "artist-portrait"
internal const val ARTIST_AVATAR_TAG = "artist-avatar"

/**
 * Performer portrait from the ArtistCover folder (ADR-0107), following the same
 * peek → cached → on-demand chain as album artwork. The first frame comes from RAM,
 * so returning to a disposed row never flashes the placeholder. Without a portrait
 * the approved EnoLetterAvatar stays exactly as before; an album cover is never
 * substituted for a performer image.
 */
@Composable
internal fun ArtistPortrait(
    name: String?,
    repository: ArtistArtworkRepository?,
    sidePx: Int,
    size: Dp,
    allowNetwork: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var portrait by remember(name, repository, sidePx) {
        mutableStateOf<Bitmap?>(repository?.peekArtist(name, sidePx))
    }
    LaunchedEffect(name, repository, sidePx, allowNetwork) {
        val repo = repository ?: return@LaunchedEffect
        val cached = repo.cachedArtistCover(name, sidePx)
        if (cached != null) {
            portrait = cached
        } else if (allowNetwork) {
            // Definitive miss or a registered file without a local master: this is the
            // only place a bounded WebDAV GET may start, and only for a visible row.
            repo.artistCover(name, sidePx)?.let { portrait = it }
        }
    }
    val bitmap = portrait
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null, // The performer's name is already on the screen.
            modifier = modifier.size(size).clip(CircleShape).testTag(ARTIST_PORTRAIT_TAG)
                // The row is clickable and merges descendants; keep the portrait as a
                // semantics border so its state stays observable in UI tests.
                .semantics(mergeDescendants = true) {},
            contentScale = ContentScale.Crop,
        )
    } else {
        EnoLetterAvatar(
            name = name.orEmpty(),
            contentDescription = name.orEmpty(),
            modifier = modifier.testTag(ARTIST_AVATAR_TAG),
            size = size,
        )
    }
}
