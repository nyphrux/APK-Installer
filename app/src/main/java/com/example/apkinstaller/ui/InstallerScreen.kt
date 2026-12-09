package com.example.apkinstaller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.InfoCardSettings
import com.example.apkinstaller.InstallStatus
import com.example.apkinstaller.Phase
import com.example.apkinstaller.QueueStatus
import com.example.apkinstaller.R
import com.example.apkinstaller.UiMessage
import com.example.apkinstaller.UiState
import com.example.apkinstaller.installStatus
import com.example.apkinstaller.signatureMismatch

/** The main screen's content, chosen from the state, in the order a user moves through it. */
private enum class Content { Empty, Reading, Details, Queue, Install }

private val UiState.content: Content
    get() = when {
        queue.isNotEmpty() -> Content.Queue
        phase is Phase.Installing || phase is Phase.Finished -> Content.Install
        phase is Phase.Reading -> Content.Reading
        apk != null || message != null -> Content.Details
        else -> Content.Empty
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallerScreen(
    state: UiState,
    cardSettings: InfoCardSettings,
    confirmBeforeInstall: Boolean,
    onChooseApk: () -> Unit,
    onInstall: () -> Unit,
    onInstallAll: () -> Unit,
    onRemoveFromQueue: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onSkipCurrent: () -> Unit,
    onStopQueue: () -> Unit,
    onClearQueue: () -> Unit,
    onOpenPackage: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onCancel: () -> Unit,
    onDismissResult: () -> Unit,
    onOpenApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInstallSettings: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val isQueue = state.queue.isNotEmpty()
    var confirming by rememberSaveable { mutableStateOf(false) }
    val startInstall = if (isQueue) onInstallAll else onInstall
    fun requestInstall() {
        if (confirmBeforeInstall) confirming = true else startInstall()
    }
    if (confirming) {
        ConfirmInstallDialog(
            state = state,
            onConfirm = {
                confirming = false
                startInstall()
            },
            onDismiss = { confirming = false },
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = { SettingsButton(onOpenSettings) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            BottomActions(
                state = state,
                onChooseApk = onChooseApk,
                onInstall = ::requestInstall,
                onRetry = onInstall,
                onCancel = onCancel,
                onDismissResult = onDismissResult,
                onOpenApp = onOpenApp,
                onSkipCurrent = onSkipCurrent,
                onStopQueue = onStopQueue,
                onClearQueue = onClearQueue,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = Dimens.ScreenPadding),
        ) {
            AnimatedVisibility(
                visible = !state.canInstallPackages,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically(),
            ) {
                PermissionCard(onOpenInstallSettings, Modifier.padding(bottom = Dimens.ItemGap))
            }
            AnimatedContent(
                targetState = state.content,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    // Moving forward slides content up; going back slides it down.
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = fadeIn(tween(320, delayMillis = 80)) +
                        slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { height ->
                            if (forward) height / 8 else -height / 8
                        } +
                        scaleIn(tween(320, delayMillis = 80), initialScale = 0.96f)
                    val exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.98f)
                    enter.togetherWith(exit).using(SizeTransform(clip = false))
                },
                label = "content",
            ) { content ->
                Box(Modifier.fillMaxSize()) {
                    when (content) {
                        Content.Empty -> EmptyState(Modifier.align(Alignment.Center))
                        Content.Reading -> ReadingState(
                            progress = (state.phase as? Phase.Reading)?.progress,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        Content.Details -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 4.dp, bottom = Dimens.SectionGap),
                            verticalArrangement = Arrangement.spacedBy(Dimens.ItemGap),
                        ) {
                            AnimatedVisibility(
                                visible = state.message != null,
                                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                state.message?.let { MessageCard(it) }
                            }
                            state.apk?.let { apk ->
                                EnterAnimated(index = 1, distance = 32.dp) { AppInfoCard(apk, cardSettings) }
                                if (apk.signatureMismatch) {
                                    EnterAnimated(index = 2, distance = 32.dp) {
                                        SignatureWarning(onUninstall = { onUninstall(apk.packageName) })
                                    }
                                } else if (apk.installed != null) {
                                    EnterAnimated(index = 2, distance = 32.dp) {
                                        InstalledAppActions(
                                            canOpen = apk.installed.canLaunch,
                                            onOpen = { onOpenPackage(apk.packageName) },
                                            onUninstall = { onUninstall(apk.packageName) },
                                        )
                                    }
                                }
                            }
                        }
                        Content.Queue -> InstallQueue(
                            queue = state.queue,
                            run = state.queueRun,
                            onRemove = onRemoveFromQueue,
                            onRetry = onRetry,
                            onOpenPackage = onOpenPackage,
                            onUninstall = onUninstall,
                        )
                        Content.Install -> state.apk?.let { apk ->
                            InstallProgress(
                                apk = apk,
                                phase = state.phase,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The gear button; the gear turns a little each time it's tapped. */
@Composable
private fun SettingsButton(onClick: () -> Unit) {
    var turns by remember { mutableFloatStateOf(0f) }
    val rotation by animateFloatAsState(
        targetValue = turns * 120f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow),
        label = "gear",
    )
    IconButton(onClick = {
        turns += 1f
        onClick()
    }) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = stringResource(R.string.settings),
            modifier = Modifier.graphicsLayer { rotationZ = rotation },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.padding(24.dp).widthIn(max = 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EnterAnimated(0) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_apk),
                    contentDescription = stringResource(R.string.apk_icon_description),
                    modifier = Modifier.size(56.dp),
                    tint = colors.onPrimaryContainer,
                )
            }
        }
        EnterAnimated(1) {
            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        }
        EnterAnimated(2) {
            Text(
                text = stringResource(R.string.empty_state),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReadingState(progress: Float?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp).widthIn(max = 320.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(icon = null, size = 72.dp)
        Text(stringResource(R.string.reading_apk), style = MaterialTheme.typography.titleLarge)
        val barModifier = Modifier.fillMaxWidth().height(8.dp)
        if (progress != null) {
            val animated by animateFloatAsState(progress, spring(stiffness = Spring.StiffnessLow), label = "reading")
            LinearProgressIndicator(progress = { animated }, modifier = barModifier, strokeCap = StrokeCap.Round)
            Text(
                text = stringResource(R.string.percent, (progress * 100).toInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LinearProgressIndicator(modifier = barModifier, strokeCap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PermissionCard(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.CardCorner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(Dimens.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.permission_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.permission_button))
            }
        }
    }
}

@Composable
private fun MessageCard(message: UiMessage) {
    val colors = MaterialTheme.colorScheme
    val container = if (message.isError) colors.errorContainer else colors.secondaryContainer
    val accent = if (message.isError) colors.error else colors.secondary
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (message.isError) R.drawable.ic_error else R.drawable.ic_check_circle),
                    contentDescription = stringResource(
                        if (message.isError) R.string.error_icon_description else R.string.success_icon_description
                    ),
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(text = message.resolve(), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun UiMessage.resolve(): String = if (arg != null) stringResource(text, arg) else stringResource(text)

/** The installed app is signed with a different key, so this APK can't update it. */
@Composable
private fun SignatureWarning(onUninstall: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.CardCorner),
        colors = CardDefaults.cardColors(containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
    ) {
        Column(Modifier.padding(Dimens.CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_error), contentDescription = stringResource(R.string.error_icon_description))
                Text(stringResource(R.string.signature_mismatch_title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.signature_mismatch_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onUninstall, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.uninstall_installed))
            }
        }
    }
}

/** Open and Uninstall for the version already on the device. */
@Composable
private fun InstalledAppActions(canOpen: Boolean, onOpen: () -> Unit, onUninstall: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.ItemGap)) {
        if (canOpen) {
            BouncyButton(onClick = onOpen, outlined = true, modifier = Modifier.weight(1f)) {
                Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.open_installed), modifier = Modifier.padding(start = 8.dp))
            }
        }
        BouncyButton(onClick = onUninstall, outlined = true, modifier = Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.uninstall), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun ConfirmInstallDialog(state: UiState, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val apk = state.apk
    val title = if (state.queue.isNotEmpty() || apk == null) {
        pluralStringResource(R.plurals.confirm_install_many, state.readyCount, state.readyCount)
    } else {
        stringResource(R.string.confirm_install_one, apk.label)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_apk), contentDescription = null) },
        title = { Text(title) },
        text = { Text(stringResource(R.string.confirm_install_body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.install)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Which buttons the bottom bar shows. */
private enum class Actions { Choose, ChooseOrInstall, Cancel, SuccessResult, FailureResult, Busy, QueueIdle, QueueRunning }

@Composable
private fun BottomActions(
    state: UiState,
    onChooseApk: () -> Unit,
    onInstall: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDismissResult: () -> Unit,
    onOpenApp: () -> Unit,
    onSkipCurrent: () -> Unit,
    onStopQueue: () -> Unit,
    onClearQueue: () -> Unit,
) {
    val phase = state.phase
    val actions = when {
        state.queue.isNotEmpty() && state.queueRun != null -> Actions.QueueRunning
        state.queue.isNotEmpty() -> Actions.QueueIdle
        phase is Phase.Installing -> Actions.Cancel
        phase is Phase.Finished && phase.success -> Actions.SuccessResult
        phase is Phase.Finished -> Actions.FailureResult
        phase is Phase.Reading -> Actions.Busy
        state.apk == null -> Actions.Choose
        else -> Actions.ChooseOrInstall
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = Dimens.CardCorner, topEnd = Dimens.CardCorner),
    ) {
        AnimatedContent(
            targetState = actions,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = Dimens.ScreenPadding, vertical = Dimens.ScreenPadding),
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) +
                    slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it / 2 })
                    .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 3 })
                    .using(SizeTransform(clip = false))
            },
            label = "actions",
        ) { current ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.ItemGap)) {
                when (current) {
                    Actions.Choose, Actions.Busy -> BouncyButton(
                        onClick = onChooseApk,
                        enabled = current == Actions.Choose,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(painterResource(R.drawable.ic_folder), contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.choose_apk), modifier = Modifier.padding(start = 10.dp))
                    }
                    Actions.ChooseOrInstall -> {
                        BouncyButton(onClick = onChooseApk, outlined = true, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.choose_another))
                        }
                        BouncyButton(onClick = onInstall, enabled = state.canInstallPackages, modifier = Modifier.weight(1f)) {
                            Text(stringResource(installLabel(state)))
                        }
                    }
                    Actions.Cancel -> BouncyButton(onClick = onCancel, outlined = true, modifier = Modifier.weight(1f)) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.cancel), modifier = Modifier.padding(start = 10.dp))
                    }
                    Actions.SuccessResult -> {
                        val canOpen = (phase as? Phase.Finished)?.canOpen == true
                        BouncyButton(onClick = onDismissResult, outlined = true, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.done))
                        }
                        if (canOpen) {
                            BouncyButton(onClick = onOpenApp, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.open_app))
                            }
                        }
                    }
                    Actions.FailureResult -> {
                        BouncyButton(onClick = onDismissResult, outlined = true, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.back))
                        }
                        BouncyButton(onClick = onRetry, enabled = state.canInstallPackages, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.try_again))
                        }
                    }
                    Actions.QueueIdle -> {
                        BouncyButton(onClick = onChooseApk, outlined = true, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.queue_add))
                        }
                        val ready = state.readyCount
                        val reading = state.queue.any { it.status == QueueStatus.Reading }
                        if (ready > 0 || reading) {
                            BouncyButton(
                                onClick = onInstall,
                                enabled = ready > 0 && state.canInstallPackages,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (ready > 0) stringResource(R.string.queue_install_all, ready)
                                    else stringResource(R.string.install)
                                )
                            }
                        } else {
                            BouncyButton(onClick = onClearQueue, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.done))
                            }
                        }
                    }
                    Actions.QueueRunning -> {
                        BouncyButton(onClick = onSkipCurrent, outlined = true, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.queue_skip))
                        }
                        BouncyButton(onClick = onStopQueue, outlined = true, modifier = Modifier.weight(1f)) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = null, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.queue_stop), modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun installLabel(state: UiState): Int {
    val apk = state.apk ?: return R.string.install
    return if (apk.installStatus == InstallStatus.Update) R.string.update else R.string.install
}
