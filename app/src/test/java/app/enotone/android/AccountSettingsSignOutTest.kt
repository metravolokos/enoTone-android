package app.enotone.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountSettingsSignOutTest {
    @Test fun `confirmation cancel keeps data and failed sign out can retry`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            fake.persisted = StoredWebDavLogin("example@invalid.test", "secret")
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.requestSignOut()
            advanceUntilIdle()
            assertEquals(12, model.state.value.trackCount)
            model.cancelSignOut()
            assertEquals(0, fake.exitCalls)
            fake.failExit = true
            model.requestSignOut()
            advanceUntilIdle()
            model.confirmSignOut()
            advanceUntilIdle()
            assertEquals(1, fake.exitCalls)
            assertTrue(model.state.value.loggedIn)
            fake.failExit = false
            model.requestSignOut()
            advanceUntilIdle()
            model.confirmSignOut()
            advanceUntilIdle()
            assertFalse(model.state.value.loggedIn)
            assertEquals("", model.state.value.password)
            assertEquals(1, model.state.value.signedOutVersion)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `working login is only the verified one and form edits never reach it`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            fake.persisted = StoredWebDavLogin("saved@invalid.test", "saved")
            val model = AccountSettingsViewModel(fake)
            // Правка во время восстановления не становится рабочим входом.
            model.onEmailChanged("typed-without-at")
            model.onPasswordChanged("typed")
            advanceUntilIdle()
            assertEquals(StoredWebDavLogin("saved@invalid.test", "saved"), model.state.value.workingLogin)
            assertEquals("saved@invalid.test", model.state.value.email)
            // После входа поля не редактируются вовсе.
            model.onEmailChanged("other@invalid.test")
            model.onPasswordChanged("wrong")
            assertEquals("saved@invalid.test", model.state.value.email)
            assertEquals(StoredWebDavLogin("saved@invalid.test", "saved"), model.state.value.workingLogin)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `unverified form never becomes working login`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.onEmailChanged("new@invalid.test")
            model.onPasswordChanged("secret")
            model.onFolderChanged("AllMusic")
            assertNull(model.state.value.workingLogin)
            model.verifyConnection()
            advanceUntilIdle()
            assertNull(model.state.value.workingLogin)
            fake.accepted = true
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals(StoredWebDavLogin("new@invalid.test", "secret"), model.state.value.workingLogin)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `failed sign out blocks working and library login until retry succeeds`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            fake.persisted = StoredWebDavLogin("example@invalid.test", "secret")
            fake.failExit = true
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.requestSignOut()
            advanceUntilIdle()
            model.confirmSignOut()
            advanceUntilIdle()
            assertTrue(model.state.value.loggedIn)
            assertTrue(model.state.value.signOutFailed)
            assertNull(model.state.value.workingLogin)
            assertNull(model.state.value.libraryLogin)
            fake.failExit = false
            model.requestSignOut()
            advanceUntilIdle()
            model.confirmSignOut()
            advanceUntilIdle()
            assertFalse(model.state.value.signOutFailed)
            assertFalse(model.state.value.loggedIn)
            assertNull(model.state.value.active)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `pending sign out from previous process blocks restored login`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            fake.persisted = StoredWebDavLogin("example@invalid.test", "secret")
            fake.pending = true
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            assertTrue(model.state.value.loggedIn)
            assertTrue(model.state.value.signOutFailed)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
            assertNull(model.state.value.workingLogin)
            model.requestSignOut()
            advanceUntilIdle()
            assertTrue(model.state.value.showConfirmation)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `undecryptable saved login asks to sign in instead of crashing`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { restoreFails = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            assertFalse(model.state.value.loggedIn)
            assertFalse(model.state.value.restoring)
            assertEquals(AccountError.RESTORE, model.state.value.error)
            assertNull(model.state.value.workingLogin)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `undecryptable vault with pending sign out is not treated as empty`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                pending = true
                restoreFails = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertTrue(model.state.value.signOutFailed)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
            assertFalse(model.state.value.loggedIn)
            assertFalse(model.state.value.restoreCompletedWithoutCredentials)
            assertNull(model.state.value.workingLogin)
            // Recovery is now attempted even when the vault cannot be read: only it can
            // tell whether a durable cleanup proof exists. Without a proof it returns
            // false and the state stays blocked, which is what matters here.
            assertEquals(1, fake.recoverCalls)
            assertTrue(model.state.value.signOutFailed)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
            assertEquals(0, fake.verifyCalls)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `confirmed cleanup with empty vault reopens login after idempotent recovery`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                pending = true
                recoverPending = true
                provider = CloudProvider.YANDEX
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertEquals(1, fake.recoverCalls)
            assertFalse(model.state.value.loggedIn)
            assertFalse(model.state.value.signOutFailed)
            assertEquals("the recovered source is the one the user last chose",
                CloudProvider.YANDEX, model.state.value.provider)
            assertNull(model.state.value.active)
            assertFalse(model.state.value.restoring)
            assertEquals(
                FirstRunPhase.LOGIN,
                FirstRunPhasePlanner.plan(
                    FirstRunPlanningState(
                        signOutPending = false,
                        hasLogin = model.state.value.active != null,
                        firstRunCompleted = false,
                    ),
                ).phase,
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `empty vault without cleanup proof stays blocked and cannot start a new login`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                pending = true
                accepted = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertTrue(model.state.value.signOutFailed)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
            assertEquals("", model.state.value.email)
            assertEquals("", model.state.value.password)
            model.onEmailChanged("new@invalid.test")
            model.onPasswordChanged("secret")
            model.dismissError()
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals("", model.state.value.email)
            assertEquals("", model.state.value.password)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
            assertEquals(0, fake.verifyCalls)
            assertEquals(0, fake.saves)
            assertNull(model.state.value.workingLogin)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `ordinary login still verifies and persists credentials`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onEmailChanged("new@invalid.test")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("AllMusic")
            model.verifyConnection()
            advanceUntilIdle()

            assertTrue(model.state.value.loggedIn)
            assertFalse(model.state.value.signOutFailed)
            assertEquals(1, fake.verifyCalls)
            assertEquals(1, fake.saves)
            assertEquals(StoredWebDavLogin("new@invalid.test", "app-password"),
                model.state.value.workingLogin)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `durable cleanup proof outranks an unreadable vault`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            // Regression: sign-out completed, proof was written, then the Keystore key
            // became unreadable (PIN change, restore from backup). restore() threw, so the
            // old gate (pending && saved == null) never ran recovery and the user was left
            // on a screen claiming the login was kept, with no sign-out button anywhere.
            val fake = FakeAccountSettingsGateway().apply {
                pending = true
                recoverPending = true
                restoreFails = true
                provider = CloudProvider.YANDEX
                persisted = StoredWebDavLogin("example@invalid.test", "secret")
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertEquals("recovery must run despite the unreadable vault", 1, fake.recoverCalls)
            assertEquals(null, model.state.value.error)
            assertFalse("the dead end must be gone", model.state.value.signOutFailed)
            assertEquals("the recovered source is published even on the catch path",
                CloudProvider.YANDEX, model.state.value.provider)
            assertFalse("marker is cleared by recovery", fake.pending)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `without a proof an unreadable vault still blocks and reports`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            // No proof means the cleanup state is unknown: fail-closed is correct here.
            val fake = FakeAccountSettingsGateway().apply {
                pending = true
                recoverPending = false
                restoreFails = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            // One attempt is correct: the attempt itself is how the code discovers that
            // no proof exists. What must hold is the blocked outcome, not a zero counter.
            assertEquals(1, fake.recoverCalls)
            assertEquals(AccountError.SIGN_OUT, model.state.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `folder edit is stored before login and ignored once logged in`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onFolderChanged("MP3/Моя музыка")
            assertEquals("MP3/Моя музыка", model.state.value.folder)

            model.onEmailChanged("new@invalid.test")
            model.onPasswordChanged("app-password")
            model.verifyConnection()
            advanceUntilIdle()
            assertTrue(model.state.value.loggedIn)

            model.onFolderChanged("Other")
            assertEquals("the source folder cannot be edited while signed in",
                "MP3/Моя музыка", model.state.value.folder)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `invalid folder is rejected before any probe or save`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            for (bad in listOf("   ", "..", "https://evil.example/Music")) {
                model.onEmailChanged("new@invalid.test")
                model.onPasswordChanged("app-password")
                model.onFolderChanged(bad)
                model.verifyConnection()
                advanceUntilIdle()

                assertEquals("folder '$bad' must be rejected", AccountError.BAD_FOLDER, model.state.value.error)
                assertEquals(0, fake.verifyCalls)
                assertEquals(0, fake.saves)
                assertFalse(model.state.value.loggedIn)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `successful verification saves the endpoint derived from the folder`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onEmailChanged("new@invalid.test")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("MP3/Моя музыка")
            model.verifyConnection()
            advanceUntilIdle()

            val expected = SourceEndpoint.ofUserFolder(
                SourceEndpoint.MAILRU_ALL_MUSIC.origin, "MP3/Моя музыка")
            assertEquals(expected, fake.verifiedEndpoint)
            assertEquals(expected, fake.savedEndpoint)
            assertEquals(expected, model.state.value.workingLogin?.endpoint)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `reauthentication preserves the saved custom folder and endpoint`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val custom = SourceEndpoint.ofUserFolder(
                SourceEndpoint.MAILRU_ALL_MUSIC.origin, "MP3/Моя музыка")
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("example@invalid.test", "old-secret", custom)
                accepted = true
                reauthentication = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertEquals("MP3/Моя музыка", model.state.value.folder)

            model.onPasswordChanged("new-secret")
            model.verifyConnection()
            advanceUntilIdle()

            assertEquals("a re-login must use the saved source", custom, fake.verifiedEndpoint)
            assertEquals(custom, fake.savedEndpoint)
            assertEquals(custom, model.state.value.workingLogin?.endpoint)
            assertFalse("no sign-out happens during reauthentication", model.state.value.signOutFailed)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `yandex provider builds the yandex endpoint and accepts a login without at`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onProviderChanged(CloudProvider.YANDEX)
            model.onEmailChanged("yandex-login")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("Music")
            model.verifyConnection()
            advanceUntilIdle()

            val expected = SourceEndpoint.ofUserFolder(CloudProvider.YANDEX.origin, "Music")
            assertEquals(expected, fake.verifiedEndpoint)
            assertEquals(expected, fake.savedEndpoint)
            assertEquals(CloudProvider.YANDEX, model.state.value.provider)
            assertTrue(model.state.value.loggedIn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `provider change clears the previously typed folder and password`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = AccountSettingsViewModel(FakeAccountSettingsGateway())
            advanceUntilIdle()

            model.onEmailChanged("listener@example.test")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("AllMusic")
            assertEquals("AllMusic", model.state.value.folder)

            model.onProviderChanged(CloudProvider.YANDEX)
            assertEquals(CloudProvider.YANDEX, model.state.value.provider)
            assertEquals("a folder belongs to one provider and must be retyped", "",
                model.state.value.folder)
            assertEquals("a secret typed for one provider must not be sent to another", "",
                model.state.value.password)
            assertEquals("the typed login is kept for the new provider",
                "listener@example.test", model.state.value.email)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `provider preference is written before the credential vault`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onProviderChanged(CloudProvider.YANDEX)
            model.onEmailChanged("yandex-login")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("Music")
            model.verifyConnection()
            advanceUntilIdle()

            assertEquals(listOf("setSourceProvider:YANDEX", "save"), fake.events)
            assertEquals(1, fake.saves)
            assertTrue(model.state.value.loggedIn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `failed provider write prevents saving the credential vault`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                accepted = true
                failSetProvider = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onEmailChanged("listener@example.test")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("AllMusic")
            model.verifyConnection()
            advanceUntilIdle()

            assertEquals("the vault must not be written without the provider marker", 0, fake.saves)
            assertEquals(listOf<String>(), fake.events)
            assertEquals(AccountError.STORAGE, model.state.value.error)
            assertFalse(model.state.value.loggedIn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `reauthentication restores the yandex provider from the saved endpoint`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val yandex = SourceEndpoint.ofUserFolder(CloudProvider.YANDEX.origin, "Music")
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("yandex-login", "old-secret", yandex)
                reauthentication = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertEquals(CloudProvider.YANDEX, model.state.value.provider)
            assertEquals("Music", model.state.value.folder)
            assertEquals("yandex-login", model.state.value.reauthenticationEmail)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `sign out keeps the chosen provider and clears the folder`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { accepted = true }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onProviderChanged(CloudProvider.YANDEX)
            model.onEmailChanged("yandex-login")
            model.onPasswordChanged("app-password")
            model.onFolderChanged("Music")
            model.verifyConnection()
            advanceUntilIdle()
            assertTrue(model.state.value.loggedIn)

            model.requestSignOut()
            advanceUntilIdle()
            model.confirmSignOut()
            advanceUntilIdle()

            assertFalse(model.state.value.loggedIn)
            assertEquals(CloudProvider.YANDEX, model.state.value.provider)
            assertEquals("", model.state.value.folder)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `empty vault restores the provider chosen before sign out`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply { provider = CloudProvider.YANDEX }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            assertEquals(CloudProvider.YANDEX, model.state.value.provider)
            assertEquals("", model.state.value.folder)
            assertTrue(model.state.value.restoreCompletedWithoutCredentials)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
