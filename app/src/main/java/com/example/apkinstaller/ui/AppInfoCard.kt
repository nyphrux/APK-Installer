package com.example.apkinstaller.ui

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.StringRes
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.apkinstaller.ApkDetails
import com.example.apkinstaller.CardLayout
import com.example.apkinstaller.InfoCardSettings
import com.example.apkinstaller.InstallStatus
import com.example.apkinstaller.R
import com.example.apkinstaller.installStatus

/** The app's icon from the APK, or a generic APK icon. */
@Composable
fun AppIcon(icon: Bitmap?, size: Dp, modifier: Modifier = Modifier) {
    val image = remember(icon) { icon?.asImageBitmap() }
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.28f)),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_apk),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

@Composable
fun AppInfoCard(
    apk: ApkDetails,
    settings: InfoCardSettings,
    modifier: Modifier = Modifier,
    /** Use a lighter container, for when the card sits on a tinted background. */
    elevated: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(Dimens.CardCorner),
        colors = CardDefaults.cardColors(containerColor = if (elevated) colors.surface else colors.surfaceContainerLow),
    ) {
        Column(Modifier.padding(Dimens.CardPadding), verticalArrangement = Arrangement.spacedBy(Dimens.CardPadding)) {
            Header(apk, settings)
            when (settings.layout) {
                CardLayout.Compact -> CompactSummary(apk, settings)
                CardLayout.Detailed -> DetailGrid(apk, settings)
            }
            AnimatedVisibility(
                visible = settings.showPermissions,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                PermissionsSection(apk.permissions)
            }
        }
    }
}

@Composable
private fun Header(apk: ApkDetails, settings: InfoCardSettings) {
    val compact = settings.layout == CardLayout.Compact
    val iconSize by animateDpAsState(if (compact) 48.dp else 64.dp, label = "iconSize")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = settings.showIcon,
            enter = fadeIn() + scaleIn(initialScale = 0.6f) + expandHorizontally(),
            exit = fadeOut() + scaleOut(targetScale = 0.6f) + shrinkHorizontally(),
        ) {
            AppIcon(apk.icon, size = iconSize)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = apk.label,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            AnimatedVisibility(visible = settings.showPackageName) {
                Text(
                    text = apk.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AnimatedVisibility(visible = settings.showInstallStatus) {
                StatusChip(apk, Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun StatusChip(apk: ApkDetails, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val status = apk.installStatus
    val (container, content) = when (status) {
        InstallStatus.New -> colors.primaryContainer to colors.onPrimaryContainer
        InstallStatus.Update -> colors.tertiaryContainer to colors.onTertiaryContainer
        InstallStatus.Reinstall -> colors.secondaryContainer to colors.onSecondaryContainer
        InstallStatus.Downgrade -> colors.errorContainer to colors.onErrorContainer
    }
    val installed = apk.installed?.let { it.versionName ?: it.versionCode.toString() }
    val available = apk.versionName ?: apk.versionCode.toString()
    val text = when (status) {
        InstallStatus.New -> stringResource(R.string.status_new)
        InstallStatus.Update -> stringResource(R.string.status_update, installed.orEmpty(), available)
        InstallStatus.Reinstall -> stringResource(R.string.status_reinstall)
        InstallStatus.Downgrade -> stringResource(R.string.status_downgrade, installed.orEmpty(), available)
    }
    Surface(color = container, contentColor = content, shape = CircleShape, modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CompactSummary(apk: ApkDetails, settings: InfoCardSettings) {
    val context = LocalContext.current
    val parts = buildList {
        if (settings.showVersion) add(stringResource(R.string.compact_version, apk.versionName ?: apk.versionCode.toString()))
        if (settings.showSize) add(Formatter.formatShortFileSize(context, apk.sizeBytes))
        if (settings.showSdk) sdkRange(apk)?.let { add(it) }
        if (apk.bundleFormat != null) add(stringResource(R.string.compact_split))
        if (settings.showFileName) add(apk.fileName)
    }
    if (parts.isNotEmpty()) {
        Text(
            text = parts.joinToString("  ·  "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One labelled value in the detail grid. Wide tiles take a whole row. */
private class Tile(@StringRes val label: Int, val value: String, val wide: Boolean = false)

@Composable
private fun DetailGrid(apk: ApkDetails, settings: InfoCardSettings) {
    val context = LocalContext.current
    val notSet = stringResource(R.string.not_set)
    val installedValue = apk.installed?.let {
        stringResource(R.string.installed_version_value, it.versionName ?: notSet, it.versionCode)
    }
    val sdk = sdkRange(apk) ?: notSet
    val tiles = buildList {
        if (settings.showSize) add(Tile(R.string.label_size, Formatter.formatShortFileSize(context, apk.sizeBytes)))
        if (settings.showVersion) {
            add(Tile(R.string.label_version_name, apk.versionName ?: notSet))
            add(Tile(R.string.label_version_code, apk.versionCode.toString()))
        }
        if (settings.showSdk) add(Tile(R.string.label_sdk, sdk))
        if (settings.showInstallStatus && installedValue != null) add(Tile(R.string.label_installed_version, installedValue, wide = true))
        bundleDescription(apk)?.let { add(Tile(R.string.label_format, it, wide = true)) }
        if (settings.showFileName) add(Tile(R.string.label_file_name, apk.fileName, wide = true))
    }
    if (tiles.isEmpty()) return

    // Pair narrow tiles side by side; a wide tile, or a narrow one left alone, takes a full row.
    val rows = buildList<List<Tile>> {
        var pending: Tile? = null
        for (tile in tiles) {
            val waiting = pending
            when {
                tile.wide -> {
                    if (waiting != null) add(listOf(waiting))
                    pending = null
                    add(listOf(tile))
                }
                waiting == null -> pending = tile
                else -> {
                    add(listOf(waiting, tile))
                    pending = null
                }
            }
        }
        pending?.let { add(listOf(it)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { index, row ->
            EnterAnimated(index, distance = 12.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { tile -> DetailTile(tile, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun DetailTile(tile: Tile, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(tile.label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(tile.value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "Split APK (APKS) · 6 files", or null for a plain APK. */
@Composable
fun bundleDescription(apk: ApkDetails): String? {
    val format = apk.bundleFormat ?: return null
    val parts = apk.splits.size + 1
    return pluralStringResource(R.plurals.bundle_description, parts, format.name.uppercase(), parts)
}

@Composable
private fun sdkRange(apk: ApkDetails): String? {
    val min = apk.minSdk ?: return apk.targetSdk?.let { stringResource(R.string.sdk_target_only, it) }
    val target = apk.targetSdk ?: return stringResource(R.string.sdk_min_only, min)
    return stringResource(R.string.sdk_range, min, target)
}

@Composable
private fun PermissionsSection(permissions: List<String>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Column {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = permissions.isNotEmpty(), role = Role.Button) { expanded = !expanded }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (permissions.isEmpty()) {
                    stringResource(R.string.permissions_none)
                } else {
                    pluralStringResource(R.plurals.permissions_count, permissions.size, permissions.size)
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (permissions.isNotEmpty()) {
                Icon(
                    painter = painterResource(R.drawable.ic_expand_more),
                    contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
                    modifier = Modifier.rotate(rotation),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                permissions.forEach { permission ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        )
                        Text(
                            text = permission.substringAfterLast('.'),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (permission.startsWith("android.")) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
