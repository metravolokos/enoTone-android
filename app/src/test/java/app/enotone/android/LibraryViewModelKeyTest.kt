package app.enotone.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * ADR-0106 ViewModel-key identity. A 32-bit URL hash collided for `Aa`/`BB`, so
 * switching folders could reuse the previous instance and keep loading the old
 * source. The SHA-256 key must change per folder and stay stable per credential
 * and endpoint tuple.
 */
class LibraryViewModelKeyTest {
    private val email = "user@example.test"
    private val password = "app-password"
    private val origin = "https://webdav.cloud.mail.ru"

    @Test fun identicalCredentialsAndFolderProduceTheSameKey() {
        assertEquals(
            libraryViewModelKey(email, password, SourceEndpoint(origin, "/MP3/Collection")),
            libraryViewModelKey(email, password, SourceEndpoint(origin, "/MP3/Collection")),
        )
    }

    @Test fun collidingFolderHashesStillProduceDifferentKeys() {
        val a = SourceEndpoint(origin, "/Aa")
        val b = SourceEndpoint(origin, "/BB")
        // The regression this guards: rootUrl.hashCode() collided for these two, so a
        // folder switch reused the previous ViewModel and kept loading the old source.
        assertEquals(a.rootUrl.hashCode(), b.rootUrl.hashCode())
        assertNotEquals(
            libraryViewModelKey(email, password, a),
            libraryViewModelKey(email, password, b),
        )
    }

    @Test fun defaultAndCustomFoldersProduceDifferentKeys() {
        assertNotEquals(
            libraryViewModelKey(email, password, SourceEndpoint.MAILRU_ALL_MUSIC),
            libraryViewModelKey(email, password, SourceEndpoint(origin, "/MP3/Collection")),
        )
    }

    @Test fun differentCredentialsForTheSameFolderProduceDifferentKeys() {
        val endpoint = SourceEndpoint(origin, "/MP3/Collection")
        assertNotEquals(
            libraryViewModelKey(email, password, endpoint),
            libraryViewModelKey(email, "other-password", endpoint),
        )
    }
}
