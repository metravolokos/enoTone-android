package app.enotone.android

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import app.enotone.android.core.ui.theme.EnoToneTheme as EnoTheme

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w377dp-h816dp-xxxhdpi")
class FirstRunProviderUiTest {
    @get:Rule val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun providerSelectionSwitchesLoginLabelAndHint() {
        val changes = mutableListOf<CloudProvider>()
        rule.setContent {
            EnoTheme(darkTheme = false) {
                FirstRunProviderHarness(onProviderChange = { changes.add(it) })
            }
        }

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assertIsSelected()
        rule.onNodeWithContentDescription(context.getString(R.string.first_run_email)).assertExists()
        rule.onNodeWithText(context.getString(R.string.first_run_app_password_hint)).assertExists()

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).performClick().assertIsSelected()
        rule.onNodeWithContentDescription(context.getString(R.string.yandex_username)).assertExists()
        rule.onNodeWithText(context.getString(R.string.yandex_app_password_hint)).assertExists()

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).performClick().assertIsSelected()
        rule.onNodeWithContentDescription(context.getString(R.string.first_run_email)).assertExists()
        rule.runOnIdle {
            assertEquals(listOf(CloudProvider.YANDEX, CloudProvider.MAILRU), changes)
        }
    }

    @Test fun providerChoicesStayOnOneRowAt377dp() {
        rule.setContent { EnoTheme(darkTheme = false) { FirstRunProviderHarness() } }

        val mailru = rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).getBoundsInRoot()
        val yandex = rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).getBoundsInRoot()
        val root = rule.onRoot().getBoundsInRoot()
        val maxSingleLineHeight = 56.dp

        assertEquals(mailru.top, yandex.top)
        assertTrue(mailru.right <= yandex.left)
        assertTrue(yandex.right <= root.right)
        assertTrue(mailru.bottom - mailru.top <= maxSingleLineHeight)
        assertTrue(yandex.bottom - yandex.top <= maxSingleLineHeight)
    }

    @Test fun emptyFolderDisablesPrimaryAction() {
        rule.setContent { EnoTheme(darkTheme = false) { FirstRunProviderHarness() } }

        rule.onNodeWithText(context.getString(R.string.source_folder_hint)).assertExists()
        rule.onNodeWithText(context.getString(R.string.first_run_connect)).assertIsNotEnabled()
        rule.onNodeWithTag(FIRST_RUN_FOLDER_FIELD).performTextInput("AllMusic")
        rule.onNodeWithText(context.getString(R.string.first_run_connect)).assertIsEnabled()
    }

    @Test fun providerGroupHasExactlyTwoRadioButtonsWithSelectedState() {
        rule.setContent { EnoTheme(darkTheme = false) { FirstRunProviderHarness() } }

        rule.onAllNodes(isSelectable()).assertCountEquals(2)
        val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assert(radioButton)
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).assert(radioButton)
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assertIsSelected()
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).assertIsNotSelected()

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).performClick()
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).assertIsSelected()
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assertIsNotSelected()
    }

    @Test fun providerChoicesDisabledDuringReauthentication() {
        rule.setContent {
            EnoTheme(darkTheme = false) {
                FirstRunProviderHarness(
                    account = AccountUiState(
                        restoring = false,
                        reauthenticationEmail = "saved@example.invalid",
                    ),
                )
            }
        }

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assertIsNotEnabled()
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).assertIsNotEnabled()
    }

    @Test fun providerChoicesDisabledWhileBusy() {
        rule.setContent {
            EnoTheme(darkTheme = false) {
                FirstRunProviderHarness(account = AccountUiState(restoring = true))
            }
        }

        rule.onNodeWithTag(FIRST_RUN_PROVIDER_MAILRU).assertIsNotEnabled()
        rule.onNodeWithTag(FIRST_RUN_PROVIDER_YANDEX).assertIsNotEnabled()
    }

    @Test fun settingsCloudCardShowsProviderLogoWithAccessibleName() {
        rule.setContent {
            EnoToneTheme {
                SettingsHomeContent(
                    version = "1.0",
                    cloudProvider = CloudProvider.YANDEX,
                    cloudContent = {},
                    mediaContent = {},
                    appearanceContent = {},
                    libraryPagesContent = {},
                    artworkContent = {},
                    onOpenDiagnostics = {},
                )
            }
        }

        rule.onNodeWithContentDescription(context.getString(R.string.provider_yandex)).assertExists()
    }

    @Test fun verifyButtonRequiresFolderOnSettingsSurface() {
        val verifyLabel = context.getString(R.string.account_verify)
        var folder by mutableStateOf("")
        rule.setContent {
            EnoToneTheme {
                AccountSettingsSection(
                    account = AccountUiState(
                        email = "a@b.c", password = "p", folder = folder,
                        restoring = false, loggedIn = false,
                    ),
                    onEmailChange = {}, onPasswordChange = {}, onVerify = {},
                    onRequestSignOut = {}, onConfirmSignOut = {}, onCancelSignOut = {},
                )
            }
        }
        rule.onNodeWithText(verifyLabel).assertIsNotEnabled()

        rule.runOnIdle { folder = "Music" }
        rule.onNodeWithText(verifyLabel).assertIsEnabled()
    }

    @Composable
    private fun FirstRunProviderHarness(
        account: AccountUiState = AccountUiState(restoring = false),
        onProviderChange: (CloudProvider) -> Unit = {},
    ) {
        var provider by remember { mutableStateOf(account.provider) }
        var folder by remember { mutableStateOf(account.folder) }
        FirstRunExperience(
            phase = FirstRunPhase.LOGIN,
            account = account.copy(provider = provider, folder = folder),
            indexing = LibraryIndexingUiState(),
            songCount = 0,
            albumCount = 0,
            artistCount = 0,
            error = null,
            onEmailChange = {},
            onPasswordChange = {},
            onConnect = {},
            onFolderChange = { folder = it },
            onProviderChange = {
                provider = it
                onProviderChange(it)
            },
            onListenWhileReading = {},
            onRetryNow = {},
            onGoToMusic = {},
            onErrorAction = {},
            onErrorDismiss = {},
        )
    }
}
