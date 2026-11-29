package app.enotone.android

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.enotone.android.core.ui.component.BanditIllustration
import app.enotone.android.core.ui.component.BanditPose
import app.enotone.android.core.ui.component.EnoWordmark
import app.enotone.android.core.ui.theme.EnoColors
import app.enotone.library.LibraryPageVisibility
import kotlinx.coroutines.launch

@Composable
internal fun DiagnosticScreen(openNowPlayingRequest: Int = 0) {
    val appContext = LocalContext.current.applicationContext
    val snackbarScope = rememberCoroutineScope()
    val destinationUnavailableMessage =
        LocalContext.current.resources.getText(R.string.player_destination_unavailable).toString()
    val container = (appContext as EnoToneApplication).container
    val sessionModel: SettingsSessionViewModel = viewModel(factory = SettingsSessionFactory)
    val session = sessionModel.session
    val factory = remember(container, session) { SettingsViewModelFactory(container, session) }
    val accountModel: AccountSettingsViewModel = viewModel(factory = remember(appContext) {
        AccountSettingsViewModel.factory(container, appContext)
    })
    val account by accountModel.state.collectAsStateWithLifecycle()
    val indexingModel: LibraryIndexingViewModel = viewModel(factory = factory)
    val artworkModel: ArtworkSettingsViewModel = viewModel(factory = factory)
    val diagnosticsModel: DiagnosticsViewModel = viewModel(factory = factory)
    val indexing by indexingModel.state.collectAsStateWithLifecycle()
    val artwork by artworkModel.state.collectAsStateWithLifecycle()
    val diagnostics by diagnosticsModel.state.collectAsStateWithLifecycle()
    // Навигация каркаса D3 (ADR-0086): переживает поворот и пересоздание Activity.
    var nav by rememberSaveable(stateSaver = navSaver) { mutableStateOf(AppNavState()) }
    val playerModel: PlayerViewModel = viewModel(factory = remember(appContext) {
        PlayerViewModel.factory(container)
    })
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, playerModel) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> playerModel.onHostResumed(true)
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> playerModel.onHostResumed(false)
                else -> Unit
            }
        }
        playerModel.onHostResumed(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playerModel.onHostResumed(false)
        }
    }
    val player by playerModel.state.collectAsStateWithLifecycle()
    val libraryStateHolder = rememberSaveableStateHolder()
    val inSettings = nav.overlay != null
    val expanded = player.nowPlaying && player.playback.queueTotal > 0
    // Keep the outgoing music route backed by its library model during the Settings transition.
    val libraryModel = account.libraryLogin?.let {
        rememberLibraryViewModel(it.email, it.password, it.endpoint)
    }
    val libraryState = libraryModel?.state?.collectAsStateWithLifecycle()?.value
    val queueSnackbar = rememberQueueSnackbar(libraryModel)
    val firstRunPreferences = remember(appContext) { FirstRunPreferences(appContext) }
    val hasValidatedInternet by container.networkMonitor.hasValidatedInternet.collectAsStateWithLifecycle()
    // Видимость страниц перечитывается при выходе из «Настроек», где её меняют (ADR-0052).
    val pages = remember(inSettings) {
        LibraryPageVisibility.visible(LibraryPagePreferences(appContext).hiddenPages())
    }
    LaunchedEffect(pages) { nav = AppNavigator.onVisiblePages(nav, pages) }
    SettingsAccountEffects(account, showingMusic = !inSettings, showingSettings = inSettings, session,
        playerModel, artworkModel, onSignedOut = { nav = AppNavigator.onSignedOut(nav) })
    SettingsNotificationPermission(if (indexing.permissionPending) indexing.permissionRequest else 0,
        indexingModel::onNotificationPermission)
    // Нажатие на уведомление: «Сейчас играет» поверх любого экрана; «Назад» вернёт на прежний.
    LaunchedEffect(openNowPlayingRequest) {
        if (openNowPlayingRequest > 0) playerModel.onNowPlaying(true)
    }
    val searchRegistry = remember { AppSearchBackRegistry() }
    val activeSearchBack = searchRegistry.handler(appRouteKey(nav))
    val backTarget = appBackTarget(expanded, nav, activeSearchBack != null)
    val backController = remember { AppBackController() }
    FirstRunRoute(
        account = account,
        accountModel = accountModel,
        indexing = indexing,
        indexingModel = indexingModel,
        preferences = firstRunPreferences,
        signOutPending = SignOutMarker.pending(appContext),
        libraryState = libraryState,
        hasValidatedInternet = hasValidatedInternet,
    ) {
        AppBackGesture(
            enabled = backTarget != AppBackTarget.EXIT,
            onPreview = { progress -> backController.preview(backTarget, nav, progress) },
            onCommit = {
                backController.commit(
                    target = backTarget,
                    nav = nav,
                    closePlayer = { playerModel.onNowPlaying(false) },
                    updateNav = { nav = it },
                    closeSearch = { activeSearchBack?.invoke() },
                )
            },
            onCancel = backController::cancel,
        )
    AppMotionRoot(
        inSettings = inSettings,
        diagnostics = nav.overlay == AppOverlay.DIAGNOSTICS,
        playerExpanded = expanded,
        playerBackProgress = backController.playerProgress(),
        onPlayerExitComplete = backController::finishTransition,
        queueSnackbar = queueSnackbar,
        queueSnackbarBottomPadding = if (inSettings) {
            16.dp
        } else {
            snackbarBottomOffset(miniVisible = player.playback.queueTotal > 0)
        },
        queueSnackbarHorizontalPadding = DOCK_SIDE,
        music = {
            AppMusicShell(
                nav = nav, pages = pages, account = account, player = player, playerModel = playerModel,
                libraryModel = libraryModel,
                libraryStateHolder = libraryStateHolder,
                onSelectTab = { tab -> nav = AppNavigator.select(nav, tab) },
                onOpenDetail = { detail -> nav = AppNavigator.push(nav, detail) },
                onSettings = { nav = AppNavigator.openSettings(nav) },
                searchRegistry = searchRegistry,
            )
        },
        player = {
            AppNowPlaying(
                player = player,
                playerModel = playerModel,
                account = account,
                libraryModelOverride = libraryModel,
                onOpenDetail = { detail ->
                    val next = AppNavigator.push(nav, detail)
                    nav = next
                    next.overlay == null && next.details.lastOrNull() == detail
                },
                // Без этого колбэка недоступный переход молчал: Toast убран в #270,
                // а замена не была подключена к продакшн-вызову. Строка разрешается
                // в композиции (stringResource-эквивалент через ресурсы приложения),
                // а не внутри корутины через LocalContext — требование lint.
                onDestinationUnavailable = {
                    snackbarScope.launch { queueSnackbar.showSnackbar(destinationUnavailableMessage) }
                },
            )
        },
        settings = { showingDiagnostics ->
            // Мини-плеера в настройках и диагностике нет (O-10).
            key(showingDiagnostics) {
                if (showingDiagnostics) {
                    Column(
                        modifier = Modifier.fillMaxSize().systemBarsPadding()
                            .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsHeader(stringResource(R.string.diagnostics_title), "") {
                            nav = AppNavigator.back(nav) ?: nav
                        }
                        SettingsDiagnosticsContent(diagnostics, indexing.status, diagnosticsModel)
                    }
                } else {
                    val version = remember(appContext) { appVersionName(appContext) }
                    SettingsHomeContent(
                        version = version,
                        cloudProvider = account.provider,
                        cloudContent = {
                            AccountSettingsSection(
                                account = account,
                                onEmailChange = accountModel::onEmailChanged,
                                onPasswordChange = accountModel::onPasswordChanged,
                                onVerify = accountModel::verifyConnection,
                                onRequestSignOut = accountModel::requestSignOut,
                                onConfirmSignOut = accountModel::confirmSignOut,
                                onCancelSignOut = accountModel::cancelSignOut,
                                onFolderChange = accountModel::onFolderChanged,
                            )
                        },
                        mediaContent = { SettingsIndexingSection(indexing, indexingModel) },
                        appearanceContent = { AppearanceSettings() },
                        libraryPagesContent = { LibraryVisibilitySettings() },
                        artworkContent = {
                            SettingsArtworkSection(
                                artwork,
                                artworkModel::changeMode,
                                artworkModel::clear,
                                artworkModel::pause,
                                artworkModel::stop,
                            )
                        },
                        onOpenDiagnostics = { nav = AppNavigator.openDiagnostics(nav) },
                    )
                }
            }
        },
        playbackErrorSheet = {
            PlaybackErrorSheetHost(
                playback = player.playback,
                onRetryCurrent = playerModel::onRetryCurrent,
            )
        },
    )
    }
}

/**
 * Layout for D6-B. The existing account, indexing, appearance, pages and artwork controls are
 * supplied unchanged so this screen only changes their grouping and presentation.
 */
@Composable
internal fun SettingsHomeContent(
    version: String,
    cloudProvider: CloudProvider,
    cloudContent: @Composable ColumnScope.() -> Unit,
    mediaContent: @Composable ColumnScope.() -> Unit,
    appearanceContent: @Composable ColumnScope.() -> Unit,
    libraryPagesContent: @Composable ColumnScope.() -> Unit,
    artworkContent: @Composable ColumnScope.() -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsBrandHeader(version)
        SettingsGroup(
            title = stringResource(R.string.settings_group_cloud),
            trailing = {
                Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    cloudProvider.logoFillRes()?.let { fill ->
                        Image(
                            painter = painterResource(fill),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(EnoColors.surface2),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Image(
                        painter = painterResource(cloudProvider.logoRes()),
                        contentDescription = stringResource(cloudProvider.labelRes()),
                        colorFilter = ColorFilter.tint(EnoColors.accentText),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
        ) {
            cloudContent()
            Text(stringResource(R.string.settings_group_library),
                style = MaterialTheme.typography.titleMedium)
            mediaContent()
        }
        SettingsGroup { appearanceContent() }
        SettingsGroup(stringResource(R.string.settings_group_app_library)) {
            libraryPagesContent()
            artworkContent()
        }
        SettingsDiagnosticsEntry(onOpenDiagnostics)
    }
}

@Composable
private fun SettingsBrandHeader(version: String) {
    Box(modifier = Modifier.fillMaxWidth().height(96.dp)) {
        Column(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EnoWordmark(
                contentDescription = stringResource(R.string.settings_title),
                modifier = Modifier.width(150.dp).height(40.dp),
            )
            Text(
                stringResource(R.string.settings_app_version, version),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BanditIllustration(
            pose = BanditPose.ARMCHAIR,
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).size(150.dp).offset(x = 16.dp),
        )
    }
}

@Composable
private fun SettingsAccountEffects(
    account: AccountUiState,
    showingMusic: Boolean,
    showingSettings: Boolean,
    session: SettingsWorkSession,
    playerModel: PlayerViewModel,
    artworkModel: ArtworkSettingsViewModel,
    onSignedOut: () -> Unit,
) {
    // Рабочий вход — только подтверждённый (ADR-0080): поля формы сюда не попадают.
    val working = account.workingLogin
    val library = account.libraryLogin
    LaunchedEffect(working) { session.updateLogin(working) }
    LaunchedEffect(showingSettings) { artworkModel.setVisible(showingSettings) }
    LaunchedEffect(showingMusic, library) {
        // «Домой» тоже запускает воспроизведение («Перемешать всё»), поэтому — любой экран музыки.
        if (showingMusic && library != null) {
            playerModel.onCredentialsPersisted(library.email, library.password, library.endpoint)
        }
    }
    LaunchedEffect(account.verifiedVersion) {
        val verified = account.active
        if (account.verifiedVersion > 0 && verified != null) {
            playerModel.onCredentialsPersisted(verified.email, verified.password, verified.endpoint)
        }
    }
    LaunchedEffect(account.signedOutVersion) {
        if (account.signedOutVersion > 0) {
            onSignedOut()
        }
    }
}

@Composable
private fun SettingsHeader(title: String, version: String, onBack: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_action_back),
                    contentDescription = stringResource(R.string.library_back),
                )
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        // Version first: owner reports from Huawei must name the exact build.
        if (version.isNotBlank()) {
            Text(stringResource(R.string.settings_app_version, version),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
}

/** Вход в подэкран «Диагностика»: технические сведения убраны с основного экрана. */
@Composable
private fun SettingsDiagnosticsEntry(onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.diagnostics_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.diagnostics_entry_summary), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val navSaver = Saver<AppNavState, String>(
    save = { AppNavigator.save(it) },
    restore = { AppNavigator.restore(it) },
)
