package ir.courseplanner.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionState
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate

/**
 * Bottom sheet for one class occurrence (today, past, or future).
 *
 * [canRecord] only blocks FUTURE occurrences (or an unknown-parity occurrence
 * from the weekly timetable); past sessions stay editable regardless of how
 * many days or weeks ago they happened. Cancelling a session is a session
 * state, separate from attendance records, and removes it from all stats.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttendanceSheet(
    section: SectionWithDetails,
    session: ClassSession,
    occurrenceEpochDay: Long,
    existing: AttendanceRecord?,
    sectionHistory: List<AttendanceRecord>,
    canRecord: Boolean,
    blockedReason: String?,
    onDismiss: () -> Unit,
    onSave: (epochDay: Long, status: AttendanceStatus, note: String) -> Unit,
    onClear: () -> Unit,
    onDeleteHistory: (Long) -> Unit,
    isCancelled: Boolean = false,
    canManageSession: Boolean = false,
    onSetCancelled: ((Boolean) -> Unit)? = null,
    recordCreatedAt: Long? = null,
    recordUpdatedAt: Long? = null,
    sessionNote: String = "",
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var status by remember(existing?.id, occurrenceEpochDay, isCancelled) {
        mutableStateOf(existing?.status ?: AttendanceStatus.PRESENT)
    }
    var note by remember(existing?.id, occurrenceEpochDay) { mutableStateOf(existing?.note ?: "") }

    val editable = canRecord && !isCancelled
    val headlineState = when {
        isCancelled -> AttendanceSessionState.CANCELLED
        existing != null -> when (existing.status) {
            AttendanceStatus.PRESENT -> AttendanceSessionState.PRESENT
            AttendanceStatus.ABSENT -> AttendanceSessionState.ABSENT
            AttendanceStatus.LATE -> AttendanceSessionState.LATE
            AttendanceStatus.EXCUSED -> AttendanceSessionState.EXCUSED
        }
        else -> AttendanceSessionState.NOT_RECORDED
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("attendance_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(sessionStateColor(headlineState))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = section.courseName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${ClassSession.getDayName(session.dayOfWeek)} • گروه ${JalaliDate.toFaDigits(section.sectionCode)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatePill(headlineState)
            }

            AuroraSurface(
                shape = TermChinDesign.RowShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoLine(
                        icon = Icons.Default.Schedule,
                        text = "${JalaliDate.toFaDigits(session.startTime)} تا ${JalaliDate.toFaDigits(session.endTime)}"
                    )
                    InfoLine(
                        icon = Icons.Default.EventBusy,
                        text = formatEpochDayFa(occurrenceEpochDay)
                    )
                    if (section.instructor.isNotBlank()) {
                        InfoLine(icon = Icons.Default.Person, text = section.instructor)
                    }
                    if (existing != null) {
                        val updated = recordUpdatedAt ?: existing.updatedAt
                        val created = recordCreatedAt
                            ?: existing.createdAt.takeIf { it > 0L }
                            ?: updated
                        if (created > 0L) {
                            InfoLine(
                                icon = Icons.Default.EventBusy,
                                text = "ثبت اولیه: ${formatTimestampFa(created)}"
                            )
                        }
                        // Show the modification time only when it differs from the
                        // first write; a freshly created record is not an edit.
                        if (updated > 0L && updated != created) {
                            InfoLine(
                                icon = Icons.Default.Schedule,
                                text = "آخرین ویرایش: ${formatTimestampFa(updated)}"
                            )
                        }
                    }
                    if (sessionNote.isNotBlank() && existing == null) {
                        InfoLine(icon = Icons.Default.Schedule, text = "یادداشت جلسه: $sessionNote")
                    }
                }
            }

            if (isCancelled) {
                AuroraSurface(
                    shape = TermChinDesign.RowShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = "این جلسه لغو شده است؛ در آمار حضور و غیاب و درصد حضور حساب نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else if (!canRecord) {
                Text(
                    text = blockedReason ?: "ثبت حضور برای این جلسه در دسترس نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!isCancelled) {
                Text(
                    text = when {
                        existing == null -> "وضعیت این جلسه"
                        else -> "ویرایش وضعیت ثبت‌شده"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttendanceStatus.values().forEach { option ->
                        val selected = status == option
                        val color = statusColor(option)
                        FilterChip(
                            selected = selected,
                            enabled = editable,
                            onClick = { status = option },
                            label = { Text(option.titleFa, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.18f),
                                selectedLabelColor = color,
                                selectedLeadingIconColor = color
                            ),
                            modifier = Modifier.testTag("attendance_status_${option.name}")
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("یادداشت (اختیاری)") },
                    enabled = editable,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    shape = TermChinDesign.CardShape
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isCancelled) {
                    Button(
                        onClick = { onSave(occurrenceEpochDay, status, note) },
                        enabled = editable,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("attendance_save_button"),
                        shape = TermChinDesign.RowShape
                    ) {
                        Text(
                            if (existing == null) "ثبت وضعیت" else "به‌روزرسانی",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (existing != null) {
                        TextButton(
                            onClick = onClear,
                            modifier = Modifier.height(46.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("حذف ثبت", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else if (onSetCancelled != null && canManageSession) {
                    Button(
                        onClick = { onSetCancelled(false) },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("attendance_restore_session_button"),
                        shape = TermChinDesign.RowShape
                    ) {
                        Text("فعال‌سازی جلسه", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!isCancelled && onSetCancelled != null && canManageSession) {
                TextButton(
                    onClick = { onSetCancelled(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("attendance_cancel_session_button"),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        Icons.Default.EventBusy,
                        contentDescription = null,
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("لغو این جلسه (برگزار نشد)", fontWeight = FontWeight.SemiBold)
                }
            }

            if (sectionHistory.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "تاریخچهٔ ثبت‌های این گروه",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                sectionHistory.take(20).forEach { record ->
                    HistoryRow(record = record, onDelete = { onDeleteHistory(record.id) })
                }
            }
        }
    }
}

@Composable
private fun StatePill(state: AttendanceSessionState) {
    val color = sessionStateColor(state)
    Text(
        text = state.titleFa,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = color,
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("attendance_sheet_state")
    )
}

@Composable
private fun InfoLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HistoryRow(record: AttendanceRecord, onDelete: () -> Unit) {
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(formatEpochDayFa(record.dateEpochDay))
                        append(" • ")
                        append(JalaliDate.toFaDigits(record.startTime))
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (record.note.isNotBlank()) {
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = record.status.titleFa,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = statusColor(record.status)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "حذف سابقهٔ حضور",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TermChinDesign.IconSm)
                )
            }
        }
    }
}

/** Attendance palette: teal present, red absent, amber late, blue excused. */
@Composable
fun sessionStateColor(state: AttendanceSessionState): Color {
    val dark = isDarkTheme()
    return when (state) {
        AttendanceSessionState.PRESENT -> if (dark) Color(0xFF2DD4BF) else Color(0xFF0F766E)
        AttendanceSessionState.ABSENT -> MaterialTheme.colorScheme.error
        AttendanceSessionState.LATE -> if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
        AttendanceSessionState.EXCUSED -> if (dark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
        AttendanceSessionState.NOT_RECORDED -> MaterialTheme.colorScheme.onSurfaceVariant
        AttendanceSessionState.CANCELLED -> MaterialTheme.colorScheme.outline
    }
}

@Composable
fun statusColor(status: AttendanceStatus): Color = when (status) {
    AttendanceStatus.PRESENT -> sessionStateColor(AttendanceSessionState.PRESENT)
    AttendanceStatus.ABSENT -> sessionStateColor(AttendanceSessionState.ABSENT)
    AttendanceStatus.LATE -> sessionStateColor(AttendanceSessionState.LATE)
    AttendanceStatus.EXCUSED -> sessionStateColor(AttendanceSessionState.EXCUSED)
}

fun formatEpochDayFa(epochDay: Long): String {
    val ymd = JalaliDate.fromEpochDay(epochDay) ?: return JalaliDate.toFaDigits(epochDay.toString())
    return buildString {
        append(ClassSession.getDayName(JalaliDate.appDayIndexOfEpochDay(epochDay)))
        append(" ")
        append(JalaliDate.toFaDigits(ymd.day))
        append(" ")
        append(JalaliDate.monthNameFa(ymd.month))
    }
}

/** Full Jalali date + time for audit timestamps (created/modified). */
fun formatEpochDayFullFa(epochDay: Long): String {
    val ymd = JalaliDate.fromEpochDay(epochDay) ?: return JalaliDate.toFaDigits(epochDay.toString())
    return "${JalaliDate.toFaDigits(ymd.year)}/${JalaliDate.toFaDigits(
        "%02d".format(ymd.month)
    )}/${JalaliDate.toFaDigits("%02d".format(ymd.day))}"
}

fun formatTimestampFa(millis: Long): String {
    if (millis <= 0L) return "—"
    val clock = EpochTime.clockAt(millis)
    val date = formatEpochDayFullFa(clock.epochDay)
    val hh = JalaliDate.toFaDigits("%02d".format(clock.minutesOfDay / 60))
    val mm = JalaliDate.toFaDigits("%02d".format(clock.minutesOfDay % 60))
    return "$date • $hh:$mm"
}
