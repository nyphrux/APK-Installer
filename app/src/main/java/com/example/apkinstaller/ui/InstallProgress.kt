package com.example.apkinstaller.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.ApkDetails
import com.example.apkinstaller.InstallStep
import com.example.apkinstaller.Phase
import com.example.apkinstaller.R
import kotlinx.coroutines.launch

private enum class Stage { Preparing, Confirming, Installing, Success, Failure }

private val Phase.stage: Stage
    get() = when (this) {
        is Phase.Finished -> if (success) Stage.Success else Stage.Failure
        is Phase.Installing -> when (step) {
            is InstallStep.Preparing -> Stage.Preparing
            InstallStep.AwaitingConfirmation -> Stage.Confirming
            InstallStep.Installing -> Stage.Installing
        }
        else -> Stage.Preparing
    }

/** The install screen: the app's icon in a progress ring, the current step, and the result. */
@Composable
fun InstallProgress(apk: ApkDetails, phase: Phase, modifier: Modifier = Modifier) {
    val stage = phase.stage
    val progress = ((phase as? Phase.Installing)?.step as? InstallStep.Preparing)?.progress

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = Dimens.SectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.SectionGap),
    ) {
        EnterAnimated(0) { IconWithRing(apk, stage, progress) }

        // The app's name and the current stage read as one block.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EnterAnimated(1) {
                Text(
                    text = apk.label,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }

            AnimatedContent(
                targetState = stage,
                transitionSpec = {
                    (fadeIn(tween(250, delayMillis = 80)) +
                        slideInVertically(spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) { it / 2 })
                        .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 3 })
                        .using(SizeTransform(clip = false))
                },
                label = "stage",
            ) { current ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.widthIn(max = 360.dp),
                ) {
                    Text(
                        text = stringResource(current.title),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (current == Stage.Failure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    val detail = when (current) {
                        Stage.Preparing -> null
                        Stage.Confirming -> stringResource(R.string.stage_confirming_detail)
                        Stage.Installing -> stringResource(R.string.stage_installing_detail)
                        Stage.Success -> stringResource(
                            R.string.stage_success_detail,
                            apk.versionName ?: apk.versionCode.toString(),
                        )
                        Stage.Failure -> (phase as? Phase.Finished)?.message?.resolve()
                    }
                    if (current == Stage.Preparing) {
                        // Updates in place: only a change of stage animates.
                        Text(
                            text = stringResource(R.string.percent, ((progress ?: 0f) * 100).toInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (detail != null) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = stage != Stage.Failure,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            StepIndicator(stage)
        }
    }
}

private val Stage.title: Int
    get() = when (this) {
        Stage.Preparing -> R.string.stage_preparing
        Stage.Confirming -> R.string.stage_confirming
        Stage.Installing -> R.string.stage_installing
        Stage.Success -> R.string.stage_success
        Stage.Failure -> R.string.stage_failure
    }

@Composable
private fun IconWithRing(apk: ApkDetails, stage: Stage, progress: Float?) {
    val colors = MaterialTheme.colorScheme
    val busy = stage == Stage.Preparing || stage == Stage.Confirming || stage == Stage.Installing

    // A gentle breathing motion while the install runs.
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val restingScale by animateFloatAsState(if (busy) 0.92f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "rest")

    // A pop on success and a shake on failure.
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    LaunchedEffect(stage) {
        when (stage) {
            Stage.Success -> {
                launch {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
                }
                pop.animateTo(1.12f, tween(140))
                pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
            }
            Stage.Failure -> {
                for (x in listOf(-16f, 14f, -10f, 8f, -4f, 0f)) shake.animateTo(x, tween(55))
            }
            else -> Unit
        }
    }

    val ringColor by animateColorAsState(
        when (stage) {
            Stage.Failure -> colors.error
            else -> colors.primary
        },
        label = "ring",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = when (stage) {
            Stage.Preparing -> progress ?: 0f
            else -> 1f
        },
        animationSpec = tween(250),
        label = "progress",
    )

    Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
        // Expanding halo on success.
        Box(
            Modifier
                .size(176.dp)
                .graphicsLayer {
                    val t = burst.value
                    scaleX = 0.6f + t * 0.6f
                    scaleY = 0.6f + t * 0.6f
                    alpha = (1f - t) * 0.45f
                }
                .clip(CircleShape)
                .background(colors.primary)
        )

        Crossfade(targetState = stage == Stage.Confirming || stage == Stage.Installing, label = "ring") { indeterminate ->
            if (indeterminate) {
                CircularProgressIndicator(
                    modifier = Modifier.size(152.dp),
                    color = ringColor,
                    strokeWidth = 6.dp,
                    trackColor = colors.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
            } else {
                CircularProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(152.dp),
                    color = ringColor,
                    strokeWidth = 6.dp,
                    trackColor = colors.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
            }
        }

        AppIcon(
            icon = apk.icon,
            size = 96.dp,
            modifier = Modifier.graphicsLayer {
                val scale = (if (busy) pulse else 1f) * restingScale * pop.value
                scaleX = scale
                scaleY = scale
                translationX = shake.value * density
            },
        )

        AnimatedVisibility(
            visible = stage == Stage.Success || stage == Stage.Failure,
            modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
            enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = fadeOut(),
        ) {
            val success = stage == Stage.Success
            Surface(
                shape = CircleShape,
                color = if (success) colors.primary else colors.error,
                contentColor = if (success) colors.onPrimary else colors.onError,
                shadowElevation = 4.dp,
            ) {
                Icon(
                    painter = painterResource(if (success) R.drawable.ic_check else R.drawable.ic_close),
                    contentDescription = stringResource(
                        if (success) R.string.success_icon_description else R.string.error_icon_description
                    ),
                    modifier = Modifier.padding(8.dp).size(24.dp),
                )
            }
        }
    }
}

/** Prepare → Confirm → Install, filling in as the install moves on. */
@Composable
private fun StepIndicator(stage: Stage) {
    val reached = when (stage) {
        Stage.Preparing, Stage.Failure -> 0
        Stage.Confirming -> 1
        Stage.Installing -> 2
        Stage.Success -> 3
    }
    val labels = listOf(R.string.step_prepare, R.string.step_confirm, R.string.step_install)
    Row(
        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        labels.forEachIndexed { index, label ->
            if (index > 0) {
                val lineColor by animateColorAsState(
                    if (reached >= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    tween(400),
                    label = "line",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .padding(top = 13.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(lineColor)
                )
            }
            StepDot(index = index, label = label, done = reached > index, active = reached == index)
        }
    }
}

@Composable
private fun StepDot(index: Int, label: Int, done: Boolean, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            done -> colors.primary
            active -> colors.primaryContainer
            else -> colors.surfaceContainerHighest
        },
        tween(400),
        label = "dot",
    )
    val content = when {
        done -> colors.onPrimary
        active -> colors.onPrimaryContainer
        else -> colors.onSurfaceVariant
    }
    val scale by animateFloatAsState(if (active) 1.15f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "dotScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(72.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(targetState = done, label = "dotContent") { isDone ->
                if (isDone) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
                } else {
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = content)
                }
            }
        }
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = if (done || active) colors.onSurface else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
