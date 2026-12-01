package app.enotone.android

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #317: у медиатеки живёт ровно один ViewModel для текущего ключа
 * аккаунта/папки. Смена ключа очищает предыдущий экземпляр (его
 * `viewModelScope` отменяется), а обычная рекомпозиция не пересоздаёт
 * текущий.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryViewModelHostTest {
    @get:Rule val rule = createComposeRule()

    private class FakeVm : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    private class ScopedVm : ViewModel() {
        var cleared = false
        val job: Job = viewModelScope.launch { awaitCancellation() }

        override fun onCleared() {
            cleared = true
        }
    }

    private class RecordingFactory<T : ViewModel>(private val create: () -> T) : ViewModelProvider.Factory {
        val created = mutableListOf<T>()

        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM {
            val vm = create()
            created += vm
            @Suppress("UNCHECKED_CAST")
            return vm as VM
        }
    }

    @Test fun changingTheFolderKeyClearsThePreviousViewModel() {
        val factory = RecordingFactory { FakeVm() }
        val key = mutableStateOf("library:first")
        var current: FakeVm? = null

        rule.setContent {
            current = rememberKeyedViewModel(key.value, factory, FakeVm::class.java)
        }
        rule.waitForIdle()

        val first = factory.created.single()
        assertSame(first, current)
        assertFalse(first.cleared)

        rule.runOnIdle { key.value = "library:second" }
        rule.waitForIdle()

        assertEquals(2, factory.created.size)
        val second = factory.created[1]
        assertTrue(first.cleared)
        assertFalse(second.cleared)
        assertSame(second, current)
    }

    @Test fun unrelatedRecompositionKeepsTheSameInstance() {
        val factory = RecordingFactory { FakeVm() }
        val key = mutableStateOf("library:stable")
        val counter = mutableStateOf(0)
        var current: FakeVm? = null

        rule.setContent {
            counter.value
            current = rememberKeyedViewModel(key.value, factory, FakeVm::class.java)
        }
        rule.waitForIdle()

        val first = factory.created.single()
        assertSame(first, current)

        rule.runOnIdle { counter.value++ }
        rule.waitForIdle()

        assertEquals(1, factory.created.size)
        assertSame(first, current)
        assertFalse(first.cleared)
    }

    @Test fun changingTheKeyCancelsThePreviousViewModelScope() {
        val factory = RecordingFactory { ScopedVm() }
        val key = mutableStateOf("library:first")
        var current: ScopedVm? = null

        rule.setContent {
            current = rememberKeyedViewModel(key.value, factory, ScopedVm::class.java)
        }
        rule.waitForIdle()

        val first = factory.created.single()
        assertFalse(first.job.isCancelled)

        rule.runOnIdle { key.value = "library:second" }
        rule.waitForIdle()

        assertEquals(2, factory.created.size)
        assertTrue(first.cleared)
        assertTrue(first.job.isCancelled)
        assertFalse(factory.created[1].job.isCancelled)
        assertSame(factory.created[1], current)
    }
}
