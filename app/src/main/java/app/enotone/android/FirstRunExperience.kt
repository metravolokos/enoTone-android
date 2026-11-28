package app.enotone.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.enotone.android.core.ui.component.BanditPose
import app.enotone.android.core.ui.component.EnoErrorSheet
import app.enotone.android.core.ui.component.EnoStateAction
import app.enotone.android.core.ui.component.EnoStateView
import app.enotone.android.core.ui.theme.EnoColors
import java.text.NumberFormat

/** First-run screens only; the regular app and D6-F player sheet stay in their own shell. */
@Composable
internal fun FirstRunExperience(
    phase: FirstRunPhase,
    account: AccountUiState,
    indexing: LibraryIndexingUiState,
    songCount: Int,
    albumCount: Int,
    artistCount: Int,
    error: FirstRunError?,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConnect: () -> Unit,
    onFolderChange: (String) -> Unit = {},
    onProviderChange: (CloudProvider) -> Unit = {},
    onListenWhileReading: () -> Unit,
    onRetryNow: () -> Unit,
    onGoToMusic: () -> Unit,
    onErrorAction: (FirstRunError) -> Unit,
    onErrorDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        when (phase) {
            FirstRunPhase.LOGIN -> FirstRunLogin(
                account = account,
                onEmailChange = onEmailChange,
                onPasswordChange = onPasswordChange,
                onConnect = onConnect,
                onFolderChange = onFolderChange,
                onProviderChange = onProviderChange,
            )
            FirstRunPhase.INDEXING -> FirstRunIndexing(
                indexing = indexing,
                onListenWhileReading = onListenWhileReading,
            )
            FirstRunPhase.INDEXING_OFFLINE -> FirstRunSleeping(
                indexing = indexing,
                onRetryNow = onRetryNow,
            )
            FirstRunPhase.DONE -> FirstRunDone(
                songCount = songCount,
                albumCount = albumCount,
                artistCount = artistCount,
                onGoToMusic = onGoToMusic,
            )
            FirstRunPhase.APP -> Unit
        }
        error?.let { shownError ->
            val (message, action) = shownError.resources()
            EnoErrorSheet(
                message = stringResource(message),
                actionLabel = stringResource(action),
                onAction = { onErrorAction(shownError) },
                onDismiss = onErrorDismiss,
            )
        }
    }
}

@Composable
private fun FirstRunLogin(
    account: AccountUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConnect: () -> Unit,
    onFolderChange: (String) -> Unit,
    onProviderChange: (CloudProvider) -> Unit,
) {
    EnoStateView(
        pose = BanditPose.SITTING,
        title = stringResource(R.string.first_run_login_title),
        message = stringResource(R.string.first_run_login_message),
        primaryAction = EnoStateAction(
            label = stringResource(R.string.first_run_connect),
            onClick = onConnect,
            fillWidth = true,
            // Папка обязательна (ADR-0106); проверку значений оставляем в модели.
            enabled = !account.signOutFailed && account.folder.isNotBlank(),
        ),
        modifier = Modifier.fillMaxSize().padding(top = LOGIN_TOP_PADDING),
        content = {
            FirstRunLoginFields(
                account, onEmailChange, onPasswordChange, onFolderChange, onProviderChange,
            )
        },
    )
}

@Composable
private fun ColumnScope.FirstRunLoginFields(
    account: AccountUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onFolderChange: (String) -> Unit,
    onProviderChange: (CloudProvider) -> Unit,
) {
    val providerChangeEnabled = !account.busy && !account.signOutFailed &&
        account.reauthenticationEmail == null
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Выбор облака — два текстовых пункта без иконок: владелец утвердил этот минимальный вид.
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProviderChoice(
                label = stringResource(R.string.provider_mailru),
                selected = account.provider == CloudProvider.MAILRU,
                enabled = providerChangeEnabled,
                testTag = FIRST_RUN_PROVIDER_MAILRU,
                onClick = { onProviderChange(CloudProvider.MAILRU) },
            )
            ProviderChoice(
                label = stringResource(R.string.provider_yandex),
                selected = account.provider == CloudProvider.YANDEX,
                enabled = providerChangeEnabled,
                testTag = FIRST_RUN_PROVIDER_YANDEX,
                onClick = { onProviderChange(CloudProvider.YANDEX) },
            )
        }
        FirstRunField(
            value = account.email,
            onValueChange = onEmailChange,
            label = stringResource(
                if (account.provider == CloudProvider.YANDEX) R.string.yandex_username
                else R.string.first_run_email,
            ),
            enabled = !account.busy && !account.signOutFailed,
            readOnly = account.reauthenticationEmail != null,
            // Логин Яндекс.ID может не содержать `@` — почтовая клавиатура мешает вводу.
            keyboardType = if (account.provider == CloudProvider.YANDEX)
                KeyboardType.Text else KeyboardType.Email,
            autoCorrectEnabled = account.provider != CloudProvider.YANDEX,
        )
        FirstRunField(
            value = account.password,
            onValueChange = onPasswordChange,
            label = stringResource(R.string.first_run_app_password),
            password = true,
            enabled = !account.busy && !account.signOutFailed,
            autoCorrectEnabled = false,
        )
        // Папка с музыкой (ADR-0106): источник задаётся до первого импорта.
        FirstRunField(
            value = account.folder,
            onValueChange = onFolderChange,
            label = stringResource(R.string.source_folder),
            enabled = !account.busy && !account.signOutFailed,
            readOnly = account.reauthenticationEmail != null,
            keyboardType = KeyboardType.Text,
            autoCorrectEnabled = false,
            testTag = FIRST_RUN_FOLDER_FIELD,
        )
        Text(
            text = stringResource(R.string.source_folder_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        // Обычный пароль не подходит: WebDAV требует отдельный пароль приложения.
        // Без этой подсказки первый запуск упирается в отказ без объяснения причины.
        Text(
            text = stringResource(
                if (account.provider == CloudProvider.YANDEX) R.string.yandex_app_password_hint
                else R.string.first_run_app_password_hint,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        when (account.error) {
            AccountError.RESTORE, AccountError.STORAGE ->
                Text(stringResource(R.string.credential_vault_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            AccountError.OTHER_ACCOUNT ->
                Text(stringResource(R.string.account_other_account),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            AccountError.SIGN_OUT ->
                Text(stringResource(R.string.account_sign_out_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            AccountError.BAD_FOLDER ->
                Text(stringResource(R.string.source_folder_invalid),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall)
            AccountError.CONNECTION,
            AccountError.CREDENTIALS_REJECTED,
            null -> Unit
        }
    }
}

@Composable
private fun ProviderChoice(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    // Один кликабельный узел: вложенный TextButton давал бы два обработчика и конфликт ролей.
    Box(
        modifier = Modifier
            .heightIn(min = PROVIDER_MIN_HEIGHT)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { contentDescription = label }
            .testTag(testTag)
            .padding(horizontal = PROVIDER_HORIZONTAL_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (selected) EnoColors.accentText else EnoColors.textSecondary
        Text(
            text = label,
            color = if (enabled) color else color.copy(alpha = DISABLED_CONTENT_ALPHA),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
        )
    }
}

@Composable
private fun FirstRunField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    password: Boolean = false,
    readOnly: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Email,
    autoCorrectEnabled: Boolean = true,
    testTag: String = if (password) FIRST_RUN_PASSWORD_FIELD else FIRST_RUN_EMAIL_FIELD,
) {
    val shape = RoundedCornerShape(FIELD_RADIUS)
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, EnoColors.line, shape)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = EnoColors.textSecondary,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = EnoColors.text,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = if (password) PasswordVisualTransformation()
                else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password) KeyboardType.Password else keyboardType,
                autoCorrectEnabled = autoCorrectEnabled,
            ),
            modifier = Modifier.fillMaxWidth()
                .padding(top = 1.dp)
                .testTag(testTag)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun FirstRunIndexing(
    indexing: LibraryIndexingUiState,
    onListenWhileReading: () -> Unit,
) {
    val progress = indexing.status.progress
    val firstRunProgress = calculateFirstRunProgress(
        indexing.importedTrackCount,
        indexing.pendingTagCount,
        progress,
    )
    val completed = firstRunProgress.completed
    val total = firstRunProgress.total
    val fraction = if (total == 0) 0f else (completed.toFloat() / total).coerceIn(0f, 1f)
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = NumberFormat.getIntegerInstance(locale)
    val progressText = stringResource(
        R.string.first_run_progress,
        numberFormat.format(completed),
        numberFormat.format(total),
    )

    EnoStateView(
        pose = BanditPose.READING,
        title = stringResource(R.string.first_run_indexing_title),
        message = progressText,
        secondaryAction = EnoStateAction(
            label = stringResource(R.string.first_run_listen_while_reading),
            onClick = onListenWhileReading,
        ),
        modifier = Modifier.fillMaxSize().padding(top = INDEXING_TOP_PADDING),
        content = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(PROGRESS_HEIGHT)
                        .testTag(FIRST_RUN_PROGRESS),
                    color = EnoColors.accentFill,
                    trackColor = EnoColors.line,
                )
            }
        },
    )
}

@Composable
private fun FirstRunSleeping(
    indexing: LibraryIndexingUiState,
    onRetryNow: () -> Unit,
) {
    val progress = indexing.status.progress
    val firstRunProgress = calculateFirstRunProgress(
        indexing.importedTrackCount,
        indexing.pendingTagCount,
        progress,
    )
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = NumberFormat.getIntegerInstance(locale)

    EnoStateView(
        pose = BanditPose.SLEEPING_BOOKS,
        title = stringResource(R.string.first_run_sleeping_title),
        message = stringResource(
            R.string.first_run_sleeping_message,
            numberFormat.format(firstRunProgress.completed),
            numberFormat.format(firstRunProgress.total),
        ),
        primaryAction = EnoStateAction(
            label = stringResource(R.string.first_run_retry_now),
            onClick = onRetryNow,
        ),
        modifier = Modifier.fillMaxSize().padding(top = INDEXING_TOP_PADDING),
    )
}

@Composable
private fun FirstRunDone(
    songCount: Int,
    albumCount: Int,
    artistCount: Int,
    onGoToMusic: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = NumberFormat.getIntegerInstance(locale)
    val songs = pluralStringResource(
        R.plurals.first_run_song_count, songCount, numberFormat.format(songCount),
    )
    val albums = pluralStringResource(
        R.plurals.first_run_album_count, albumCount, numberFormat.format(albumCount),
    )
    val artists = pluralStringResource(
        R.plurals.first_run_artist_count, artistCount, numberFormat.format(artistCount),
    )
    EnoStateView(
        pose = BanditPose.HAPPY,
        title = stringResource(R.string.first_run_done_title),
        message = stringResource(R.string.first_run_summary, songs, albums, artists),
        primaryAction = EnoStateAction(
            label = stringResource(R.string.first_run_go_to_music),
            onClick = onGoToMusic,
        ),
        modifier = Modifier.fillMaxSize().padding(top = DONE_TOP_PADDING),
    )
}

private fun FirstRunError.resources(): Pair<Int, Int> = when (this) {
    FirstRunError.LOGIN_CREDENTIALS ->
        R.string.first_run_error_login_credentials to R.string.first_run_error_enter_again
    FirstRunError.CLOUD_UNAVAILABLE ->
        R.string.first_run_error_cloud_unavailable to R.string.first_run_error_retry
    FirstRunError.INDEXING_AUTHENTICATION ->
        R.string.first_run_error_auth_expired to R.string.first_run_error_sign_in_again
    FirstRunError.INDEXING_FILES ->
        R.string.first_run_error_files to R.string.first_run_error_retry
}

private val LOGIN_TOP_PADDING = 96.dp
private val INDEXING_TOP_PADDING = 150.dp
private val DONE_TOP_PADDING = 150.dp
private val FIELD_RADIUS = 18.dp
private val PROGRESS_HEIGHT = 8.dp
private val PROVIDER_MIN_HEIGHT = 48.dp
private val PROVIDER_HORIZONTAL_PADDING = 12.dp
private const val DISABLED_CONTENT_ALPHA = 0.38f

internal const val FIRST_RUN_EMAIL_FIELD = "first_run_email_field"
internal const val FIRST_RUN_PASSWORD_FIELD = "first_run_password_field"
internal const val FIRST_RUN_FOLDER_FIELD = "first_run_folder_field"
internal const val FIRST_RUN_PROVIDER_MAILRU = "first_run_provider_mailru"
internal const val FIRST_RUN_PROVIDER_YANDEX = "first_run_provider_yandex"
internal const val FIRST_RUN_PROGRESS = "first_run_progress"
