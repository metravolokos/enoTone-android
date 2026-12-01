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
class AccountSettingsViewModelTest {

    @Test fun `successful verification persists and failed verification does not`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.onEmailChanged("example@invalid.test")
            model.onPasswordChanged("secret")
            model.onFolderChanged("AllMusic")
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals(0, fake.saves)
            assertFalse(model.state.value.loggedIn)
            fake.accepted = true
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals(1, fake.saves)
            assertTrue(model.state.value.loggedIn)
            assertEquals(1, model.state.value.verifiedVersion)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `saved login restores on startup`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway()
            fake.persisted = StoredWebDavLogin("example@invalid.test", "secret")
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            assertEquals("example@invalid.test", model.state.value.email)
            assertEquals("secret", model.state.value.password)
            assertTrue(model.state.value.loggedIn)
            assertFalse(model.state.value.restoring)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `empty credential restore is distinguished from failure and reauthentication`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val cleanInstall = AccountSettingsViewModel(FakeAccountSettingsGateway())
            advanceUntilIdle()
            assertTrue(cleanInstall.state.value.restoreCompletedWithoutCredentials)

            val restoreFailure = AccountSettingsViewModel(FakeAccountSettingsGateway().apply { restoreFails = true })
            advanceUntilIdle()
            assertEquals(AccountError.RESTORE, restoreFailure.state.value.error)
            assertFalse(restoreFailure.state.value.restoreCompletedWithoutCredentials)

            val reauthenticationWithoutSavedLogin = AccountSettingsViewModel(FakeAccountSettingsGateway().apply {
                reauthentication = true
            })
            advanceUntilIdle()
            assertEquals("", reauthenticationWithoutSavedLogin.state.value.email)
            assertFalse(reauthenticationWithoutSavedLogin.state.value.restoreCompletedWithoutCredentials)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `restored login marked for reauthentication is shown as a fresh login form`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("example@invalid.test", "old-secret")
                reauthentication = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            assertEquals("example@invalid.test", model.state.value.email)
            assertEquals("", model.state.value.password)
            assertFalse(model.state.value.loggedIn)
            assertNull(model.state.value.active)
            assertNull(model.state.value.libraryLogin)
            assertEquals("example@invalid.test", model.state.value.reauthenticationEmail)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `reauthentication rejects another email and keeps the saved account unchanged`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val original = StoredWebDavLogin("example@invalid.test", "old-secret")
            val fake = FakeAccountSettingsGateway().apply {
                persisted = original
                accepted = true
                reauthentication = true
                tracks = 27
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()

            model.onPasswordChanged("new-secret")
            model.onEmailChanged("other@invalid.test")
            assertEquals(original.email, model.state.value.email)
            assertEquals(AccountError.OTHER_ACCOUNT, model.state.value.error)
            model.verifyConnection()
            advanceUntilIdle()

            assertEquals(0, fake.verifyCalls)
            assertEquals(0, fake.saves)
            assertEquals(original, fake.persisted)
            assertEquals(27, fake.tracks)
            assertTrue(fake.reauthentication)
            assertFalse(model.state.value.loggedIn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `reauthentication succeeds for the pinned email`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("example@invalid.test", "old-secret")
                accepted = true
                reauthentication = true
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.onPasswordChanged("new-secret")
            model.verifyConnection()
            advanceUntilIdle()

            assertEquals(1, fake.verifyCalls)
            assertEquals(1, fake.saves)
            assertEquals(StoredWebDavLogin("example@invalid.test", "new-secret"), fake.persisted)
            assertNull(model.state.value.reauthenticationEmail)
            assertTrue(model.state.value.loggedIn)
            assertFalse(fake.reauthentication)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `requesting reauthentication keeps the saved account but blocks it as working login`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("example@invalid.test", "secret")
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.requestReauthentication()
            advanceUntilIdle()
            assertTrue(fake.reauthentication)
            assertEquals("example@invalid.test", model.state.value.email)
            assertEquals("", model.state.value.password)
            assertNull(model.state.value.libraryLogin)
            assertEquals(StoredWebDavLogin("example@invalid.test", "secret"), fake.persisted)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `credential rejection is distinguishable from an unavailable cloud`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                verificationResult = AccountVerificationResult.CREDENTIALS_REJECTED
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.onEmailChanged("example@invalid.test")
            model.onPasswordChanged("wrong")
            model.onFolderChanged("AllMusic")
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals(AccountError.CREDENTIALS_REJECTED, model.state.value.error)
            assertFalse(model.state.value.loggedIn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `enter again clears the rejected password but keeps the email`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                verificationResult = AccountVerificationResult.CREDENTIALS_REJECTED
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            model.onEmailChanged("example@invalid.test")
            model.onPasswordChanged("wrong")
            model.onFolderChanged("AllMusic")
            model.verifyConnection()
            advanceUntilIdle()
            assertEquals(AccountError.CREDENTIALS_REJECTED, model.state.value.error)

            // «Ввести заново» обязано очистить отклонённый пароль: иначе Connect отправит
            // то же значение, и кнопка выглядит декоративной.
            model.clearPasswordForRetry()
            advanceUntilIdle()

            assertEquals("", model.state.value.password)
            assertEquals("example@invalid.test", model.state.value.email)
            assertNull("ошибка снимается вместе с паролем", model.state.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `enter again does not clear a password while signed in`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = FakeAccountSettingsGateway().apply {
                persisted = StoredWebDavLogin("example@invalid.test", "secret")
            }
            val model = AccountSettingsViewModel(fake)
            advanceUntilIdle()
            val before = model.state.value.password

            // Во время активного входа секрет менять нельзя — только на экране ошибки.
            model.clearPasswordForRetry()
            advanceUntilIdle()

            assertEquals(before, model.state.value.password)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
