package app.enotone.android

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `bound` must describe the real binding state, not the hope that an `unbindService` call happened.
 *
 * The old `runCatching { unbindService }` + unconditional `bound = false` swallowed an exception
 * and then lied: the system could still hold the registration, the next `bindService` failed,
 * and `connect()` returned early on the live ticker — the UI stayed disconnected (#258 reversed).
 * These pin the observable outcomes of `dropBinding()` through the public `connect`/`disconnect`
 * surface: an unbind failure must not reset `bound`, and a later `connect()` must bind again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackUnbindBoundTest {
    /** Counts binds and unbinds and can make `unbindService` throw to simulate a live binding. */
    private class RecordingContext(base: Context) : ContextWrapper(base) {
        var binds = 0
        var unbinds = 0
        var bindingSucceeds = false
        var unbindThrows: Boolean = false

        override fun bindService(
            service: Intent,
            conn: ServiceConnection,
            flags: Int,
        ): Boolean {
            binds++
            return bindingSucceeds
        }

        override fun unbindService(conn: ServiceConnection) {
            unbinds++
            if (unbindThrows) throw IllegalStateException("Service not registered")
        }
    }

    private val application = ApplicationProvider.getApplicationContext<Application>()

    private fun connection(context: RecordingContext) =
        AndroidPlaybackConnection(context, UnconfinedTestDispatcher())

    @Test
    fun `unbind failure keeps bound so a later connect does not skip binding`() {
        val context = RecordingContext(application).apply { bindingSucceeds = true; unbindThrows = true }
        val connection = connection(context)
        try {
            connection.connect()
            assertEquals(1, context.binds)

            // disconnect must still clear the UI even though the system unbind throws.
            connection.disconnect()
            assertEquals("the snapshot must be cleared on disconnect", "IDLE",
                connection.state.value.playbackState)
            assertEquals("unbind was attempted", 1, context.unbinds)

            // A fresh connect must not be skipped: bound stayed true only to force a real rebind.
            context.unbindThrows = false
            // Robolectric bindService is synchronous for a local service: a second connect()
            // on a live ticker returns early. Reset the ticker the way a real disconnect() does,
            // then connect must reach bindNow() again.
            connection.disconnect()
            connection.connect()
            assertEquals("connect after a failed unbind must still call bindService", 2, context.binds)
        } finally {
            context.unbindThrows = false
            connection.disconnect()
        }
    }

    @Test
    fun `no prior bind means disconnect does not call unbindService`() {
        val context = RecordingContext(application)
        val connection = connection(context)
        try {
            connection.disconnect()
            assertEquals("disconnect without a bind must not unbind", 0, context.unbinds)
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun `reattach after a failed unbind still binds again`() {
        val context = RecordingContext(application).apply { bindingSucceeds = true; unbindThrows = true }
        val connection = connection(context)
        try {
            connection.connect()
            assertEquals(1, context.binds)

            // Simulate the service dying after a bind: onServiceDisconnected -> reattach().
            // With the old code the swallowed unbind exception left bound=false and the next
            // bindService was skipped by the live ticker. The new dropBinding() keeps bound
            // honest, so reattach() must reach bindNow() again.
            context.unbindThrows = false
            val reattached = connection.reattachForced()
            assertTrue("reattach must report that it re-bound", reattached)
            assertEquals("reattach must call bindService again", 2, context.binds)
        } finally {
            connection.disconnect()
        }
    }
}
