package com.example.apkinstaller.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Spacing and shape values shared by every screen, so gaps line up everywhere. */
object Dimens {
    /** Space between the screen edge and content. */
    val ScreenPadding = 16.dp

    /** Padding inside cards. */
    val CardPadding = 20.dp

    /** Space between cards or sections. */
    val SectionGap = 24.dp

    /** Space between items in one block. */
    val ItemGap = 12.dp

    /** Gap between the rows of a settings group. */
    val GroupRowGap = 2.dp

    val CardCorner = 28.dp
    val GroupOuterCorner = 24.dp
    val GroupInnerCorner = 6.dp
    val ButtonHeight = 56.dp
}

/** Fades and slides its content up once, [index] steps after the first item, for staggered lists. */
@Composable
fun EnterAnimated(
    index: Int,
    modifier: Modifier = Modifier,
    distance: Dp = 20.dp,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(STAGGER_MILLIS * index.coerceAtMost(MAX_STAGGERED))
        progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
    }
    val distancePx = with(LocalDensity.current) { distance.toPx() }
    Box(
        modifier.graphicsLayer {
            alpha = progress.value.coerceIn(0f, 1f)
            translationY = (1f - progress.value) * distancePx
        }
    ) {
        content()
    }
}

private const val STAGGER_MILLIS = 35L
private const val MAX_STAGGERED = 12

/** A scale that dips while [source] is pressed and springs back when released. */
@Composable
fun pressScale(source: MutableInteractionSource, pressed: Float = 0.95f): Float {
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressed else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "press",
    )
    return scale
}

/** A full-height button that squashes slightly when pressed. */
@Composable
fun BouncyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source)
    val buttonModifier = modifier
        .heightIn(min = Dimens.ButtonHeight)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    val padding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
    if (outlined) {
        OutlinedButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            contentPadding = padding,
            interactionSource = source,
            content = content,
        )
    } else {
        Button(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            contentPadding = padding,
            interactionSource = source,
            content = content,
        )
    }
}

/** Corner shape for row [index] of [count] in a settings group: round outside, tight between rows. */
fun groupItemShape(index: Int, count: Int): Shape {
    val outer = Dimens.GroupOuterCorner
    val inner = Dimens.GroupInnerCorner
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Collects the rows of a [SettingsGroup]. Each row gets the shape for its position. */
class SettingsGroupScope {
    internal val rows = mutableListOf<@Composable (Shape) -> Unit>()

    fun row(content: @Composable (shape: Shape) -> Unit) {
        rows += content
    }
}

/**
 * A titled block of settings rows, drawn as one rounded container split by thin gaps.
 * [enterIndex] places the group in the screen's staggered entrance.
 */
@Composable
fun SettingsGroup(
    title: String,
    @DrawableRes icon: Int,
    summary: String? = null,
    enterIndex: Int = 0,
    build: SettingsGroupScope.() -> Unit,
) {
    val scope = SettingsGroupScope().apply(build)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.ItemGap)) {
        EnterAnimated(enterIndex) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    if (summary != null) {
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.GroupRowGap)) {
            scope.rows.forEachIndexed { index, row ->
                EnterAnimated(enterIndex + index + 1) {
                    row(groupItemShape(index, scope.rows.size))
                }
            }
        }
    }
}

/** The background of a settings row; [highlighted] rows (selected radios) take a stronger color. */
@Composable
fun groupRowColor(highlighted: Boolean = false): Color {
    val colors = MaterialTheme.colorScheme
    val color by animateColorAsState(
        if (highlighted) colors.secondaryContainer else colors.surfaceContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "rowColor",
    )
    return color
}

/** A plain settings row: optional leading content, title and subtitle, and trailing content. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String?,
    shape: Shape,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(groupRowColor(highlighted))
            .then(modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}
