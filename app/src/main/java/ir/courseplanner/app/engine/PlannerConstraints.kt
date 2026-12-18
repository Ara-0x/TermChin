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
    BANNED_INSTRUCTOR("استاد ممنوع")
}

/**
 * Immutable planner constraints.
 *
 * Hard constraints are applied before the search starts (blocked slots,
 * locked groups, banned instructors) or during backtracking (max days per
 * week). Preferred instructors are soft: they add a score bonus to matching
 * selected groups without removing any candidate.
 */
data class PlannerConstraints(
    val blockedSlots: List<BlockedSlot> = emptyList(),
    val bannedInstructors: Set<String> = emptySet(),
    val preferredInstructors: Set<String> = emptySet(),
    val lockedGroups: Map<Long, Long> = emptyMap(),
    val maxDaysPerWeek: Int? = null
) {
    val isEmpty: Boolean
        get() = blockedSlots.isEmpty() &&
            bannedInstructors.isEmpty() &&
            preferredInstructors.isEmpty() &&
            lockedGroups.isEmpty() &&
            maxDaysPerWeek == null

    /** Number of active rules, used for the planner badge and chip list. */
    val activeConstraintCount: Int
        get() = blockedSlots.size +
            bannedInstructors.size +
            preferredInstructors.size +
            lockedGroups.size +
            if (maxDaysPerWeek != null) 1 else 0

    /**
     * Canonical form before persistence/comparison: instructor names are
     * normalized (titles stripped, Arabic letters unified, ZWNJ removed) and
     * blank names are dropped.
     */
    fun normalized(): PlannerConstraints = copy(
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
            .toSortedSet()
    )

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
