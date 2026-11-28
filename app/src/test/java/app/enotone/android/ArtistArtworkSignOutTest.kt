package app.enotone.android

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.enotone.library.LibrarySnapshotPlanner
import app.enotone.network.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * ADR-0107: the performer-portrait catalogue is removed in the same sign-out
 * step as album covers, before credentials are cleared. AccountSignOutTest keeps
 * covering the step order (Keystore stays last).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArtistArtworkSignOutTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private object NoNetwork : NetworkMonitor {
        override val hasValidatedInternet = MutableStateFlow(false)
        override fun close() = Unit
    }

    @Test fun accountArtworkDeletionClearsBothCatalogues() = runBlocking {
        val albumDirectory = File(context.filesDir, "enotone-artwork-v2").apply { deleteRecursively() }
        val artistDirectory = File(context.filesDir, ARTIST_ARTWORK_DIRECTORY).apply { deleteRecursively() }
        assertTrue(albumDirectory.mkdirs())
        assertTrue(artistDirectory.mkdirs())
        File(albumDirectory, "art-fixture.webp").writeBytes(ByteArray(8))
        File(artistDirectory, "art-fixture.webp").writeBytes(ByteArray(8))

        val container = AppContainer(
            context = context,
            io = Dispatchers.Unconfined,
            main = Dispatchers.Unconfined,
            networkMonitor = NoNetwork,
        )
        val email = "synthetic@example.test"
        val port = AndroidAccountSignOutPort(context, container, email)
        port.deleteArtwork(LibrarySnapshotPlanner.accountKey(email))

        assertFalse("album catalogue must be removed", albumDirectory.exists())
        assertFalse("artist catalogue must be removed with it", artistDirectory.exists())
    }
}
