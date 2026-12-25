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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * TermChin "Lumen" design system.
 *
 * A focused, premium academic workspace built from three layers:
 *
 *  - **Canvas** — a quiet sheet with two barely-there ambient washes
 *    ([lumenCanvas]). Screen chrome stays out of the way so content leads.
 *  - **Glass paper** — the default card: opaque `surface`, a soft ambient
 *    shadow in light mode, a hairline edge and (in dark mode) a translucent
 *    top-light highlight so surfaces read as layered glass instead of grey
 *    boxes. Colour never fills a whole card by default.
 *  - **Prism hero** — the single gradient focal card per screen
 *    ([AuroraTone.Prism]) driven by the active palette's primary → tertiary
 *    stops, with white ink and translucent glass chips. One per screen, used
 *    for the semester overview, so it stays special.
 *
 * Nested rows inside a card use flat tonal fills (`surfaceVariant`,
 * `primaryContainer`) without borders, so a card never looks like a stack of
 * outlined boxes. Names from earlier iterations stay as aliases so callers,
 * tests and screenshot harnesses keep compiling.
 */
object AuroraTokens {
    val CardShadow: Dp = 8.dp
    val GlassShadow: Dp = 0.dp
    val AccentBarWidth: Dp = 4.dp
    val BadgeSize: Dp = 38.dp
    /** Width of the short accent rule that marks editorial headers. */
    val RuleWidth: Dp = 20.dp
    val RuleHeight: Dp = 4.dp
}

/** Semantic block tones used by [AuroraCard] and [AuroraSurface]. */
enum class AuroraTone {
    /** Glass paper card: `surface` + hairline + soft ambient shadow. Default. */
    Glass,

    /** Highlighted paper block: same crisp paper, hierarchy comes from layout. */
    Hero,

    /** Signature gradient card: primary → tertiary prism with white ink. */
    Prism,

    /** Soft informational block: tinted primary container, no border. */
    Accent,

    /** Error / attention block: shared error container, no border. */
    Danger,

    /** Quiet inset block: surfaceVariant, no border. */
    Quiet,
}

/** True when the active palette renders a dark surface. */
@Composable
fun isLumenDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * Signature gradient for [AuroraTone.Prism]. In light mode it runs across the
 * palette's primary and tertiary accent (both dark enough to carry white ink);
 * in dark mode it runs across the deep accent containers, giving a jewel-toned
 * panel that stays readable with white ink in every palette.
 */
@Composable
fun lumenHeroBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return if (isLumenDark()) {
        val start = scheme.primaryContainer
        val end = scheme.tertiaryContainer
        Brush.linearGradient(
            colors = listOf(
                start,
                lerp(start, end, 0.5f),
                end,
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    } else {
        val start = scheme.primary
        val end = scheme.tertiary
        Brush.linearGradient(
            colors = listOf(
                lerp(start, Color.Black, 0.10f),
                lerp(start, end, 0.5f),
                lerp(end, Color.Black, 0.10f),
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }
}

/** Ink colour used on [AuroraTone.Prism] surfaces: always white. */
val AuroraOnPrism: Color = Color.White

/**
 * Ambient canvas: the palette background with two very soft radial washes
 * (primary in the top-start corner, tertiary in the bottom-end) that lend the
 * dark theme its layered depth and keep the light theme from feeling flat.
 */
@Composable
fun Modifier.lumenCanvas(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = isLumenDark()
    val primary = scheme.primary
    val tertiary = scheme.tertiary
    val base = scheme.background
    val primaryAlpha = if (dark) 0.16f else 0.09f
    val tertiaryAlpha = if (dark) 0.12f else 0.07f
    return this
        .background(base)
        .drawBehind {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = primaryAlpha), Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.04f),
                    radius = size.width * 0.95f,
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = tertiaryAlpha), Color.Transparent),
                    center = Offset(size.width * 0.96f, size.height * 0.34f),
                    radius = size.width * 0.85f,
                )
            )
        }
}

/** Flat page canvas with the ambient washes. */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.lumenCanvas(),
        content = content,
    )
}

/** Accent fill used for progress bars, rails and selection markers. */
@Composable
fun auroraAccentBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val tertiary = scheme.tertiary
    return remember(primary, tertiary) {
        Brush.linearGradient(listOf(primary, lerp(primary, tertiary, 0.65f)))
    }
}

/** Flat quiet wash for icon tiles and decorative fills. */
@Composable
fun auroraSoftBrush(): Brush {
    val quiet = MaterialTheme.colorScheme.surfaceVariant
    return remember(quiet) { SolidColor(quiet) }
}

/**
 * The shared glass-paper card: opaque fill, hairline edge, soft ambient shadow
 * in light mode and a top-light gradient highlight in dark mode. [AuroraTone.Prism]
 * switches to the signature gradient hero with white ink.
 */
@Composable
fun AuroraCard(
    modifier: Modifier = Modifier,
    shape: Shape = TermChinDesign.CardShape,
    tone: AuroraTone = AuroraTone.Glass,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isLumenDark()
    val ink = when (tone) {
        AuroraTone.Prism -> AuroraOnPrism
        AuroraTone.Accent -> scheme.onPrimaryContainer
        AuroraTone.Danger -> scheme.onErrorContainer
        else -> scheme.onSurface
    }
    CompositionLocalProvider(LocalContentColor provides ink) {
        AuroraCardBody(
            modifier = modifier,
            shape = shape,
            tone = tone,
            contentPadding = contentPadding,
            scheme = scheme,
            dark = dark,
            content = content,
        )
    }
}

@Composable
private fun AuroraCardBody(
    modifier: Modifier,
    shape: Shape,
    tone: AuroraTone,
    contentPadding: PaddingValues,
    scheme: androidx.compose.material3.ColorScheme,
    dark: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    when (tone) {
        AuroraTone.Prism -> {
            Box(
                modifier = modifier
                    .shadow(
                        elevation = if (dark) 0.dp else 14.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = scheme.primary.copy(alpha = 0.35f),
                        spotColor = scheme.tertiary.copy(alpha = 0.25f),
                    )
                    .clip(shape)
                    .background(lumenHeroBrush())
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.34f),
                                Color.White.copy(alpha = 0.06f),
                                Color.Black.copy(alpha = 0.20f),
                            )
                        ),
                        shape = shape,
                    )
                    .padding(contentPadding),
                content = content,
            )
        }
        AuroraTone.Glass, AuroraTone.Hero -> {
            val paperModifier = if (dark) {
                Modifier
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                lerp(scheme.surface, Color.White, 0.045f),
                                scheme.surface,
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                scheme.outlineVariant.copy(alpha = 0.85f),
                                Color.Black.copy(alpha = 0.25f),
                            )
                        ),
                        shape = shape,
                    )
            } else {
                Modifier
                    .shadow(
                        elevation = AuroraTokens.CardShadow,
                        shape = shape,
                        clip = false,
                        ambientColor = scheme.primary.copy(alpha = 0.12f),
                        spotColor = Color.Black.copy(alpha = 0.10f),
                    )
                    .clip(shape)
                    .background(scheme.surface)
                    .border(BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.75f)), shape)
            }
            Box(
                modifier = modifier.then(paperModifier).padding(contentPadding),
                content = content,
            )
        }
        AuroraTone.Accent -> {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(scheme.primaryContainer)
                    .padding(contentPadding),
                content = content,
            )
        }
        AuroraTone.Danger -> {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(scheme.errorContainer)
                    .border(1.dp, scheme.error.copy(alpha = 0.18f), shape)
                    .padding(contentPadding),
                content = content,
            )
        }
        AuroraTone.Quiet -> {
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(scheme.surfaceVariant)
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Glass surface. Paper fills (surface / background) get one hairline edge
 * automatically; tinted tonal fills stay borderless so nested blocks never
 * double their outlines.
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
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = border ?: defaultHairline(color),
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
    if (interactionSource != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = border ?: defaultHairline(color),
            interactionSource = interactionSource,
            content = content,
        )
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            color = color,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = border ?: defaultHairline(color),
            content = content,
        )
    }
}

/**
 * Hairline edge only for paper surfaces (surface / background). Tinted tonal
 * fills are nested blocks and stay borderless.
 */
@Composable
private fun defaultHairline(color: Color): BorderStroke? {
    val scheme = MaterialTheme.colorScheme
    if (color != scheme.surface && color != scheme.background) return null
    return BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.75f))
}

/** Soft tinted rounded icon tile used beside section titles and rows. */
@Composable
fun AuroraIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = AuroraTokens.BadgeSize,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (tint == scheme.primary || tint == scheme.onPrimary) {
        scheme.primaryContainer
    } else {
        scheme.surfaceVariant
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(TermChinDesign.ControlShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/** Section heading with a short gradient accent rule and heading semantics. */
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
        StudioRule(color = tint)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Short accent rule used as the editorial kicker beside titles. */
@Composable
fun StudioRule(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    width: Dp = AuroraTokens.RuleWidth,
    height: Dp = AuroraTokens.RuleHeight,
) {
    val brush = remember(color) {
        Brush.horizontalGradient(
            listOf(color, lerp(color, Color.White, 0.35f))
        )
    }
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(TermChinDesign.PillShape)
            .background(brush)
    )
}

/**
 * Flat nested row surface for content inside a paper card: one step quieter
 * than the card itself, with no border, so nested rows never double the edge
 * count.
 */
@Composable
fun StudioRowSurface(
    modifier: Modifier = Modifier,
    shape: Shape = TermChinDesign.RowShape,
    color: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color),
        propagateMinConstraints = false,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/** Glass paper card alias for new screen composition. */
@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    shape: Shape = TermChinDesign.CardShape,
    tone: AuroraTone = AuroraTone.Glass,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit,
) = AuroraCard(modifier, shape, tone, contentPadding, content)

/** Compact clickable row used in lists. */
@Composable
fun StudioClickableRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = TermChinDesign.RowShape,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(color)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        content()
    }
}

/** Kept for callers that still check whether a shape is a full card. */
fun isCardShape(shape: Shape): Boolean =
    shape == TermChinDesign.CardShape ||
        shape == TermChinDesign.HeroShape ||
        shape == TermChinDesign.PlannerShape
