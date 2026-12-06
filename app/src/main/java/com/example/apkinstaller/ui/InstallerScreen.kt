package com.example.apkinstaller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.InfoCardSettings
import com.example.apkinstaller.InstallStatus
import com.example.apkinstaller.Phase
import com.example.apkinstaller.R
import com.example.apkinstaller.UiMessage
import com.example.apkinstaller.UiState
import com.example.apkinstaller.installStatus

/** The main screen's content, chosen from the state. */
private enum class Content { Empty, Reading, Details, Install }

private val UiState.content: Content
    get() = when {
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
    onChooseApk: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDismissResult: () -> Unit,
    onOpenApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInstallSettings: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = { BottomActions(state, onChooseApk, onInstall, onCancel, onDismissResult, onOpenApp) },
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedVisibility(
                visible = !state.canInstallPackages,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                PermissionCard(onOpenInstallSettings)
            }
            AnimatedContent(
                targetState = state.content,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(tween(300, delayMillis = 90)) + scaleIn(tween(300, delayMillis = 90), initialScale = 0.94f))
                        .togetherWith(fadeOut(tween(90)))
                        .using(SizeTransform(clip = false))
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
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            AnimatedVisibility(
                                visible = state.message != null,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                state.message?.let { MessageCard(it) }
                            }
                            state.apk?.let { AppInfoCard(it, cardSettings) }
                        }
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

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "float")
    val offset by transition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "offset",
    )
    Column(
        modifier = modifier.padding(24.dp).widthIn(max = 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_apk),
            contentDescription = stringResource(R.string.apk_icon_description),
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer { translationY = offset * density },
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.empty_state),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReadingState(progress: Float?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp).widthIn(max = 320.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.reading_apk), style = MaterialTheme.typography.titleMedium)
        if (progress != null) {
            val animated by animateFloatAsState(progress, label = "reading")
            LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.percent, (progress * 100).toInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PermissionCard(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.permission_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.permission_button))
            }
        }
    }
}

@Composable
private fun MessageCard(message: UiMessage) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (message.isError) colors.errorContainer else colors.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(if (message.isError) R.drawable.ic_error else R.drawable.ic_check_circle),
                contentDescription = stringResource(
                    if (message.isError) R.string.error_icon_description else R.string.success_icon_description
                ),
            )
            Text(text = message.resolve(), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun UiMessage.resolve(): String = if (arg != null) stringResource(text, arg) else stringResource(text)

/** Which buttons the bottom bar shows. */
private enum class Actions { Choose, ChooseOrInstall, Cancel, SuccessResult, FailureResult, Busy }

@Composable
private fun BottomActions(
    state: UiState,
    onChooseApk: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDismissResult: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val phase = state.phase
    val actions = when {
        phase is Phase.Installing -> Actions.Cancel
        phase is Phase.Finished && phase.success -> Actions.SuccessResult
        phase is Phase.Finished -> Actions.FailureResult
        phase is Phase.Reading -> Actions.Busy
        state.apk == null -> Actions.Choose
        else -> Actions.ChooseOrInstall
    }
    AnimatedContent(
        targetState = actions,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(16.dp),
        transitionSpec = {
            (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(220, delayMillis = 60)) { it / 2 })
                .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 2 })
        },
        label = "actions",
    ) { current ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            when (current) {
                Actions.Choose, Actions.Busy -> Button(
                    onClick = onChooseApk,
                    enabled = current == Actions.Choose,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(painterResource(R.drawable.ic_folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.choose_apk), modifier = Modifier.padding(start = 8.dp))
                }
                Actions.ChooseOrInstall -> {
                    OutlinedButton(onClick = onChooseApk, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.choose_another))
                    }
                    Button(onClick = onInstall, enabled = state.canInstallPackages, modifier = Modifier.weight(1f)) {
                        Text(stringResource(installLabel(state)))
                    }
                }
                Actions.Cancel -> OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.cancel), modifier = Modifier.padding(start = 8.dp))
                }
                Actions.SuccessResult -> {
                    val canOpen = (phase as? Phase.Finished)?.canOpen == true
                    OutlinedButton(onClick = onDismissResult, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.done))
                    }
                    if (canOpen) {
                        Button(onClick = onOpenApp, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.open_app))
                        }
                    }
                }
                Actions.FailureResult -> {
                    OutlinedButton(onClick = onDismissResult, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.back))
                    }
                    Button(onClick = onInstall, enabled = state.canInstallPackages, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.try_again))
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
