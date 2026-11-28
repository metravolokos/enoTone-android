package app.enotone.android

import kotlinx.coroutines.sync.Semaphore

/**
 * The two bounded image download slots shared by album and artist artwork
 * (ADR-0067, ADR-0107). Album covers and performer portraits never compete for
 * more than two concurrent WebDAV image transfers.
 */
internal object ArtworkDownloadSlots {
    val slots: Semaphore = Semaphore(2)
}
