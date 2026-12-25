package ir.courseplanner.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign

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
    NavEntry(AppDestination.DOCUMENTS, "جزوات", "nav_item_documents", Icons.Filled.Description, Icons.Outlined.Description),
    NavEntry(AppDestination.SETTINGS, "تنظیمات", "nav_item_settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

/** Uniform height of the floating bar's item row. */
private val BAR_HEIGHT = 64.dp

/**
 * Lumen floating navigation: a glass capsule that hovers above the bottom edge
 * instead of being glued to it. The active destination expands into a soft
 * `primaryContainer` pill with its icon and bold label in the primary accent;
 * the others rest as quiet outline glyphs. The bar carries the system
 * navigation inset so the capsule never collides with the gesture pill.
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

    val scheme = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .testTag("main_bottom_nav"),
            shape = RoundedCornerShape(24.dp),
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                NAV_ENTRIES.forEachIndexed { index, entry ->
                    NavItem(
                        entry = entry,
                        selected = index == selectedIndex,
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "navIconScale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else Color.Transparent,
        label = "navPillColor"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
        label = "navContentColor"
    )
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .padding(vertical = 1.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(entry.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            if (selected) entry.selectedIcon else entry.unselectedIcon,
            contentDescription = entry.label,
            tint = contentColor,
            modifier = Modifier
                .size(TermChinDesign.NavIcon)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            entry.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}
