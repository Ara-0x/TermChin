package ir.courseplanner.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Aurora visual language: a soft, deep, light-driven design system layered on
 * top of the existing Material 3 palettes.
 *
 * Principles:
 *  - The page is an atmosphere, not a flat rectangle: the canvas carries three
 *    very low-alpha radial blooms (primary / secondary / tertiary) over a
 *    vertical base. The accent identity of the selected palette is visible
 *    everywhere without tinting text or chrome.
 *  - Surfaces are "glass": translucent fills that let the atmosphere show
 *    through, a one-pixel gradient border that catches light at the top, and
 *    one restrained shadow step. Hierarchy comes from tone, not heavy shadows.
 *  - Contrast is never delegated to the atmosphere: text and icons always use
 *    the palette's own Material roles (onSurface / onPrimaryContainer / ...),
 *    which AppThemePaletteTest already guards for WCAG AA.
 *  - Motion is calm and short: cards settle with a small lift, selection slides
 *    without bounce, gradients are static (no endless shimmer or pulse).
 */
object AuroraTokens {
    val CardShadow: Dp = 10.dp
    val GlassShadow: Dp = 5.dp
    val AccentBarWidth: Dp = 4.dp
    val BadgeSize: Dp = 34.dp
}

/** Semantic surface tones used by [AuroraCard]. */
enum class AuroraTone {
    /** Default translucent card for content sections. */
    Glass,

    /** Highlighted hero surface: tinted aurora gradient, stronger glow. */
    Hero,

    /** Secondary emphasis (setup, contextual guidance). */
    Accent,

    /** Error / attention surface; keeps the shared error hue. */
    Danger,

    /** Very quiet surface for low-emphasis rows. */
    Quiet,
}

/**
 * Full-screen atmospheric backdrop. Draws one vertical base plus three radial
 * blooms so the screen has depth without a busy mesh or image asset. Works in
 * every palette and both modes, and is cheap (single draw pass, no blur).
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkTheme()
    val primary = scheme.primary
    val secondary = scheme.secondary
    val tertiary = scheme.tertiary
    val background = scheme.background
    val topColor = if (dark) lerp(background, primary, 0.10f) else lerp(background, Color.White, 0.55f)
    val bottomColor = if (dark) lerp(background, tertiary, 0.06f) else lerp(background, scheme.primaryContainer, 0.16f)
    val primaryAlpha = if (dark) 0.22f else 0.13f
    val tertiaryAlpha = if (dark) 0.17f else 0.10f
    val secondaryAlpha = if (dark) 0.12f else 0.06f

    Box(
        modifier = modifier.drawBehind {
            drawRect(brush = Brush.verticalGradient(listOf(topColor, background, bottomColor)))
            drawAuroraBloom(
                color = primary,
                center = Offset(size.width * 0.12f, size.height * 0.05f),
                radius = size.width * 0.90f,
                alpha = primaryAlpha,
            )
            drawAuroraBloom(
                color = tertiary,
                center = Offset(size.width * 0.98f, size.height * 0.24f),
                radius = size.width * 0.82f,
                alpha = tertiaryAlpha,
            )
            drawAuroraBloom(
                color = secondary,
                center = Offset(size.width * 0.46f, size.height * 0.78f),
                radius = size.width * 1.05f,
                alpha = secondaryAlpha,
            )
        },
        content = content,
    )
}

private fun DrawScope.drawAuroraBloom(
    color: Color,
    center: Offset,
    radius: Float,
    alpha: Float,
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                color.copy(alpha = alpha * 0.42f),
                color.copy(alpha = 0f),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/** Gradient stroke used for selected controls, rails and progress fills. */
@Composable
fun auroraAccentBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.primary, scheme.secondary, scheme.tertiary) {
        Brush.linearGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary))
    }
}

/** Soft glow wash for icon badges and floating controls. */
@Composable
fun auroraSoftBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.primary, scheme.tertiary) {
        Brush.linearGradient(
            listOf(
                scheme.primary.copy(alpha = 0.20f),
                scheme.tertiary.copy(alpha = 0.14f),
            )
        )
    }
}

/**
 * The shared card surface for the whole app. Replaces flat Material surfaces
 * with a translucent, gradient-bordered glass panel that sits on top of
 * [AuroraBackground]. The content receives the normal BoxScope and padding.
 */
@Composable
fun AuroraCard(
    modifier: Modifier = Modifier,
    shape: Shape = TermChinDesign.CardShape,
    tone: AuroraTone = AuroraTone.Glass,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkTheme()
    val primary = scheme.primary
    val secondary = scheme.secondary
    val tertiary = scheme.tertiary
    val surface = scheme.surface

    val fill: Brush
    val borderBrush: Brush
    val elevation: Dp

    when (tone) {
        AuroraTone.Glass -> {
            val top = surface.copy(alpha = if (dark) 0.80f else 0.86f)
            val bottom = lerp(surface, scheme.primaryContainer, if (dark) 0.07f else 0.11f)
                .copy(alpha = if (dark) 0.72f else 0.80f)
            fill = Brush.verticalGradient(listOf(top, bottom))
            borderBrush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.16f else 0.90f),
                    scheme.outlineVariant.copy(alpha = if (dark) 0.45f else 0.55f),
                    primary.copy(alpha = if (dark) 0.20f else 0.16f),
                )
            )
            elevation = AuroraTokens.GlassShadow
        }

        AuroraTone.Hero -> {
            val start = lerp(surface, scheme.primaryContainer, if (dark) 0.64f else 0.74f)
                .copy(alpha = if (dark) 0.90f else 0.92f)
            val middle = lerp(surface, scheme.secondaryContainer, if (dark) 0.22f else 0.30f)
                .copy(alpha = if (dark) 0.84f else 0.88f)
            val end = lerp(surface, scheme.tertiaryContainer, if (dark) 0.20f else 0.24f)
                .copy(alpha = if (dark) 0.82f else 0.86f)
            fill = Brush.linearGradient(listOf(start, middle, end))
            borderBrush = Brush.linearGradient(
                listOf(
                    primary.copy(alpha = if (dark) 0.45f else 0.30f),
                    Color.White.copy(alpha = if (dark) 0.18f else 0.75f),
                    tertiary.copy(alpha = if (dark) 0.34f else 0.22f),
                )
            )
            elevation = AuroraTokens.CardShadow
        }

        AuroraTone.Accent -> {
            val top = lerp(surface, scheme.secondaryContainer, if (dark) 0.24f else 0.42f)
                .copy(alpha = if (dark) 0.86f else 0.90f)
            val bottom = lerp(surface, scheme.secondaryContainer, if (dark) 0.10f else 0.18f)
                .copy(alpha = if (dark) 0.78f else 0.84f)
            fill = Brush.verticalGradient(listOf(top, bottom))
            borderBrush = Brush.linearGradient(
                listOf(
                    secondary.copy(alpha = if (dark) 0.38f else 0.28f),
                    scheme.outlineVariant.copy(alpha = if (dark) 0.42f else 0.50f),
                    primary.copy(alpha = if (dark) 0.22f else 0.16f),
                )
            )
            elevation = AuroraTokens.GlassShadow
        }

        AuroraTone.Danger -> {
            val top = scheme.tinted(scheme.errorContainer, if (dark) 0.62f else 0.72f)
                .copy(alpha = if (dark) 0.86f else 0.90f)
            val bottom = surface.copy(alpha = if (dark) 0.76f else 0.84f)
            fill = Brush.verticalGradient(listOf(top, bottom))
            borderBrush = Brush.linearGradient(
                listOf(
                    scheme.error.copy(alpha = if (dark) 0.50f else 0.36f),
                    scheme.outlineVariant.copy(alpha = 0.40f),
                )
            )
            elevation = AuroraTokens.GlassShadow
        }

        AuroraTone.Quiet -> {
            fill = Brush.verticalGradient(
                listOf(
                    surface.copy(alpha = if (dark) 0.52f else 0.62f),
                    surface.copy(alpha = if (dark) 0.42f else 0.52f),
                )
            )
            borderBrush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.10f else 0.55f),
                    scheme.outlineVariant.copy(alpha = 0.32f),
                )
            )
            elevation = 0.dp
        }
    }

    val glowColor = if (tone == AuroraTone.Hero) primary else tertiary
    val glowAlpha = when (tone) {
        AuroraTone.Hero -> if (dark) 0.16f else 0.10f
        AuroraTone.Glass -> if (dark) 0.035f else 0.025f
        else -> 0f
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = primary.copy(alpha = if (dark) 0.20f else 0.14f),
                spotColor = primary.copy(alpha = if (dark) 0.18f else 0.10f),
            )
            .clip(shape)
            .drawBehind {
                drawRect(brush = fill)
                if (glowAlpha > 0f) {
                    drawAuroraBloom(
                        color = glowColor,
                        center = Offset(size.width * 0.88f, size.height * 0.04f),
                        radius = size.width * 0.72f,
                        alpha = glowAlpha,
                    )
                }
            }
            .border(BorderStroke(1.dp, borderBrush), shape)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Migration-friendly glass surface for screens that still speak in Material
 * `Surface` terms.
 *
 * Any full-card shape ([TermChinDesign.CardShape], [TermChinDesign.HeroShape],
 * [TermChinDesign.PlannerShape]) is rendered as an Aurora glass panel: softly
 * tinted vertical gradient, light-catching gradient border and a restrained
 * accent-tinted shadow. Compacts (chips, pills, rows, inputs) are delegated to
 * the stock Material [Surface] untouched, so a screen can adopt the language by
 * changing one call name without redesigning its internal controls.
 */
@Composable
fun AuroraSurface(
    modifier: Modifier = Modifier,
    shape: Shape = TermChinDesign.CardShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    if (!isCardShape(shape)) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = border,
            content = content,
        )
        return
    }
    AuroraGlassBox(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
        onClick = null,
        enabled = true,
        content = content,
    )
}

@Composable
fun AuroraSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = TermChinDesign.CardShape,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    if (!isCardShape(shape)) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = border,
            interactionSource = interactionSource,
            content = content,
        )
        return
    }
    AuroraGlassBox(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
        onClick = onClick,
        enabled = enabled,
        content = content,
    )
}

private fun isCardShape(shape: Shape): Boolean =
    shape == TermChinDesign.CardShape ||
        shape == TermChinDesign.HeroShape ||
        shape == TermChinDesign.PlannerShape

@Composable
private fun AuroraGlassBox(
    modifier: Modifier,
    shape: Shape,
    color: Color,
    contentColor: Color,
    border: BorderStroke?,
    onClick: (() -> Unit)?,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkTheme()
    val surface = scheme.surface
    val neutral = color == surface || color == scheme.background || color == Color.Unspecified

    val top: Color
    val bottom: Color
    if (neutral) {
        top = surface.copy(alpha = if (dark) 0.82f else 0.88f)
        bottom = lerp(surface, scheme.primaryContainer, if (dark) 0.08f else 0.12f)
            .copy(alpha = if (dark) 0.74f else 0.82f)
    } else {
        top = lerp(surface, color, 0.55f).copy(alpha = if (dark) 0.86f else 0.92f)
        bottom = lerp(surface, color, 0.28f).copy(alpha = if (dark) 0.80f else 0.88f)
    }

    val glassBorder = BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (dark) 0.16f else 0.90f),
                scheme.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f),
                scheme.primary.copy(alpha = if (dark) 0.22f else 0.16f),
            )
        ),
    )
    // A caller-provided border (selected card, error state) is semantic and
    // kept verbatim; every plain card gets the light-catching glass edge.
    val effectiveBorder = border ?: glassBorder

    val resolvedContent = if (contentColor == Color.Unspecified) LocalContentColor.current else contentColor
    var boxModifier = modifier
        .shadow(
            elevation = AuroraTokens.CardShadow,
            shape = shape,
            clip = false,
            ambientColor = scheme.primary.copy(alpha = if (dark) 0.20f else 0.13f),
            spotColor = scheme.primary.copy(alpha = if (dark) 0.18f else 0.10f),
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
    if (onClick != null) {
        boxModifier = boxModifier.clickable(enabled = enabled, onClick = onClick)
    }
    boxModifier = boxModifier.border(effectiveBorder, shape)

    Box(modifier = boxModifier) {
        CompositionLocalProvider(LocalContentColor provides resolvedContent) {
            content()
        }
    }
}

/** Gradient-tinted rounded icon tile used beside section titles and rows. */
@Composable
fun AuroraIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = AuroraTokens.BadgeSize,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .clip(TermChinDesign.ChipShape)
            .background(auroraSoftBrush())
            .border(
                BorderStroke(1.dp, scheme.primary.copy(alpha = 0.14f)),
                TermChinDesign.ChipShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

/** Section heading with an aurora icon tile and accessible heading semantics. */
@Composable
fun AuroraSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AuroraIconBadge(icon = icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}
