package app.enotone.android

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/**
 * Activity-scoped owner of the library ViewModel store (#317). The Activity store keeps one
 * host for the whole Activity lifetime; the host keeps exactly one LibraryViewModel for the
 * current account/folder key and clears the previous one when the key changes, so stale
 * instances stop reading Room instead of piling up until the Activity dies.
 */
internal class LibraryViewModelHost : ViewModel(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    private var activeKey: String? = null

    /** Keeps only the ViewModel of [key]; any other keyed instance is cleared. */
    fun useKey(key: String) {
        if (key == activeKey) return
        viewModelStore.clear()
        activeKey = key
    }

    override fun onCleared() {
        activeKey = null
        viewModelStore.clear()
    }

    companion object {
        /** Stable Activity-store key: the host itself never depends on credentials. */
        const val HOST_KEY = "library-view-model-host"
    }
}

/**
 * ViewModel of [viewModelClass] for [key], with at most one instance alive at a time:
 * the previous key's instance is cleared (its `onCleared`/`viewModelScope` cancellation runs)
 * as soon as [key] changes. The host survives configuration changes via the Activity store.
 * The clear must stay in the composition, before the `ViewModelProvider` call: a
 * deferred clear (`SideEffect`/`LaunchedEffect`) would run after the new instance is created
 * and would cancel it. `remember` therefore returns the provider, and the clear runs inside
 * the remember block ahead of the provider lookup.
 */
@Composable
internal fun <VM : ViewModel> rememberKeyedViewModel(
    key: String,
    factory: ViewModelProvider.Factory,
    viewModelClass: Class<VM>,
): VM {
    val host: LibraryViewModelHost = viewModel(
        factory = viewModelFactory { initializer { LibraryViewModelHost() } },
        key = LibraryViewModelHost.HOST_KEY,
    )
    // The clear must run before the lookup that creates the VM: a deferred clear would
    // cancel the instance this composition just got.
    val provider = remember(host, key, factory) {
        host.useKey(key)
        ViewModelProvider(host, factory)
    }
    return provider[viewModelClass]
}
