package ir.courseplanner.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.theme.TermChinDesign
import kotlin.math.roundToInt

private data class NavEntry(
    val destination: AppDestination,
    val label: String,
    val testTag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_ENTRIES = listOf(
    NavEntry(AppDestination.HOME, "خانه", "nav_item_home", Icons.Filled.Home, Icons.Outlined.Home),
    NavEntry(AppDestination.COURSES, "دروس", "nav_item_courses", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    NavEntry(AppDestination.SCHEDULE, "برنامه‌ساز", "nav_item_schedule", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavEntry(AppDestination.EXAMS, "امتحانات", "nav_item_exams", Icons.Filled.School, Icons.Outlined.School),
    NavEntry(AppDestination.SETTINGS, "تنظیمات", "nav_item_settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

/** One motion language for the capsule, icon tint and label tint. */
private val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val NAV_MOTION_MS = 230
private const val NAV_PRESS_MS = 110

// Dark-glass palette: restrained charcoal, blue/indigo active capsule, muted
// cool-gray inactive ink. Kept independent of the active content theme so the
// floating bar remains TermChin's recognizable anchor across every palette.
private val NavBarTop = Color(0xF2171A26)
private val NavBarBottom = Color(0xF20B0D14)
private val NavBarBorderTop = Color(0x2EFFFFFF)
private val NavBarBorderMid = Color(0x14FFFFFF)
private val NavBarBorderBottom = Color(0x66000000)
private val NavActiveStart = Color(0xFF2F4FE0)
private val NavActiveEnd = Color(0xFF5A44D4)
private val NavActiveBorderTop = Color(0x80C3CEFF)
private val NavActiveBorderBottom = Color(0x334253D8)
private val NavActiveInk = Color(0xFFF7F9FF)
private val NavInactiveInk = Color(0xFF8D94AA)
private val NavGlow = Color(0xFF4F5FFF)

/**
 * TermChin's premium floating navigation.
 *
 * A dark-glass capsule hovers above the system navigation area, centered and
 * width-capped so it never stretches across tablet/desktop windows. A single
 * blue/indigo capsule slides between the five destinations (RTL aware), while
 * the active item switches to a filled icon + bold high-contrast label so the
 * selection is legible without relying on colour alone. Compose's motion
 * duration scale automatically snaps every animation when the user turns
 * system animations off.
 */
@Composable
fun TermChinBottomBar(
    current: AppDestination,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = NAV_ENTRIES
        .indexOfFirst { it.destination == current }
        .coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(top = 6.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        val compact = maxWidth < 360.dp
        val horizontalMargin = if (compact) 10.dp else 16.dp
        val barShape = RoundedCornerShape(TermChinDesign.BottomNavRadius)
        val capsuleShape = RoundedCornerShape(TermChinDesign.BottomNavRadius - 6.dp)

        BoxWithConstraints(
            modifier = Modifier
                .padding(horizontal = horizontalMargin)
                .widthIn(max = TermChinDesign.ShellMaxWidth)
                .fillMaxWidth()
                .height(TermChinDesign.BottomNavHeight)
                .shadow(
                    elevation = 18.dp,
                    shape = barShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.55f)
                )
                .clip(barShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(NavBarTop, NavBarBottom)
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(NavBarBorderTop, NavBarBorderMid, NavBarBorderBottom)
                    ),
                    shape = barShape
                )
                .testTag("main_bottom_nav")
        ) {
            val innerPadding = if (compact) 5.dp else 6.dp
            val itemSpacing = if (compact) 2.dp else 4.dp
            val itemWidth = (maxWidth - innerPadding * 2 - itemSpacing * (NAV_ENTRIES.size - 1)) /
                NAV_ENTRIES.size
            val animatedIndex by animateFloatAsState(
                targetValue = selectedIndex.toFloat(),
                animationSpec = tween(durationMillis = NAV_MOTION_MS, easing = NavEasing),
                label = "navCapsuleIndex"
            )
            val density = LocalDensity.current
            // Box places children from the layout start; `offset` mirrors this
            // distance in RTL, so the capsule slides correctly in both directions.
            val capsuleStart = innerPadding + (itemWidth + itemSpacing) * animatedIndex
            val capsuleStartPx = with(density) { capsuleStart.toPx() }
            val capsuleTopPx = with(density) { innerPadding.toPx() }
            val capsuleHeight = TermChinDesign.BottomNavHeight - innerPadding * 2

            Box(
                modifier = Modifier
                    .offset { IntOffset(capsuleStartPx.roundToInt(), capsuleTopPx.roundToInt()) }
                    .width(itemWidth)
                    .height(capsuleHeight)
                    .shadow(
                        elevation = 12.dp,
                        shape = capsuleShape,
                        clip = false,
                        ambientColor = NavGlow.copy(alpha = 0.38f),
                        spotColor = NavGlow.copy(alpha = 0.46f)
                    )
                    .clip(capsuleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(NavActiveStart, NavActiveEnd),
                            start = Offset.Zero,
                            end = Offset.Infinite
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(NavActiveBorderTop, NavActiveBorderBottom)
                        ),
                        shape = capsuleShape
                    )
                    .testTag("nav_active_capsule")
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = innerPadding, vertical = innerPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(itemSpacing)
            ) {
                NAV_ENTRIES.forEachIndexed { index, entry ->
                    NavItem(
                        entry = entry,
                        selected = index == selectedIndex,
                        compact = compact,
                        onClick = { onNavigate(entry.destination) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun NavItem(
    entry: NavEntry,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.92f,
        animationSpec = tween(durationMillis = NAV_MOTION_MS, easing = NavEasing),
        label = "navIconScale"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) NavActiveInk else NavInactiveInk,
        animationSpec = tween(durationMillis = NAV_MOTION_MS, easing = NavEasing),
        label = "navContentColor"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = NAV_PRESS_MS, easing = NavEasing),
        label = "navPressScale"
    )
    val haptic = LocalHapticFeedback.current
    val labelStyle = if (compact) {
        MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp)
    } else {
        MaterialTheme.typography.labelSmall
    }

    Column(
        modifier = modifier
            .padding(vertical = 1.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(18.dp))
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                }
            )
            .testTag(entry.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) entry.selectedIcon else entry.unselectedIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(if (compact) 22.dp else TermChinDesign.NavIcon)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.height(if (compact) 1.dp else 2.dp))
        Text(
            text = entry.label,
            style = labelStyle.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}
