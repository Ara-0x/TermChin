package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.ClassSession

/**
 * One user-defined "cannot attend" window. Touching borders are NOT an
 * overlap (same rule as class-to-class conflicts).
 */
data class BlockedSlot(
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String
) {
    val startMinutes: Int? get() = ClassSession.parseTimeMinutesOrNull(startTime)
    val endMinutes: Int? get() = ClassSession.parseTimeMinutesOrNull(endTime)

    /** A slot is applicable only when the day, times and order are valid. */
    val isValid: Boolean
        get() {
            if (dayOfWeek !in 0..6) return false
            val start = startMinutes ?: return false
            val end = endMinutes ?: return false
            return start < end
        }
}

/** Why a group was removed by the hard pre-filter. */
enum class PlannerConstraintType(val titleFa: String) {
    BLOCKED_SLOT("بازهٔ مسدود"),
    LOCKED_GROUP("گروه قفل‌شده"),
    BANNED_INSTRUCTOR("استاد ممنوع"),
    EARLIEST_START("شروع زودتر از حد مجاز"),
    LATEST_END("پایان دیرتر از حد مجاز"),
    UNAVAILABLE_DAY("روز غیرقابل حضور"),
    MAX_CLASSES_PER_DAY("حداکثر کلاس در روز"),
    MAX_DAILY_CREDITS("حداکثر واحد روزانه")
}

/** Identifies which soft preference a valid schedule had to trade off. */
enum class SoftPreferenceKind(val titleFa: String) {
    PREFERRED_INSTRUCTOR("استاد ترجیحی"),
    PREFERRED_DAY("روز ترجیحی"),
    AVOIDED_DAY("روز نامطلوب"),
    PREFERRED_FREE_TIME("زمان آزاد ترجیحی"),
    PREFERRED_CLASSES_PER_DAY("حد ترجیحی کلاس در روز"),
    BALANCED_LOAD("توازن بار روزانه"),
    MAX_GAP("سقف گپ دلخواه"),
    CONSECUTIVE_CLASSES("کلاس‌های پیوسته"),
    SHORTER_WAITS("انتظار کوتاه‌تر"),
    LONG_GAPS_PER_DAY("گپ‌های بلند روزانه")
}

/** One soft rule that the winning (still valid) schedule could not satisfy. */
data class SoftViolation(
    val kind: SoftPreferenceKind,
    val detailFa: String
) {
    val titleFa: String get() = kind.titleFa
}

/**
 * Immutable planner constraints.
 *
 * HARD rules are enforced by the generator and can never be violated by a
 * returned schedule:
 *  - blocked slots, locked groups, banned instructors (pre-filter),
 *  - earliest class start / latest class end / unavailable weekdays (pre-filter),
 *  - max days per week, max classes per day, max daily credits (search pruning).
 *
 * SOFT rules never remove a candidate; they only shape the score and are
 * reported per schedule when they had to be traded off:
 *  - preferred instructors, preferred days, avoided days, preferred free slots,
 *  - preferred max classes per day, balanced daily load, max gap target,
 *    consecutive-class preference, shorter-waits preference, per-day long-gap
 *    allowance.
 */
data class PlannerConstraints(
    val blockedSlots: List<BlockedSlot> = emptyList(),
    val bannedInstructors: Set<String> = emptySet(),
    val preferredInstructors: Set<String> = emptySet(),
    val lockedGroups: Map<Long, Long> = emptyMap(),
    val maxDaysPerWeek: Int? = null,

    // ---- Hard time-window constraints ----
    val earliestStartTime: String? = null,
    val latestEndTime: String? = null,
    val unavailableDays: Set<Int> = emptySet(),

    // ---- Soft day / free-time preferences ----
    val preferredDays: Set<Int> = emptySet(),
    val avoidedDays: Set<Int> = emptySet(),
    val preferredFreeSlots: List<BlockedSlot> = emptyList(),

    // ---- Hard + soft daily workload constraints ----
    val maxClassesPerDay: Int? = null,
    val preferredClassesPerDay: Int? = null,
    val maxDailyCredits: Int? = null,
    val balanceDailyLoad: Boolean = false,

    // ---- Soft gap preferences ----
    val maxGapMinutes: Int? = null,
    val preferConsecutiveClasses: Boolean = false,
    val preferShorterWaits: Boolean = false,
    val maxLongGapsPerDay: Int? = null
) {
    val earliestStartMinutes: Int?
        get() = earliestStartTime?.let { ClassSession.parseTimeMinutesOrNull(it) }

    val latestEndMinutes: Int?
        get() = latestEndTime?.let { ClassSession.parseTimeMinutesOrNull(it) }

    val hasHardConstraints: Boolean
        get() = blockedSlots.isNotEmpty() ||
            bannedInstructors.isNotEmpty() ||
            lockedGroups.isNotEmpty() ||
            maxDaysPerWeek != null ||
            earliestStartTime != null ||
            latestEndTime != null ||
            unavailableDays.isNotEmpty() ||
            maxClassesPerDay != null ||
            maxDailyCredits != null

    val hasSoftPreferences: Boolean
        get() = preferredInstructors.isNotEmpty() ||
            preferredDays.isNotEmpty() ||
            avoidedDays.isNotEmpty() ||
            preferredFreeSlots.isNotEmpty() ||
            preferredClassesPerDay != null ||
            balanceDailyLoad ||
            maxGapMinutes != null ||
            preferConsecutiveClasses ||
            preferShorterWaits ||
            maxLongGapsPerDay != null

    val isEmpty: Boolean
        get() = !hasHardConstraints && !hasSoftPreferences

    /** Hard rules that can never be violated by a returned schedule. */
    val hardConstraintCount: Int
        get() = blockedSlots.size +
            bannedInstructors.size +
            lockedGroups.size +
            (if (maxDaysPerWeek != null) 1 else 0) +
            (if (earliestStartTime != null) 1 else 0) +
            (if (latestEndTime != null) 1 else 0) +
            unavailableDays.size +
            (if (maxClassesPerDay != null) 1 else 0) +
            (if (maxDailyCredits != null) 1 else 0)

    /** Soft preferences that only shape the score and are reported when traded off. */
    val softConstraintCount: Int
        get() = preferredInstructors.size +
            preferredDays.size +
            avoidedDays.size +
            preferredFreeSlots.size +
            (if (preferredClassesPerDay != null) 1 else 0) +
            (if (balanceDailyLoad) 1 else 0) +
            (if (maxGapMinutes != null) 1 else 0) +
            (if (preferConsecutiveClasses) 1 else 0) +
            (if (preferShorterWaits) 1 else 0) +
            (if (maxLongGapsPerDay != null) 1 else 0)

    /** Number of active rules, used for the planner badge and chip list. */
    val activeConstraintCount: Int
        get() = hardConstraintCount + softConstraintCount

    /**
     * Canonical form before persistence/comparison: instructor names are
     * normalized (titles stripped, Arabic letters unified, ZWNJ removed), blank
     * names and invalid times are dropped, weekdays are restricted to 0..6,
     * and conflicting day sets are resolved (unavailable > preferred > avoided).
     */
    fun normalized(): PlannerConstraints {
        val validUnavailable = unavailableDays.filter { it in 0..6 }.toSortedSet()
        val validPreferred = (preferredDays - validUnavailable).filter { it in 0..6 }.toSortedSet()
        val validAvoided = (avoidedDays - validUnavailable - validPreferred)
            .filter { it in 0..6 }
            .toSortedSet()
        return copy(
            blockedSlots = blockedSlots.map {
                it.copy(startTime = it.startTime.trim(), endTime = it.endTime.trim())
            },
            bannedInstructors = bannedInstructors
                .map(::normalizeInstructorName)
                .filter { it.isNotBlank() }
                .toSortedSet(),
            preferredInstructors = preferredInstructors
                .map(::normalizeInstructorName)
                .filter { it.isNotBlank() }
                .toSortedSet(),
            earliestStartTime = earliestStartTime
                ?.trim()
                ?.takeIf { it.isNotEmpty() && ClassSession.parseTimeMinutesOrNull(it) != null },
            latestEndTime = latestEndTime
                ?.trim()
                ?.takeIf { it.isNotEmpty() && ClassSession.parseTimeMinutesOrNull(it) != null },
            unavailableDays = validUnavailable,
            preferredDays = validPreferred,
            avoidedDays = validAvoided,
            preferredFreeSlots = preferredFreeSlots
                .map { it.copy(startTime = it.startTime.trim(), endTime = it.endTime.trim()) }
                .filter { it.isValid }
                .distinct()
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }, { it.endTime })),
            maxDaysPerWeek = maxDaysPerWeek?.takeIf { it in 1..7 },
            maxClassesPerDay = maxClassesPerDay?.takeIf { it > 0 },
            preferredClassesPerDay = preferredClassesPerDay?.takeIf { it > 0 },
            maxDailyCredits = maxDailyCredits?.takeIf { it > 0 },
            maxGapMinutes = maxGapMinutes?.takeIf { it >= 0 },
            maxLongGapsPerDay = maxLongGapsPerDay?.takeIf { it >= 0 }
        )
    }

    companion object {
        val EMPTY = PlannerConstraints()
    }
}

/**
 * Normalizes an instructor name for comparison/storage while callers keep the
 * original section instructor text for display:
 * - trim and collapse internal whitespace;
 * - Arabic yeh/kaf → Persian yeh/kaf;
 * - remove ZWNJ (so «می‌رود» and «میرود» compare equal);
 * - strip common academic titles (دکتر، مهندس، استاد).
 */
fun normalizeInstructorName(raw: String): String {
    if (raw.isBlank()) return ""
    val unified = raw
        .replace('\u064A', '\u06CC') // Arabic ي -> Persian ی
        .replace('\u0643', '\u06A9') // Arabic ك -> Persian ک
        .replace("\u200C", "") // ZWNJ
        .replace(Regex("\\s+"), " ")
        .trim()
    if (unified.isEmpty()) return ""
    val titles = setOf("دکتر", "مهندس", "استاد")
    return unified
        .split(' ')
        .filterNot { it in titles }
        .joinToString(" ")
        .trim()
}

/** A selected course left with zero candidates because of hard constraints. */
data class CourseConstraintRemoval(
    val courseId: Long,
    val courseName: String,
    val constraints: Set<PlannerConstraintType>,
    val removedCount: Int = 0,
    val totalCount: Int = 0
)

/** Result of applying the pure pre-search filter (rules 1–3). */
data class CandidateFilterResult(
    val courses: List<GeneratorCourse>,
    val removals: List<CourseConstraintRemoval>
)
