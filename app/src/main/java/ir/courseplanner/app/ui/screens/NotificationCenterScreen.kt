package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.notifications.AppNotification
import ir.courseplanner.app.notifications.NotificationCategory
import ir.courseplanner.app.notifications.NotificationTimeFormat
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/**
 * In-app Notification Center: centralized history of every reminder with
 * category filters, Today/Yesterday/Earlier grouping, read state, mark-all-read,
 * clear history and deep-link navigation to the related page.
 */
@Composable
fun NotificationCenterScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    NotificationCenterContent(
        notifications = notifications,
        nowMillis = System.currentTimeMillis(),
        onBack = { viewModel.navigateTo(AppDestination.HOME) },
        onOpen = viewModel::openNotification,
        onMarkRead = viewModel::markNotificationRead,
        onMarkAllRead = viewModel::markAllNotificationsRead,
        onClear = viewModel::clearNotificationHistory,
        modifier = modifier
    )
}

@Composable
internal fun NotificationCenterContent(
    notifications: List<AppNotification>,
    nowMillis: Long,
    onBack: () -> Unit,
    onOpen: (AppNotification) -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<NotificationCategory?>(null) }
    val filtered = remember(notifications, selectedCategory) {
        if (selectedCategory == null) notifications
        else notifications.filter { it.category == selectedCategory }
    }
    val unread = notifications.count { !it.isRead }
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TermChinDesign.ScreenMargin, vertical = 12.dp)
            .testTag("notifications_center_screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.8f), CircleShape)
                    .testTag("notifications_center_back_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = scheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "اعلان‌ها",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = scheme.onSurface
                )
                Text(
                    text = if (unread > 0) {
                        "${JalaliDate.toFaDigits(unread)} اعلان خوانده‌نشده"
                    } else {
                        "همهٔ اعلان‌ها خوانده شده‌اند"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onMarkAllRead,
                enabled = unread > 0,
                modifier = Modifier.testTag("notifications_mark_all_read_button")
            ) {
                Icon(
                    Icons.Default.DoneAll,
                    contentDescription = "خواندن همه",
                    tint = if (unread > 0) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
            IconButton(
                onClick = onClear,
                enabled = notifications.isNotEmpty(),
                modifier = Modifier.testTag("notifications_clear_button")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "پاک کردن تاریخچه",
                    tint = if (notifications.isNotEmpty()) scheme.error
                    else scheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CategoryChip(
                label = "همه",
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                modifier = Modifier.weight(1f).testTag("notification_filter_ALL")
            )
            NotificationCategory.values().forEach { category ->
                CategoryChip(
                    label = category.titleFa,
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("notification_filter_${category.name}")
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (notifications.isEmpty()) {
                            "هنوز اعلانی ثبت نشده است"
                        } else {
                            "اعلانی در این دسته وجود ندارد"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("notifications_empty_state")
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                var lastGroup: String? = null
                items(filtered, key = { it.id }) { item ->
                    val group = NotificationTimeFormat.groupFa(item.timestampMillis, nowMillis)
                    if (group != lastGroup) {
                        lastGroup = group
                        Text(
                            text = group,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .testTag("notification_group_$group")
                        )
                    }
                    NotificationRow(
                        item = item,
                        nowMillis = nowMillis,
                        onClick = {
                            onMarkRead(item.id)
                            onOpen(item)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        },
        modifier = modifier,
        shape = TermChinDesign.PillShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

@Composable
private fun NotificationRow(
    item: AppNotification,
    nowMillis: Long,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val icon: ImageVector = when (item.category) {
        NotificationCategory.CLASS -> Icons.Default.Schedule
        NotificationCategory.EXAM -> Icons.Default.Event
        NotificationCategory.ATTENDANCE -> Icons.Default.EventAvailable
        NotificationCategory.SEMESTER -> Icons.Default.Notifications
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(
                if (item.isRead) scheme.surfaceVariant.copy(alpha = 0.35f)
                else scheme.primaryContainer.copy(alpha = 0.45f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("notification_item_${item.id}"),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(scheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold
                    ),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!item.isRead) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(scheme.error)
                            .testTag("notification_unread_dot_${item.id}")
                    )
                }
            }
            Spacer(modifier = Modifier.padding(top = 2.dp))
            Text(
                text = item.message,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.padding(top = 3.dp))
            Text(
                text = NotificationTimeFormat.relativeFa(item.timestampMillis, nowMillis),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}
