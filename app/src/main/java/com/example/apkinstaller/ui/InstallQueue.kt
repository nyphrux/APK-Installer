package com.example.apkinstaller.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.InstallStatus
import com.example.apkinstaller.QueueItem
import com.example.apkinstaller.QueueRun
import com.example.apkinstaller.QueueStatus
import com.example.apkinstaller.R
import com.example.apkinstaller.installStatus
import com.example.apkinstaller.signatureMismatch

/** The list of APKs chosen together, with each one's status. */
@Composable
fun InstallQueue(
    queue: List<QueueItem>,
    run: QueueRun?,
    onRemove: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onOpenPackage: (String) -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = Dimens.SectionGap),
        verticalArrangement = Arrangement.spacedBy(Dimens.ItemGap),
    ) {
        item(key = "header") { QueueHeader(queue, run) }
        items(queue, key = { it.id }) { item ->
            QueueCard(item, onRemove, onRetry, onOpenPackage, onUninstall, Modifier.animateItem())
        }
    }
}

@Composable
private fun QueueHeader(queue: List<QueueItem>, run: QueueRun?) {
    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val installed = queue.count { it.status == QueueStatus.Installed }
        Text(
            text = pluralStringResource(R.plurals.queue_count, queue.size, queue.size),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        val summary = when {
            run != null -> stringResource(R.string.queue_progress, run.current, run.total)
            installed > 0 -> pluralStringResource(R.plurals.queue_installed, installed, installed, queue.size)
            else -> stringResource(R.string.queue_hint)
        }
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedVisibility(
            visible = run != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val fraction = run?.let { (it.current - 1f) / it.total } ?: 1f
            val animated by animateFloatAsState(fraction, spring(stiffness = Spring.StiffnessLow), label = "queue")
            LinearProgressIndicator(
                progress = { animated },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun QueueCard(
    item: QueueItem,
    onRemove: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onOpenPackage: (String) -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val apk = item.apk
    val active = item.status == QueueStatus.Installing || item.status == QueueStatus.AwaitingConfirmation
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(Dimens.GroupOuterCorner),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(apk?.icon, size = 48.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = apk?.label ?: item.uri.lastPathSegment?.substringAfterLast('/') ?: stringResource(R.string.apk_icon_description),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (apk != null) {
                        Text(
                            text = listOfNotNull(
                                stringResource(R.string.compact_version, apk.versionName ?: apk.versionCode.toString()),
                                Formatter.formatShortFileSize(context, apk.sizeBytes),
                                apk.bundleFormat?.let { stringResource(R.string.compact_split) },
                            ).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    QueueChip(item, Modifier.padding(top = 2.dp))
                }
                if (item.canRetry) {
                    IconButton(onClick = { onRetry(item.id) }) {
                        Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.queue_retry))
                    }
                }
                if (item.canRemove) {
                    IconButton(onClick = { onRemove(item.id) }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.queue_remove))
                    }
                }
            }
            if (active || item.status == QueueStatus.Reading) {
                val barModifier = Modifier.fillMaxWidth().height(6.dp)
                val progress = item.progress
                if (progress != null) {
                    val animated by animateFloatAsState(progress, spring(stiffness = Spring.StiffnessLow), label = "item")
                    LinearProgressIndicator(progress = { animated }, modifier = barModifier, strokeCap = StrokeCap.Round)
                } else {
                    LinearProgressIndicator(modifier = barModifier, strokeCap = StrokeCap.Round)
                }
            }
            item.error?.let { error ->
                Text(error.resolve(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            val installed = apk?.installed
            if (apk != null && installed != null && !active &&
                (item.status == QueueStatus.Installed || apk.signatureMismatch)
            ) {
                if (apk.signatureMismatch) {
                    Text(
                        stringResource(R.string.signature_mismatch_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (installed.canLaunch && !apk.signatureMismatch) {
                        TextButton(onClick = { onOpenPackage(apk.packageName) }) { Text(stringResource(R.string.open_installed)) }
                    }
                    TextButton(onClick = { onUninstall(apk.packageName) }) {
                        Text(stringResource(if (apk.signatureMismatch) R.string.uninstall_installed else R.string.uninstall))
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueChip(item: QueueItem, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (text, container, content) = when (item.status) {
        QueueStatus.Reading -> Triple(stringResource(R.string.queue_status_reading), colors.surfaceVariant, colors.onSurfaceVariant)
        QueueStatus.Ready -> if (item.apk?.signatureMismatch == true) {
            Triple(stringResource(R.string.queue_status_signature), colors.errorContainer, colors.onErrorContainer)
        } else when (item.apk?.installStatus) {
            InstallStatus.Update -> Triple(stringResource(R.string.update), colors.tertiaryContainer, colors.onTertiaryContainer)
            InstallStatus.Reinstall -> Triple(stringResource(R.string.queue_status_reinstall), colors.secondaryContainer, colors.onSecondaryContainer)
            InstallStatus.Downgrade -> Triple(stringResource(R.string.queue_status_downgrade), colors.errorContainer, colors.onErrorContainer)
            else -> Triple(stringResource(R.string.status_new), colors.primaryContainer, colors.onPrimaryContainer)
        }
        QueueStatus.Installing -> Triple(stringResource(R.string.stage_installing), colors.primary, colors.onPrimary)
        QueueStatus.AwaitingConfirmation -> Triple(stringResource(R.string.queue_status_confirm), colors.tertiary, colors.onTertiary)
        QueueStatus.Installed -> Triple(stringResource(R.string.stage_success), colors.primaryContainer, colors.onPrimaryContainer)
        QueueStatus.Failed -> Triple(stringResource(R.string.queue_status_failed), colors.errorContainer, colors.onErrorContainer)
        QueueStatus.Cancelled -> Triple(stringResource(R.string.queue_status_cancelled), colors.surfaceVariant, colors.onSurfaceVariant)
        QueueStatus.Duplicate -> Triple(stringResource(R.string.queue_status_duplicate), colors.surfaceVariant, colors.onSurfaceVariant)
    }
    StatusPill(text, container, content, modifier)
}

@Composable
private fun StatusPill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Surface(color = container, contentColor = content, shape = CircleShape, modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
