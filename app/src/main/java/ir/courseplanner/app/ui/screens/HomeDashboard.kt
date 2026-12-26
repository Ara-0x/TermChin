package ir.courseplanner.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.normalizeSemesterWeeks
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.engine.ScheduleEngine.UpcomingSession
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraIconBadge
import ir.courseplanner.app.ui.theme.AuroraOnPrism
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.StudioRule
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.tinted
import ir.courseplanner.app.util.JalaliDate
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Pure dashboard models: every time-sensitive decision lives here, on explicit
// inputs, so it is unit-testable with a deterministic clock. Composables below
// only render.
// ---------------------------------------------------------------------------

/** Wall-clock snapshot the dashboard derives everything from. */
data class DashboardNow(
    val epochDay: Long,
    val appDayIdx: Int,
    val nowMinutes: Int
)

/**
 * Pure derivation of [DashboardNow] from epoch millis. Midnight, week and
 * day rollover fall out of the inputs — no cached Calendar survives across
 * ticks. [tz] is injectable so tests use a fixed zone.
 */
fun dashboardNow(millis: Long, tz: TimeZone = TimeZone.getDefault()): DashboardNow {
    val cal = Calendar.getInstance(tz).apply { timeInMillis = millis }
    return DashboardNow(
        epochDay = JalaliDate.daysFromCivil(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        ),
        appDayIdx = ScheduleEngine.calendarDayOfWeekToAppDay(cal.get(Calendar.DAY_OF_WEEK)),
        nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    )
}

/** The single "now and next" verdict for the hero card. */
sealed interface NowNextState {
    /** A class is running right now ([minutesLeft] counts the live window). */
    data class Ongoing(val item: UpcomingSession, val minutesLeft: Int) : NowNextState

    /** A later class today ([minutesToStart] > 0). */
    data class UpcomingToday(val item: UpcomingSession, val minutesToStart: Int) : NowNextState

    /** Nothing left today; the next class is on a future day. */
    data class LaterDay(val item: UpcomingSession) : NowNextState

    /** Enrolled, but nothing is scheduled in the coming 7 days. */
    data object NoneScheduled : NowNextState
}

/**
 * Resolves [NowNextState] from the engine's next session. Past sessions are
 * never reported as upcoming: [ScheduleEngine.nextUpcomingSession] only
 * returns sessions ending after now (or future days), and parity filtering
 * already happened upstream — an odd-week session is never "next" in an even
 * week when parity is known.
 */
fun resolveNowNext(
    next: UpcomingSession?,
    todayIdx: Int,
    nowMinutes: Int
): NowNextState {
    if (next == null) return NowNextState.NoneScheduled
    if (next.ongoing) {
        // Honest countdown: the class runs until its REAL end time. No invented
        // display window — the card must never say «لحظات پایانی کلاس» while
        // the slot is still live.
        val left = next.session.endMinutes - nowMinutes
        return NowNextState.Ongoing(next, left.coerceAtLeast(0))
    }
    if (next.dayOfWeek == todayIdx) {
        val toStart = next.session.startMinutes - nowMinutes
        return NowNextState.UpcomingToday(next, toStart.coerceAtLeast(0))
    }
    return NowNextState.LaterDay(next)
}

/** Persian countdown line for an upcoming class today. Reuses [formatGapFa]
 * so a long wait reads as «۱ ساعت و ۳۰ دقیقه تا شروع کلاس» — one line, one
 * hours+minutes pair, never a bare minute count that duplicates a second row. */
fun countdownFa(minutesToStart: Int): String =
    if (minutesToStart < 1) "کمتر از یک دقیقه تا شروع کلاس"
    else "${formatGapFa(minutesToStart)} تا شروع کلاس"

/**
 * Persian countdown for a class that is running right now. The wording is
 * explicit about direction — the number counts down to the END of the class,
 * not its start — so «۱ ساعت و ۱۰ دقیقه تا پایان کلاس» cannot be misread.
 */
fun ongoingRemainingFa(minutesLeft: Int): String =
    if (minutesLeft < 1) "لحظه‌های پایانی کلاس"
    else "${formatGapFa(minutesLeft)} تا پایان کلاس"

/**
 * Warm, time-aware greeting from real device time (minutes since midnight).
 * Boundaries are explicit and unit-tested; blank names keep the brand title.
 */
fun greetingFa(nowMinutes: Int, name: String): String {
    val period = when (nowMinutes) {
        in 300..719 -> "صبح بخیر" // 05:00–11:59
        in 720..1019 -> "ظهر بخیر" // 12:00–16:59
        in 1020..1199 -> "عصر بخیر" // 17:00–19:59
        else -> "شب بخیر" // night and early dawn
    }
    return if (name.isNotBlank()) "$period، $name" else "ترم‌چین"
}

/**
 * Credit progress 0..1, or null when the target is unset (<= 0): callers must
 * hide the bar instead of dividing by zero or rendering NaN.
 */
fun creditProgressRatio(credits: Int, target: Int): Float? =
    if (target > 0) (credits / target.toFloat()).coerceIn(0f, 1f) else null

/** Human Persian duration for gap minutes. */
fun formatGapFa(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "ندارد"
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hours <= 0 -> "${JalaliDate.toFaDigits(mins)} دقیقه"
        mins <= 0 -> "${JalaliDate.toFaDigits(hours)} ساعت"
        else -> "${JalaliDate.toFaDigits(hours)} ساعت و ${JalaliDate.toFaDigits(mins)} دقیقه"
    }
}

/** Gap size that justifies offering the schedule-builder route. */
const val GAP_OPTIMIZE_THRESHOLD_MINUTES = 120

/** One actionable dashboard issue, most severe first. */
enum class AttentionKind {
    CLASS_CONFLICT,
    EXAM_CONFLICT,
    MISSING_SEMESTER_START,
    EXAM_WARNING
}

data class AttentionItem(
    val kind: AttentionKind,
    val title: String,
    val detail: String
)

/**
 * Builds the "needs attention" list from existing engine outputs. Empty when
 * there is nothing meaningful — callers render no card at all then. A missing
 * semester start is reported only for enrolled students: for a fresh user it
 * is not an error, and the guided empty state owns that moment.
 */
fun buildAttentionItems(
    classConflicts: Int,
    examConflicts: Int,
    examWarnings: Int,
    parityKnown: Boolean,
    hasEnrolled: Boolean,
    maxItems: Int = 3
): List<AttentionItem> {
    if (!hasEnrolled) return emptyList()
    val items = mutableListOf<AttentionItem>()
    if (classConflicts > 0) {
        items.add(
            AttentionItem(
                kind = AttentionKind.CLASS_CONFLICT,
                title = "تداخل ساعت کلاسی",
                detail = "${JalaliDate.toFaDigits(classConflicts)} مورد در برنامه ثبت‌شده — روی جدول بررسی کنید."
            )
        )
    }
    if (examConflicts > 0) {
        items.add(
            AttentionItem(
                kind = AttentionKind.EXAM_CONFLICT,
                title = "تداخل امتحان",
                detail = "${JalaliDate.toFaDigits(examConflicts)} امتحان هم‌پوشان — زمان‌بندی را بازبینی کنید."
            )
        )
    }
    if (!parityKnown) {
        items.add(
            AttentionItem(
                kind = AttentionKind.MISSING_SEMESTER_START,
                title = "شروع ترم تنظیم نشده",
                detail = "بدون آن، تشخیص هفته زوج/فرد و کلاس‌های امروز قابل اعتماد نیست."
            )
        )
    }
    if (examWarnings > 0) {
        items.add(
            AttentionItem(
                kind = AttentionKind.EXAM_WARNING,
                title = "ساعت امتحان نامشخص",
                detail = "${JalaliDate.toFaDigits(examWarnings)} امتحان هم‌روز با ساعت ناقص — برنامه امتحانات را چک کنید."
            )
        )
    }
    return items.take(maxItems)
}

// ---------------------------------------------------------------------------
// Dashboard cards (rendering only).
// ---------------------------------------------------------------------------

/**
 * Shared icon + title header for dashboard sections. The icon is decorative
 * (the title carries the meaning) so it stays silent for accessibility.
 */
@Composable
fun DashboardSectionHeader(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        StudioRule(width = 18.dp, height = 4.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
    }
}

/** Stable identity for matching the focused session inside today's list. */
internal fun focusedSessionKey(item: UpcomingSession): String =
    item.section.course.code + "|" + item.section.section.sectionCode + "|" +
        item.session.dayOfWeek.toString() + "|" + item.session.startTime + "|" +
        item.session.endTime



/**
 * One integrated Today card: every class today in a single timeline; the
 * focused class (ongoing/next) is emphasized inline and shown exactly once.
 */
@Composable
internal fun NowNextCard(
    todayIdx: Int,
    todayClasses: List<UpcomingSession>,
    state: NowNextState,
    nowMinutes: Int,
    onManageCourses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_now_next_card"),
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تمرکز امروز",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = scheme.primary,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "برنامه امروز",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = scheme.onSurface,
                    )
                }
                if (todayClasses.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(TermChinDesign.PillShape)
                            .background(scheme.primaryContainer)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${JalaliDate.toFaDigits(todayClasses.size)} کلاس",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = scheme.onPrimaryContainer
                        )
                    }
                }
            }
            when (state) {
                is NowNextState.Ongoing ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TodayTimeline(
                            todayClasses = todayClasses,
                            focusedKey = focusedSessionKey(state.item),
                            nowMinutes = nowMinutes,
                            focusedIsOngoing = true,
                            statusLabelFor = { item ->
                                if (focusedSessionKey(item) == focusedSessionKey(state.item)) {
                                    "در حال برگزاری"
                                } else {
                                    null
                                }
                            },
                            statusFor = { item ->
                                if (focusedSessionKey(item) == focusedSessionKey(state.item)) {
                                    ongoingRemainingFa(state.minutesLeft)
                                } else {
                                    null
                                }
                            }
                        )
                    }
                is NowNextState.UpcomingToday -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TodayTimeline(
                            todayClasses = todayClasses,
                            focusedKey = focusedSessionKey(state.item),
                            nowMinutes = nowMinutes,
                            statusLabelFor = { item ->
                                if (focusedSessionKey(item) == focusedSessionKey(state.item)) {
                                    "کلاس بعدی"
                                } else {
                                    null
                                }
                            },
                            statusFor = { item ->
                                if (focusedSessionKey(item) == focusedSessionKey(state.item)) {
                                    countdownFa(state.minutesToStart)
                                } else {
                                    null
                                }
                            }
                        )
                    }
                }
                is NowNextState.LaterDay -> {
                    // Day-aware heading: a day that simply has no class must not
                    // claim "today's classes are over" — the card names the real
                    // reason so the next-day content below never reads as today.
                    Text(
                        text = if (todayClasses.isEmpty()) "امروز کلاسی نداری" else "کلاس‌های امروز تمام شد",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    UpcomingDayCard(item = state.item)
                }
                NowNextState.NoneScheduled -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (todayClasses.isEmpty()) {
                            Text(
                                text = "امروز کلاسی نداری.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(TermChinDesign.IconMd)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "کلاسی در ۷ روز آینده ثبت نشده است",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onManageCourses,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تکمیل ساعت کلاس‌ها")
                        }
                    }
                }
            }
        }
    }
}
/**
 * Next class on a later day, rendered as a future-dated block: the weekday owns
 * a filled accent badge so the eye reads "not today" before any word does. The
 * neutral (secondary) accent also separates it from today's primary hero.
 */
@Composable
private fun UpcomingDayCard(item: UpcomingSession) {
    // Same accent as today's block; the filled weekday badge and the explicit
    // «کلاس بعدی» label carry the "not today" meaning without a second hue.
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val dayName = ClassSession.getDayName(item.dayOfWeek)
    Surface(
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.tinted(
            MaterialTheme.colorScheme.primaryContainer,
            0.35f
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "کلاس بعدی در $dayName، " + item.section.courseName
            }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = TermChinDesign.ChipShape, color = accent, modifier = Modifier.width(74.dp)) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Event,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = onAccent,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "کلاس بعدی",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = item.section.courseName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(timeRangeFa(item.session))
                        if (item.session.location.isNotBlank()) {
                            append(" • ")
                            append(item.session.location)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
/**
 * Plain HH:mm range for one session, e.g. 08:00-10:00.
 */
private fun timeRangeFa(session: ClassSession): String =
    JalaliDate.toFaDigits(session.startTime) + " – " + JalaliDate.toFaDigits(session.endTime)

/**
 * Live progress across the class's real time window (start .. real end).
 * Driven by the fixed clock sample of the current frame.
 */
@Composable
private fun SessionProgress(
    nowMinutes: Int,
    session: ClassSession,
    trackColor: Color = MaterialTheme.colorScheme.tinted(MaterialTheme.colorScheme.primary, 0.14f),
    fillColor: Color = MaterialTheme.colorScheme.primary,
) {
    val end = session.endMinutes
    val span = (end - session.startMinutes).coerceAtLeast(1)
    val done = (nowMinutes - session.startMinutes).coerceIn(0, span)
    val animated by animateFloatAsState(
        targetValue = done / span.toFloat(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "sessionProgress"
    )
    // Hand-drawn 6 dp capsule track: a live measure inside the focused block.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(6.dp)
                .clip(CircleShape)
                .background(fillColor)
        )
    }
}

/**
 * Single timeline: every class today in start-time order; the focused class
 * is emphasized inline (accent bar + status) and appears exactly once.
 */
@Composable
private fun TodayTimeline(
    todayClasses: List<UpcomingSession>,
    focusedKey: String,
    nowMinutes: Int,
    statusFor: (UpcomingSession) -> String?,
    statusLabelFor: (UpcomingSession) -> String? = { null },
    focusedIsOngoing: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        todayClasses.sortedBy { it.session.startMinutes }.forEach { item ->
            val status = statusFor(item)
            if (focusedSessionKey(item) == focusedKey && status != null) {
                FocusedClassRow(
                    item = item,
                    status = status,
                    statusLabel = statusLabelFor(item),
                    isOngoing = focusedIsOngoing,
                    nowMinutes = nowMinutes
                )
            } else {
                PlainTimelineRow(item = item, nowMinutes = nowMinutes)
            }
        }
    }
}

@Composable
private fun FocusedClassRow(
    item: UpcomingSession,
    status: String,
    statusLabel: String? = null,
    isOngoing: Boolean = false,
    nowMinutes: Int?
) {
    // The focused class is the loudest block on the page: a soft
    // primaryContainer sheet with a solid primary inline-start rail, a solid
    // countdown capsule and a thin live progress rail. Every pair is guarded by
    // AppThemePaletteTest.
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val onAccent = scheme.onPrimary
    val ink = scheme.onPrimaryContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(TermChinDesign.RowShape)
            .background(scheme.primaryContainer)
            .semantics { contentDescription = item.section.courseName + ". " + status }
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(accent)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (statusLabel != null) {
                    StatusPill(label = statusLabel, ongoing = isOngoing)
                }
                Spacer(modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = timeRangeFa(item.session),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ink
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = item.section.courseName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("home_now_next_headline")
            )
            if (item.session.location.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = ink.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = item.session.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            CountdownBadge(
                text = status,
                containerColor = accent,
                contentColor = onAccent
            )
            if (nowMinutes != null) {
                Spacer(modifier = Modifier.height(10.dp))
                SessionProgress(
                    nowMinutes = nowMinutes,
                    session = item.session,
                    trackColor = accent.copy(alpha = 0.18f),
                    fillColor = accent
                )
            }
        }
    }
}

/**
 * Small status chip («در حال برگزاری» / «کلاس بعدی»): ongoing is a solid
 * primary pill, an upcoming class is a paper pill with the accent dot.
 */
@Composable
private fun StatusPill(label: String, ongoing: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val container = if (ongoing) scheme.primary else scheme.surface
    val content = if (ongoing) scheme.onPrimary else scheme.onSurface
    Surface(shape = TermChinDesign.PillShape, color = container) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (ongoing) scheme.onPrimary else scheme.primary)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = content,
                maxLines = 1
            )
        }
    }
}

/**
 * Countdown capsule: a clock-prefixed timer. Owns the
 * `home_now_next_countdown` tag.
 */
@Composable
private fun CountdownBadge(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        shape = TermChinDesign.PillShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 11.dp, vertical = 5.dp)
                .testTag("home_now_next_countdown"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlainTimelineRow(
    item: UpcomingSession,
    nowMinutes: Int
) {
    val dimmed = item.session.endMinutes <= nowMinutes
    val alpha = if (dimmed) 0.55f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(56.dp)
        ) {
            Text(
                text = JalaliDate.toFaDigits(item.session.startTime),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 1
            )
            Text(
                text = JalaliDate.toFaDigits(item.session.endTime),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(36.dp)
                .clip(TermChinDesign.MicroShape)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.section.courseName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildString {
                if (item.session.location.isNotBlank()) append(item.session.location)
                if (item.session.weekType != WeekType.EVERY_WEEK) {
                    if (isNotEmpty()) append(" \u2022 ")
                    append(if (item.session.weekType == WeekType.ODD_WEEKS) "هفته فرد" else "هفته زوج")
                }
            }
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Semester timeline — wall-clock progress through the configured term length
 * (default 16 weeks / 112 days; configurable in Settings).
 *
 * This is deliberately NOT academic achievement: [elapsedDays] counts real days
 * since [semesterStartEpochDay], [progress] is clamped to 0..1 and every
 * boundary state (missing start date, before start, completed) is explicit so
 * the hero never invents a date or shows a percentage outside 0..100.
 */
const val SEMESTER_TOTAL_DAYS = 112
const val SEMESTER_TOTAL_WEEKS = 16

enum class SemesterTimelineState {
    NOT_CONFIGURED,
    BEFORE_START,
    IN_PROGRESS,
    COMPLETED
}

data class SemesterTimeline(
    val state: SemesterTimelineState,
    val totalDays: Int = SEMESTER_TOTAL_DAYS,
    val elapsedDays: Int = 0,
    val remainingDays: Int = SEMESTER_TOTAL_DAYS,
    val countdownDays: Int = 0,
    val currentWeek: Int = 0,
    val startEpochDay: Long? = null,
    val endEpochDay: Long? = null
) {
    /** Elapsed fraction in 0..1; never NaN and never outside bounds. */
    val progress: Float
        get() = (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)

    val progressPercent: Int
        get() = (progress * 100f).roundToInt().coerceIn(0, 100)

    val elapsedWeeks: Int get() = elapsedDays / 7
    val elapsedExtraDays: Int get() = elapsedDays % 7
    val remainingWeeks: Int get() = remainingDays / 7
    val remainingExtraDays: Int get() = remainingDays % 7
    val totalWeeks: Int get() = (totalDays / 7).coerceAtLeast(1)
}

/**
 * Pure timeline derivation from the real semester start (epoch day), today and
 * the configured term length in weeks. Null start -> configuration state.
 * Times before start yield a countdown, and anything at or after
 * start + weeks * 7 days is a completed 100% semester.
 */
fun semesterTimeline(
    nowEpochDay: Long,
    semesterStartEpochDay: Long?,
    semesterWeeks: Int = SEMESTER_TOTAL_WEEKS
): SemesterTimeline {
    if (semesterStartEpochDay == null) {
        return SemesterTimeline(state = SemesterTimelineState.NOT_CONFIGURED)
    }
    val weeks = normalizeSemesterWeeks(semesterWeeks)
    val totalDays = weeks * 7
    val endEpochDay = semesterStartEpochDay + totalDays
    return when {
        nowEpochDay < semesterStartEpochDay -> SemesterTimeline(
            state = SemesterTimelineState.BEFORE_START,
            totalDays = totalDays,
            elapsedDays = 0,
            remainingDays = totalDays,
            countdownDays = (semesterStartEpochDay - nowEpochDay)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt(),
            currentWeek = 0,
            startEpochDay = semesterStartEpochDay,
            endEpochDay = endEpochDay
        )
        nowEpochDay >= endEpochDay -> SemesterTimeline(
            state = SemesterTimelineState.COMPLETED,
            totalDays = totalDays,
            elapsedDays = totalDays,
            remainingDays = 0,
            countdownDays = 0,
            currentWeek = weeks,
            startEpochDay = semesterStartEpochDay,
            endEpochDay = endEpochDay
        )
        else -> {
            val elapsed = (nowEpochDay - semesterStartEpochDay)
                .coerceIn(0L, totalDays.toLong())
                .toInt()
            SemesterTimeline(
                state = SemesterTimelineState.IN_PROGRESS,
                totalDays = totalDays,
                elapsedDays = elapsed,
                remainingDays = totalDays - elapsed,
                countdownDays = 0,
                currentWeek = (elapsed / 7 + 1).coerceIn(1, weeks),
                startEpochDay = semesterStartEpochDay,
                endEpochDay = endEpochDay
            )
        }
    }
}

/** «۶ هفته و ۲ روز» — a zero day part is omitted unless both parts are zero. */
fun formatWeeksDaysFa(weeks: Int, days: Int): String {
    val safeWeeks = weeks.coerceAtLeast(0)
    val safeDays = days.coerceAtLeast(0)
    return when {
        safeWeeks > 0 && safeDays > 0 ->
            "${JalaliDate.toFaDigits(safeWeeks)} هفته و ${JalaliDate.toFaDigits(safeDays)} روز"
        safeWeeks > 0 -> "${JalaliDate.toFaDigits(safeWeeks)} هفته"
        else -> "${JalaliDate.toFaDigits(safeDays)} روز"
    }
}

/** Human Jalali date for semester start/end labels, e.g. «۳ مهر ۱۴۰۴». */
fun formatSemesterDateFa(epochDay: Long): String {
    val date = JalaliDate.fromEpochDay(epochDay)
        ?: return JalaliDate.toFaDigits(epochDay.toString())
    return "${JalaliDate.toFaDigits(date.day)} ${JalaliDate.monthNameFa(date.month)} ${JalaliDate.toFaDigits(date.year)}"
}

/**
 * Semester hero: the one signature gradient card on the dashboard. It pairs
 * term facts (credits, class days, gaps, courses) with the live [SemesterTimeline]
 * so the student sees "where am I in the term?" at a glance — and only when the
 * gap is substantial, a route to the schedule builder.
 */
@Composable
internal fun OverviewCard(
    credits: Int,
    target: Int,
    activeDays: Int,
    gapMinutes: Int,
    courseCount: Int,
    onOptimize: () -> Unit,
    modifier: Modifier = Modifier,
    semesterStartEpochDay: Long? = null,
    semesterWeeks: Int = SEMESTER_TOTAL_WEEKS,
    nowEpochDay: Long = JalaliDate.todayEpochDay(),
    onConfigureSemester: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val ink = AuroraOnPrism
    val timeline = semesterTimeline(nowEpochDay, semesterStartEpochDay, semesterWeeks)
    // Fills from zero on first paint, then re-animates whenever the timeline
    // state changes — the ring and bar read as live measures, not decoration.
    val animatedProgress = remember { Animatable(0f) }
    LaunchedEffect(timeline.progress, timeline.state) {
        animatedProgress.animateTo(
            targetValue = timeline.progress,
            animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
        )
    }
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_overview_card"),
        tone = AuroraTone.Prism,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ink)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = "نمای کلی ترم",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ink,
                            modifier = Modifier.semantics { heading() }
                        )
                    }
                    Text(
                        text = if (target > 0) {
                            "${JalaliDate.toFaDigits(credits)} از ${JalaliDate.toFaDigits(target)} واحد"
                        } else {
                            "${JalaliDate.toFaDigits(credits)} واحد ثبت شده"
                        },
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ink,
                        modifier = Modifier.testTag("home_overview_credits_value")
                    )
                    Text(
                        text = "واحدهای اخذشده در ترم جاری",
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.84f)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                TimelineRing(
                    timeline = timeline,
                    animatedProgress = animatedProgress.value
                )
            }

            SemesterTimelinePanel(
                timeline = timeline,
                animatedProgress = animatedProgress.value,
                onConfigureSemester = onConfigureSemester
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStat(
                    value = "${JalaliDate.toFaDigits(activeDays)} روز",
                    label = "روز کلاسی",
                    modifier = Modifier.weight(1f)
                )
                HeroStat(
                    value = formatGapFa(gapMinutes),
                    label = "تایم خالی",
                    modifier = Modifier.weight(1.6f)
                )
                HeroStat(
                    value = "${JalaliDate.toFaDigits(courseCount)} درس",
                    label = "درس",
                    modifier = Modifier.weight(1f)
                )
            }

            if (gapMinutes >= GAP_OPTIMIZE_THRESHOLD_MINUTES) {
                Button(
                    onClick = onOptimize,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("home_optimize_schedule_button"),
                    shape = TermChinDesign.ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ink,
                        contentColor = scheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "بازبینی در برنامه‌ساز",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

/**
 * The timeline block inside the hero: week counter, animated progress bar,
 * start/end dates and elapsed/remaining spans. Missing semester start shows a
 * configuration state that routes to Settings instead of inventing a date.
 */
@Composable
private fun SemesterTimelinePanel(
    timeline: SemesterTimeline,
    animatedProgress: Float,
    onConfigureSemester: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = AuroraOnPrism
    val panelShape = TermChinDesign.RowShape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("semester_timeline_progress")
            .clip(panelShape)
            .background(Color.White.copy(alpha = 0.13f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), panelShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (timeline.state) {
            SemesterTimelineState.NOT_CONFIGURED -> {
                Text(
                    text = "زمان‌بندی ترم تنظیم نشده",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = ink
                )
                Text(
                    text = "برای نمایش هفته جاری و پیشرفت زمانی ترم، تاریخ شروع را در تنظیمات وارد کنید.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ink.copy(alpha = 0.86f)
                )
                Button(
                    onClick = onConfigureSemester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("home_configure_semester_button"),
                    shape = TermChinDesign.ControlShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ink,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "تنظیم تاریخ شروع ترم",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
            SemesterTimelineState.BEFORE_START -> {
                TimelineHeaderRow(
                    title = "ترم هنوز شروع نشده",
                    subtitle = "شروع از ${formatSemesterDateFa(timeline.startEpochDay ?: 0L)}",
                    badge = "${formatWeeksDaysFa(timeline.countdownDays / 7, timeline.countdownDays % 7)} تا شروع",
                    badgeTag = "semester_timeline_countdown"
                )
                TimelineBar(progress = animatedProgress)
                TimelineDates(
                    startEpochDay = timeline.startEpochDay,
                    endEpochDay = timeline.endEpochDay
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimelineMetric(
                        label = "شمارش معکوس",
                        value = formatWeeksDaysFa(timeline.countdownDays / 7, timeline.countdownDays % 7),
                        tag = "semester_timeline_remaining",
                        modifier = Modifier.weight(1f)
                    )
                    TimelineMetric(
                        label = "طول ترم",
                        value = "${JalaliDate.toFaDigits(timeline.totalWeeks)} هفته",
                        tag = "semester_timeline_elapsed",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SemesterTimelineState.IN_PROGRESS -> {
                TimelineHeaderRow(
                    title = "هفته ${JalaliDate.toFaDigits(timeline.currentWeek)} از ${JalaliDate.toFaDigits(timeline.totalWeeks)}",
                    subtitle = "پیشرفت زمانی ترم",
                    badge = "${JalaliDate.toFaDigits(timeline.progressPercent)}٪ سپری شده",
                    badgeTag = "semester_timeline_week"
                )
                TimelineBar(progress = animatedProgress)
                TimelineDates(
                    startEpochDay = timeline.startEpochDay,
                    endEpochDay = timeline.endEpochDay
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimelineMetric(
                        label = "گذشته",
                        value = formatWeeksDaysFa(timeline.elapsedWeeks, timeline.elapsedExtraDays),
                        tag = "semester_timeline_elapsed",
                        modifier = Modifier.weight(1f)
                    )
                    TimelineMetric(
                        label = "باقی‌مانده",
                        value = formatWeeksDaysFa(timeline.remainingWeeks, timeline.remainingExtraDays),
                        tag = "semester_timeline_remaining",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SemesterTimelineState.COMPLETED -> {
                TimelineHeaderRow(
                    title = "ترم کامل شد",
                    subtitle = "همهٔ ${JalaliDate.toFaDigits(timeline.totalWeeks)} هفته سپری شده است",
                    badge = "۱۰۰٪ تکمیل",
                    badgeTag = "semester_timeline_week"
                )
                TimelineBar(progress = animatedProgress)
                TimelineDates(
                    startEpochDay = timeline.startEpochDay,
                    endEpochDay = timeline.endEpochDay
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimelineMetric(
                        label = "گذشته",
                        value = "${JalaliDate.toFaDigits(timeline.totalWeeks)} هفته",
                        tag = "semester_timeline_elapsed",
                        modifier = Modifier.weight(1f)
                    )
                    TimelineMetric(
                        label = "باقی‌مانده",
                        value = "۰ روز",
                        tag = "semester_timeline_remaining",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineHeaderRow(
    title: String,
    subtitle: String,
    badge: String,
    badgeTag: String
) {
    val ink = AuroraOnPrism
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = badge,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = ink,
            maxLines = 1,
            modifier = Modifier
                .clip(TermChinDesign.PillShape)
                .background(Color.White.copy(alpha = 0.2f))
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag(badgeTag)
        )
    }
}

/** Animated horizontal timeline bar (RTL-aware), white ink on a translucent track. */
@Composable
private fun TimelineBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val ink = AuroraOnPrism
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(16.dp)
            .testTag("semester_timeline_bar")
    ) {
        drawTimelineBar(progress = progress, ink = ink)
    }
}

private fun DrawScope.drawTimelineBar(progress: Float, ink: Color) {
    val trackHeight = 8.dp.toPx()
    val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
    val top = (size.height - trackHeight) / 2f
    drawRoundRect(
        color = ink.copy(alpha = 0.22f),
        topLeft = Offset(0f, top),
        size = Size(size.width, trackHeight),
        cornerRadius = radius
    )
    val fraction = progress.coerceIn(0f, 1f)
    val rtl = layoutDirection == LayoutDirection.Rtl
    if (fraction > 0f) {
        val fillWidth = (size.width * fraction).coerceAtLeast(trackHeight)
        val fillLeft = if (rtl) size.width - fillWidth else 0f
        drawRoundRect(
            color = ink,
            topLeft = Offset(fillLeft, top),
            size = Size(fillWidth, trackHeight),
            cornerRadius = radius
        )
    }
    val knobRadius = 5.dp.toPx()
    val rawKnobX = if (rtl) size.width * (1f - fraction) else size.width * fraction
    val knobX = rawKnobX.coerceIn(knobRadius, size.width - knobRadius)
    val centerY = size.height / 2f
    drawCircle(
        color = ink.copy(alpha = 0.32f),
        radius = knobRadius + 2.dp.toPx(),
        center = Offset(knobX, centerY)
    )
    drawCircle(
        color = Color.White,
        radius = knobRadius,
        center = Offset(knobX, centerY)
    )
}

@Composable
private fun TimelineDates(
    startEpochDay: Long?,
    endEpochDay: Long?
) {
    val ink = AuroraOnPrism
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "شروع ترم",
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.72f),
                maxLines = 1
            )
            Text(
                text = startEpochDay?.let { formatSemesterDateFa(it) } ?: "—",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = ink,
                maxLines = 1,
                modifier = Modifier.testTag("semester_timeline_start")
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "پایان ترم",
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.72f),
                maxLines = 1
            )
            Text(
                text = endEpochDay?.let { formatSemesterDateFa(it) } ?: "—",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = ink,
                maxLines = 1,
                modifier = Modifier.testTag("semester_timeline_end")
            )
        }
    }
}

@Composable
private fun TimelineMetric(
    label: String,
    value: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    val ink = AuroraOnPrism
    Column(
        modifier = modifier
            .clip(TermChinDesign.ControlShape)
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ink.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(tag)
        )
    }
}

/** 270-degree timeline ring on the prism hero: white ink on a translucent track. */
@Composable
private fun TimelineRing(
    timeline: SemesterTimeline,
    animatedProgress: Float
) {
    val ink = AuroraOnPrism
    val configured = timeline.state != SemesterTimelineState.NOT_CONFIGURED
    Box(
        modifier = Modifier
            .size(88.dp)
            .testTag("semester_timeline_ring"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(88.dp)) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = ink.copy(alpha = 0.22f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (configured) {
                drawArc(
                    color = ink,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = if (configured) {
                    "${JalaliDate.toFaDigits(timeline.progressPercent)}٪"
                } else {
                    "—"
                },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = ink,
                maxLines = 1,
                modifier = Modifier.testTag("semester_timeline_percent")
            )
            Text(
                text = when (timeline.state) {
                    SemesterTimelineState.NOT_CONFIGURED -> "تنظیم نشده"
                    SemesterTimelineState.BEFORE_START -> "شروع نشده"
                    SemesterTimelineState.IN_PROGRESS -> "طی‌شده"
                    SemesterTimelineState.COMPLETED -> "تکمیل"
                },
                style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.82f),
                maxLines = 1
            )
        }
    }
}

/** Quiet metric readout on the prism gradient. */
@Composable
private fun HeroStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val ink = AuroraOnPrism
    val longValue = value.length > 6
    Column(
        modifier = modifier.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = value,
            style = if (longValue) {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
            },
            color = ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ink.copy(alpha = 0.82f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Contextual issues only: renders nothing when the list is empty, so a clean
 * program shows no warning card at all. Each row carries its own icon (never
 * color alone) and a route to the existing workflow that fixes it.
 */
@Composable
internal fun AttentionCard(
    items: List<AttentionItem>,
    onAction: (AttentionKind) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_attention_card"),
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(TermChinDesign.ControlShape)
                        .background(scheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = scheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "نیاز به توجه",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = scheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "این موارد را پیش از شروع هفته بررسی کنید",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            items.forEach { item ->
                AttentionRow(
                    item = item,
                    onAction = { onAction(item.kind) }
                )
            }
        }
    }
}

@Composable
private fun AttentionRow(
    item: AttentionItem,
    onAction: () -> Unit
) {
    val icon: ImageVector = when (item.kind) {
        AttentionKind.CLASS_CONFLICT -> Icons.Default.Schedule
        AttentionKind.EXAM_CONFLICT -> Icons.Default.Event
        AttentionKind.MISSING_SEMESTER_START -> Icons.Default.Settings
        AttentionKind.EXAM_WARNING -> Icons.Default.WarningAmber
    }
    val actionLabel: String = when (item.kind) {
        AttentionKind.CLASS_CONFLICT -> "مشاهده جدول"
        AttentionKind.EXAM_CONFLICT -> "مشاهده امتحانات"
        AttentionKind.MISSING_SEMESTER_START -> "تنظیم در تنظیمات"
        AttentionKind.EXAM_WARNING -> "مشاهده امتحانات"
    }
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(scheme.errorContainer.copy(alpha = 0.42f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(TermChinDesign.IconMd)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onAction,
                modifier = Modifier
                    .heightIn(min = TermChinDesign.MinTouchHeight)
                    .testTag("home_attention_action_${item.kind.name}")
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
