package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Conflict
import ir.courseplanner.app.data.model.ConflictType
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType

enum class OptimizationPreference(val titleFa: String, val descriptionFa: String) {
    BALANCED("بهترین توازن کلی", "ترکیب بهینه حداقل روز و کمترین فاصله خالی"),
    MIN_GAPS("حداقل گپ و زمان مرده", "کلاس‌های پشت سر هم با کمترین زمان انتظار در دانشگاه"),
    MIN_DAYS("فشرده‌ترین روزها", "کمترین تعداد روزهای حضور در دانشگاه"),
    NO_EARLY_MORNING("شروع دیرتر (بدون ۸ صبح)", "اولویت با برنامه‌هایی که کلاس ۸ صبح ندارند")
}

/** One weekday's real load: used by the comparison cards and explanations. */
data class DayLoad(
    val dayOfWeek: Int,
    val sessionCount: Int,
    val classMinutes: Int,
    val credits: Int,
    val gapMinutes: Int = 0
)

data class ScoredSchedule(
    val schedule: List<SectionWithDetails>,
    /** Final user-facing score: [rawScore] clamped into 0..100 (never faked). */
    val score: Int,
    val totalGapMinutes: Int,
    /**
     * DISPLAY metric: distinct university days in the week, counting the union
     * of odd and even weeks. A day that only has an odd-week class still counts,
     * because the student has to keep that day free. See [ScheduleEngine.weeklyActiveDays]
     * for the parity-aware figure the SCORE is computed from.
     */
    val activeDaysCount: Int,
    /**
     * DISPLAY metric: sessions starting at/before 08:00 (union of parities).
     * See [ScheduleEngine.weeklyEarlyMorningCount] for the scoring figure.
     */
    val earlyMorningClassCount: Int,
    val totalWeeklyHours: Float,
    val tags: List<String>,
    /**
     * Explainable parts: the +100 base, the weighted deductions and — only when
     * the score had to be limited — an explicit clamp row. The deltas always add
     * up to [score], so the breakdown can never contradict the headline number.
     */
    val breakdown: List<ScoreComponent> = emptyList(),
    /**
     * Unclamped score. Invariant: `breakdown.sumOf { it.delta } == rawScore`,
     * and [score] is exactly [rawScore] limited to 0..100.
     */
    val rawScore: Int = score,
    /**
     * SCORING metric: weekly-average attendance days. A day whose only classes
     * are biweekly (odd-only or even-only) is attended every other week and
     * therefore counts 0.5 instead of 1.0.
     */
    val weeklyActiveDays: Double = activeDaysCount.toDouble(),
    /** SCORING metric: weekly-average number of early sessions (biweekly = 0.5). */
    val weeklyEarlyMorningCount: Double = earlyMorningClassCount.toDouble(),
    /** Earliest session start (minutes from midnight), or null for an empty schedule. */
    val earliestStartMinutes: Int? = null,
    /** Latest session end (minutes from midnight), or null for an empty schedule. */
    val latestEndMinutes: Int? = null,
    /** Real per-weekday distribution sorted by weekday (only days with classes). */
    val dailyLoads: List<DayLoad> = emptyList(),
    /** Soft preferences this valid schedule had to trade off (empty when all met). */
    val softViolations: List<SoftViolation> = emptyList(),
    /**
     * Data-derived labels computed across the returned result set, e.g.
     * «کمترین گپ»، «کمترین روزها»، «شروع دیرتر»، «بهترین توازن کلی».
     */
    val highlights: List<String> = emptyList()
)

/** One explainable line of the quality score. [delta] is negative for deductions. */
data class ScoreComponent(
    val labelFa: String,
    val delta: Int
)

/** One selected course as seen by the generator (name kept for user-facing reports). */
data class GeneratorCourse(
    val courseName: String,
    val sections: List<SectionWithDetails>,
    /** Stable course id used by [PlannerConstraints.lockedGroups]. */
    val courseId: Long = 0L
) {
    /** Legacy callers without an explicit id can still use section.course.id. */
    val resolvedCourseId: Long
        get() = courseId.takeIf { it > 0L } ?: sections.firstOrNull()?.course?.id ?: 0L
}

/** Pairwise impossibility: every group of A clashes with every group of B. */
data class ScheduleConflictDiagnosis(
    val courseA: String,
    val courseB: String,
    val detailFa: String
)

/** Structured explanation for a zero-valid-schedule search. */
data class ScheduleDiagnosis(
    /** Pairs of selected courses whose every group pair overlaps. */
    val impossiblePairs: List<ScheduleConflictDiagnosis> = emptyList(),
    /** Human-readable description of hard caps that pruned the search. */
    val activeHardLimits: List<String> = emptyList(),
    /** Concrete relaxations the student can try, most specific first. */
    val suggestions: List<String> = emptyList()
)

/** Full outcome of a generation run — never silently drops a course. */
data class ScheduleSearchResult(
    /** Top-K schedules, best first. */
    val ranked: List<ScoredSchedule>,
    /** Every valid combination found (before the top-K cut). */
    val totalValid: Int,
    /** True when the leaf cap stopped the search early (best-so-far is kept). */
    val truncated: Boolean,
    /** Selected courses that had zero usable sections and were reported, not dropped. */
    val skippedCourses: List<String>,
    /** Structured explanation for courses emptied by hard constraints. */
    val constraintRemovals: List<CourseConstraintRemoval> = emptyList(),
    /** True when the search was cancelled by the caller (no result was stored). */
    val cancelled: Boolean = false,
    /** Populated when the search produced zero valid schedules. */
    val diagnosis: ScheduleDiagnosis? = null
) {
    /**
     * True only when EVERY selected course got a usable section.
     *
     * An incomplete result is informational: it may be shown (with the skipped
     * course names) but it must never replace the user's current program, since
     * that would silently drop the courses listed in [skippedCourses]. See
     * `CourseRepository.applySchedule`, which refuses to persist such a result.
     */
    val isComplete: Boolean get() = skippedCourses.isEmpty()
}

object ScheduleEngine {

    /**
     * Checks if two time intervals overlap (strictly overlap, touching borders is not an overlap).
     */
    fun timesOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean {
        return maxOf(startA, startB) < minOf(endA, endB)
    }

    /**
     * Checks if two sections conflict in either class schedule or exam schedule.
     * Takes week recurrence (every week, even, odd) into account.
     */
    fun checkConflict(sectionA: SectionWithDetails, sectionB: SectionWithDetails): Conflict? {
        // 1. Check class session overlap
        for (sessA in sectionA.sessions) {
            for (sessB in sectionB.sessions) {
                if (sessA.dayOfWeek == sessB.dayOfWeek) {
                    // Check week parity overlap (e.g., EVEN vs ODD weeks do NOT conflict)
                    if (sessA.weekType.overlapsWith(sessB.weekType)) {
                        if (timesOverlap(sessA.startMinutes, sessA.endMinutes, sessB.startMinutes, sessB.endMinutes)) {
                            val dayNameFa = ClassSession.getDayName(sessA.dayOfWeek, isFarsi = true)
                            val dayNameEn = ClassSession.getDayName(sessA.dayOfWeek, isFarsi = false)
                            val clashTime = "${maxOf(sessA.startTime, sessB.startTime)} - ${minOf(sessA.endTime, sessB.endTime)}"
                            val weekDetailFa = if (sessA.weekType != WeekType.EVERY_WEEK || sessB.weekType != WeekType.EVERY_WEEK) {
                                " (${sessA.weekType.titleFa} / ${sessB.weekType.titleFa})"
                            } else ""

                            return Conflict(
                                type = ConflictType.CLASS_TIME_OVERLAP,
                                sectionA = sectionA,
                                sectionB = sectionB,
                                description = "Time clash between ${sectionA.courseName} (Sec ${sectionA.sectionCode}) and ${sectionB.courseName} (Sec ${sectionB.sectionCode}) on $dayNameEn ($clashTime)",
                                descriptionFa = "تداخل کلاسی در روز $dayNameFa$weekDetailFa ساعت $clashTime بین «${sectionA.courseName}» و «${sectionB.courseName}»",
                                dayOfWeek = sessA.dayOfWeek,
                                timeRange = clashTime
                            )
                        }
                    }
                }
            }
        }

        // 2. Check exam date & time overlap — DEFINITE conflicts only.
        // Same day with unknown/missing times is NOT a conflict here; see
        // checkExamWarning() which reports it as insufficient-data instead.
        val examDateA = sectionA.examDate.trim()
        val examDateB = sectionB.examDate.trim()
        if (examDateA.isNotBlank() && examDateB.isNotBlank() && examDateA == examDateB) {
            val startA = ClassSession.parseTimeMinutesOrNull(sectionA.section.examStartTime)
            val endA = ClassSession.parseTimeMinutesOrNull(sectionA.section.examEndTime)
            val startB = ClassSession.parseTimeMinutesOrNull(sectionB.section.examStartTime)
            val endB = ClassSession.parseTimeMinutesOrNull(sectionB.section.examEndTime)

            if (startA != null && endA != null && startB != null && endB != null &&
                startA < endA && startB < endB
            ) {
                if (timesOverlap(startA, endA, startB, endB)) {
                    val clashTime = "${maxOf(sectionA.section.examStartTime, sectionB.section.examStartTime)} - ${minOf(sectionA.section.examEndTime, sectionB.section.examEndTime)}"
                    return Conflict(
                        type = ConflictType.EXAM_OVERLAP,
                        sectionA = sectionA,
                        sectionB = sectionB,
                        description = "Final exam overlap on $examDateA ($clashTime) between ${sectionA.courseName} and ${sectionB.courseName}",
                        descriptionFa = "تداخل تاریخ امتحان در $examDateA ساعت $clashTime بین «${sectionA.courseName}» و «${sectionB.courseName}»",
                        timeRange = "$examDateA $clashTime"
                    )
                }
            }
        }

        return null
    }

    /**
     * Same exam day, but at least one side lacks usable start/end times.
     * Returns an [ConflictType.EXAM_SAME_DAY_WARNING] (insufficient data),
     * or null when there is nothing to warn about:
     * - different/blank exam days → null
     * - both sides fully timed (overlap or disjoint is owned by [checkConflict]) → null
     *
     * The generator and conflict banners must treat warnings as non-blocking.
     */
    fun checkExamWarning(sectionA: SectionWithDetails, sectionB: SectionWithDetails): Conflict? {
        val examDateA = sectionA.examDate.trim()
        val examDateB = sectionB.examDate.trim()
        if (examDateA.isBlank() || examDateA != examDateB) return null

        val aFull = ClassSession.parseTimeMinutesOrNull(sectionA.section.examStartTime) != null &&
            ClassSession.parseTimeMinutesOrNull(sectionA.section.examEndTime) != null
        val bFull = ClassSession.parseTimeMinutesOrNull(sectionB.section.examStartTime) != null &&
            ClassSession.parseTimeMinutesOrNull(sectionB.section.examEndTime) != null
        if (aFull && bFull) return null

        return Conflict(
            type = ConflictType.EXAM_SAME_DAY_WARNING,
            sectionA = sectionA,
            sectionB = sectionB,
            description = "Same exam day ($examDateA) for ${sectionA.courseName} and ${sectionB.courseName}, but exam times are incomplete",
            descriptionFa = "هر دو امتحان در تاریخ $examDateA است ولی ساعت دقیق حداقل یکی مشخص نیست؛ لطفاً برنامه امتحانات را بررسی کنید («${sectionA.courseName}» و «${sectionB.courseName}»)",
            timeRange = examDateA
        )
    }

    /** All same-day-with-unknown-time exam pairs (warnings, non-blocking). */
    fun findExamWarnings(sections: List<SectionWithDetails>): List<Conflict> {
        val warnings = mutableListOf<Conflict>()
        for (i in 0 until sections.size) {
            for (j in i + 1 until sections.size) {
                val warning = checkExamWarning(sections[i], sections[j])
                if (warning != null) warnings.add(warning)
            }
        }
        return warnings
    }

    /**
     * Finds all pairwise conflicts in a list of sections.
     */
    fun findAllConflicts(sections: List<SectionWithDetails>): List<Conflict> {
        val conflicts = mutableListOf<Conflict>()
        for (i in 0 until sections.size) {
            for (j in i + 1 until sections.size) {
                val conflict = checkConflict(sections[i], sections[j])
                if (conflict != null) {
                    conflicts.add(conflict)
                }
            }
        }
        return conflicts
    }

    /**
     * Checks if a candidate section conflicts with any already enrolled sections.
     */
    fun findConflictWithCurrent(
        candidate: SectionWithDetails,
        currentSections: List<SectionWithDetails>
    ): Conflict? {
        for (enrolled in currentSections) {
            if (enrolled.section.id == candidate.section.id) continue
            if (enrolled.course.id == candidate.course.id) continue
            val conflict = checkConflict(candidate, enrolled)
            if (conflict != null) return conflict
        }
        return null
    }

    /**
     * Deterministic ranking order: real score first, then the tie-breakers a
     * student would pick by hand (fewer idle minutes, fewer university days,
     * fewer early-morning sessions) and finally a stable section-id tie-break,
     * so the same search space always yields the same Top-K — independent of
     * the order the DFS happened to visit combinations in.
     */
    val rankingComparator: Comparator<ScoredSchedule> =
        compareByDescending<ScoredSchedule> { it.score }
            .thenBy { it.totalGapMinutes }
            .thenBy { it.activeDaysCount }
            .thenBy { it.earlyMorningClassCount }
            .thenBy { scored -> scored.schedule.sumOf { sec -> sec.section.id } }

    /**
     * Pure hard pre-filter (rules 1–3) run BEFORE search so the candidate
     * space shrinks without changing the node/leaf ceiling semantics.
     *
     * - locked group: only the locked section id survives for that course;
     * - banned instructor: matching normalized names are removed;
     * - blocked slot: any session overlapping a valid blocked window is removed.
     *
     * Courses whose original sections were all removed are still kept with an
     * empty section list so the caller can report them via [removals].
     */
    fun filterCandidates(
        courses: List<GeneratorCourse>,
        constraints: PlannerConstraints
    ): CandidateFilterResult {
        val effective = constraints.normalized()
        val normalizedBanned = effective.bannedInstructors
            .map(::normalizeInstructorName)
            .filter { it.isNotBlank() }
            .toSet()
        val parsedBlocked = effective.blockedSlots.filter { it.isValid }
        val earliestStart = effective.earliestStartMinutes
        val latestEnd = effective.latestEndMinutes
        val unavailableDays = effective.unavailableDays
        val maxClassesPerDay = effective.maxClassesPerDay
        val maxDailyCredits = effective.maxDailyCredits
        val hasStaticTimeFilters = earliestStart != null || latestEnd != null ||
            unavailableDays.isNotEmpty() || maxClassesPerDay != null || maxDailyCredits != null
        val removals = mutableListOf<CourseConstraintRemoval>()
        val filteredCourses = mutableListOf<GeneratorCourse>()

        for (course in courses) {
            if (course.sections.isEmpty()) {
                filteredCourses.add(course)
                continue
            }
            val resolvedId = course.resolvedCourseId
            val lockedGroupId = effective.lockedGroups[resolvedId]
            if (normalizedBanned.isEmpty() && parsedBlocked.isEmpty() && lockedGroupId == null && !hasStaticTimeFilters) {
                filteredCourses.add(course)
                continue
            }

            val kept = mutableListOf<SectionWithDetails>()
            val removedTypes = linkedSetOf<PlannerConstraintType>()
            var removedCount = 0
            for (section in course.sections) {
                val reasons = linkedSetOf<PlannerConstraintType>()
                if (lockedGroupId != null && section.section.id != lockedGroupId) {
                    reasons.add(PlannerConstraintType.LOCKED_GROUP)
                }
                if (normalizeInstructorName(section.instructor) in normalizedBanned) {
                    reasons.add(PlannerConstraintType.BANNED_INSTRUCTOR)
                }
                if (parsedBlocked.any { slot -> sectionMatchesBlockedSlot(section, slot) }) {
                    reasons.add(PlannerConstraintType.BLOCKED_SLOT)
                }
                if (earliestStart != null && section.sessions.any { it.startMinutes < earliestStart }) {
                    reasons.add(PlannerConstraintType.EARLIEST_START)
                }
                if (latestEnd != null && section.sessions.any { it.endMinutes > latestEnd }) {
                    reasons.add(PlannerConstraintType.LATEST_END)
                }
                if (unavailableDays.isNotEmpty() && section.sessions.any { it.dayOfWeek in unavailableDays }) {
                    reasons.add(PlannerConstraintType.UNAVAILABLE_DAY)
                }
                if (maxClassesPerDay != null) {
                    val busiestDay = section.sessions.groupingBy { it.dayOfWeek }.eachCount().values.maxOrNull() ?: 0
                    if (busiestDay > maxClassesPerDay) {
                        reasons.add(PlannerConstraintType.MAX_CLASSES_PER_DAY)
                    }
                }
                if (maxDailyCredits != null &&
                    section.sessions.isNotEmpty() &&
                    section.course.credits > maxDailyCredits
                ) {
                    reasons.add(PlannerConstraintType.MAX_DAILY_CREDITS)
                }
                if (reasons.isEmpty()) {
                    kept.add(section)
                } else {
                    removedCount++
                    removedTypes.addAll(reasons)
                }
            }
            if (kept.isEmpty()) {
                removals.add(
                    CourseConstraintRemoval(
                        courseId = resolvedId,
                        courseName = course.courseName,
                        constraints = removedTypes.toSet(),
                        removedCount = removedCount,
                        totalCount = course.sections.size
                    )
                )
            }
            filteredCourses.add(course.copy(sections = kept))
        }
        return CandidateFilterResult(filteredCourses, removals)
    }

    private fun sectionMatchesBlockedSlot(
        section: SectionWithDetails,
        slot: BlockedSlot
    ): Boolean {
        val slotStart = slot.startMinutes ?: return false
        val slotEnd = slot.endMinutes ?: return false
        return section.sessions.any { session ->
            session.dayOfWeek == slot.dayOfWeek &&
                timesOverlap(
                    session.startMinutes,
                    session.endMinutes,
                    slotStart,
                    slotEnd
                )
        }
    }

    /**
     * Searches conflict-free schedules with branch & bound, keeping the best
     * top-K instead of the first-K in DFS order.
     *
     * Guarantees:
     * - Courses with zero usable sections are REPORTED in [ScheduleSearchResult.skippedCourses],
     *   never silently dropped.
     * - The full space is explored (conflict-pruned) up to [maxLeaves] leaves, so the
     *   best schedule is not missed just because it sorts after an arbitrary cutoff.
     * - Constrained courses first (MRV) for earlier pruning; exam same-day warnings
     *   never block a combination (only definite conflicts do).
     */
    fun generateTopSchedules(
        courses: List<GeneratorCourse>,
        preference: OptimizationPreference = OptimizationPreference.BALANCED,
        topK: Int = 12,
        maxLeaves: Int = 200_000,
        constraints: PlannerConstraints = PlannerConstraints(),
        onProgress: ((visitedNodes: Int, validCombinations: Int) -> Unit)? = null,
        shouldCancel: () -> Boolean = { false }
    ): ScheduleSearchResult {
        val effective = constraints.normalized()
        val filtered = filterCandidates(courses, effective)
        val candidates = filtered.courses
        val skipped = candidates.filter { it.sections.isEmpty() }.map { it.courseName }
        val ordered = candidates.filter { it.sections.isNotEmpty() }.sortedBy { it.sections.size }
        if (ordered.isEmpty()) {
            return ScheduleSearchResult(
                emptyList(),
                0,
                false,
                skipped,
                constraintRemovals = filtered.removals,
                diagnosis = diagnoseFailure(ordered, effective, filtered.removals, skipped)
            )
        }

        val top = mutableListOf<ScoredSchedule>()
        var totalValid = 0
        var leaves = 0
        var visitedNodes = 0
        var truncated = false
        var cancelled = false
        val current = mutableListOf<SectionWithDetails>()
        val maxDays = effective.maxDaysPerWeek
        val maxClassesPerDay = effective.maxClassesPerDay
        val maxDailyCredits = effective.maxDailyCredits
        val trackDayLoad = maxClassesPerDay != null || maxDailyCredits != null
        val usedDayCounts = mutableMapOf<Int, Int>()
        val usedDaySessionCounts = mutableMapOf<Int, Int>()
        val usedDayCredits = mutableMapOf<Int, Int>()
        var usedDayKinds = 0

        fun insertCandidate(scored: ScoredSchedule) {
            if (topK <= 0) return
            if (top.size < topK) {
                top.add(scored)
                top.sortWith(rankingComparator)
            } else if (rankingComparator.compare(scored, top.last()) < 0) {
                top[top.lastIndex] = scored
                top.sortWith(rankingComparator)
            }
        }

        fun backtrack(courseIndex: Int) {
            if (truncated || cancelled) return
            visitedNodes++
            if (shouldCancel()) {
                cancelled = true
                return
            }
            if (onProgress != null && visitedNodes % PROGRESS_CALLBACK_STRIDE == 0) {
                onProgress(visitedNodes, totalValid)
            }
            if (courseIndex == ordered.size) {
                leaves++
                if (leaves > maxLeaves) {
                    truncated = true
                    return
                }
                totalValid++
                insertCandidate(evaluateSchedule(current.toList(), preference, effective))
                return
            }
            for (candidate in ordered[courseIndex].sections) {
                if (truncated || cancelled) return
                var hasConflict = false
                for (placed in current) {
                    if (checkConflict(candidate, placed) != null) {
                        hasConflict = true
                        break
                    }
                }
                if (hasConflict) continue

                val candidateSessionsPerDay = if (maxClassesPerDay != null) {
                    candidate.sessions.groupingBy { it.dayOfWeek }.eachCount()
                } else {
                    emptyMap()
                }
                val candidateDays = if (maxDays != null || trackDayLoad) {
                    candidate.sessions.map { it.dayOfWeek }.toSet()
                } else {
                    emptySet()
                }

                if (maxClassesPerDay != null) {
                    if (candidateSessionsPerDay.any { (day, count) ->
                            (usedDaySessionCounts[day] ?: 0) + count > maxClassesPerDay
                        }
                    ) {
                        continue
                    }
                }
                if (maxDailyCredits != null) {
                    if (candidateDays.any { day ->
                            (usedDayCredits[day] ?: 0) + candidate.course.credits > maxDailyCredits
                        }
                    ) {
                        continue
                    }
                }
                val newDays = if (maxDays != null) {
                    candidateDays.filter { (usedDayCounts[it] ?: 0) == 0 }
                } else {
                    emptyList()
                }
                if (maxDays != null && usedDayKinds + newDays.size > maxDays) {
                    continue
                }

                current.add(candidate)
                if (maxDays != null) {
                    for (day in candidateDays) {
                        usedDayCounts[day] = (usedDayCounts[day] ?: 0) + 1
                    }
                    usedDayKinds += newDays.size
                }
                if (maxClassesPerDay != null) {
                    for ((day, count) in candidateSessionsPerDay) {
                        usedDaySessionCounts[day] = (usedDaySessionCounts[day] ?: 0) + count
                    }
                }
                if (maxDailyCredits != null) {
                    for (day in candidateDays) {
                        usedDayCredits[day] = (usedDayCredits[day] ?: 0) + candidate.course.credits
                    }
                }
                backtrack(courseIndex + 1)
                current.removeAt(current.size - 1)
                if (maxDays != null) {
                    for (day in candidateDays) {
                        val remaining = (usedDayCounts[day] ?: 1) - 1
                        if (remaining <= 0) usedDayCounts.remove(day) else usedDayCounts[day] = remaining
                    }
                    usedDayKinds -= newDays.size
                }
                if (maxClassesPerDay != null) {
                    for ((day, count) in candidateSessionsPerDay) {
                        val remaining = (usedDaySessionCounts[day] ?: count) - count
                        if (remaining <= 0) usedDaySessionCounts.remove(day) else usedDaySessionCounts[day] = remaining
                    }
                }
                if (maxDailyCredits != null) {
                    for (day in candidateDays) {
                        val remaining = (usedDayCredits[day] ?: candidate.course.credits) - candidate.course.credits
                        if (remaining <= 0) usedDayCredits.remove(day) else usedDayCredits[day] = remaining
                    }
                }
            }
        }

        backtrack(0)
        if (cancelled) {
            return ScheduleSearchResult(
                ranked = emptyList(),
                totalValid = 0,
                truncated = false,
                skippedCourses = skipped,
                constraintRemovals = filtered.removals,
                cancelled = true
            )
        }
        val sorted = top.sortedWith(rankingComparator)
        return ScheduleSearchResult(
            ranked = markBest(annotateHighlights(sorted)),
            totalValid = totalValid,
            truncated = truncated,
            skippedCourses = skipped,
            constraintRemovals = filtered.removals,
            diagnosis = if (sorted.isEmpty()) diagnoseFailure(ordered, effective, filtered.removals, skipped) else null
        )
    }

    /** Progress callback cadence: frequent enough for a live counter, cheap enough for tight loops. */
    private const val PROGRESS_CALLBACK_STRIDE = 2048

    /** Labels appended to the best schedules of a result set from real metrics. */
    private fun annotateHighlights(ranked: List<ScoredSchedule>): List<ScoredSchedule> {
        if (ranked.isEmpty()) return ranked
        val bestScore = ranked.maxOf { it.score }
        val minGap = ranked.minOf { it.totalGapMinutes }
        val minDays = ranked.minOf { it.activeDaysCount }
        val maxStart = ranked.mapNotNull { it.earliestStartMinutes }.maxOrNull()
        return ranked.map { scored ->
            val labels = mutableListOf<String>()
            if (scored.score == bestScore) labels.add("بهترین توازن کلی")
            if (scored.totalGapMinutes == minGap) labels.add("کمترین گپ")
            if (scored.activeDaysCount == minDays) labels.add("کمترین روزها")
            if (maxStart != null && scored.earliestStartMinutes == maxStart) labels.add("شروع دیرتر")
            scored.copy(highlights = labels)
        }
    }

    private val PERSIAN_DAY_NAMES = arrayOf(
        "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه"
    )

    /**
     * Explains why a search returned zero valid schedules: impossible course
     * pairs, the hard caps that were active, and concrete relaxations.
     */
    private fun diagnoseFailure(
        ordered: List<GeneratorCourse>,
        constraints: PlannerConstraints,
        removals: List<CourseConstraintRemoval>,
        skipped: List<String>
    ): ScheduleDiagnosis {
        val pairs = mutableListOf<ScheduleConflictDiagnosis>()
        var budget = 5_000
        val withSections = ordered.filter { it.sections.isNotEmpty() }
        for (i in withSections.indices) {
            for (j in i + 1 until withSections.size) {
                if (budget <= 0) break
                val a = withSections[i]
                val b = withSections[j]
                var allConflict = true
                var sample: Conflict? = null
                loop@ for (sa in a.sections) {
                    for (sb in b.sections) {
                        if (budget-- <= 0) {
                            allConflict = false
                            break@loop
                        }
                        val conflict = checkConflict(sa, sb)
                        if (conflict == null) {
                            allConflict = false
                            break@loop
                        }
                        if (sample == null) sample = conflict
                    }
                }
                if (allConflict && sample != null) {
                    pairs.add(ScheduleConflictDiagnosis(a.courseName, b.courseName, sample.descriptionFa))
                }
            }
        }

        val activeLimits = mutableListOf<String>()
        constraints.maxDaysPerWeek?.let { activeLimits.add("حداکثر $it روز حضور در هفته") }
        constraints.maxClassesPerDay?.let { activeLimits.add("حداکثر $it کلاس در هر روز") }
        constraints.maxDailyCredits?.let { activeLimits.add("حداکثر $it واحد در هر روز") }
        constraints.earliestStartTime?.let { activeLimits.add("شروع کلاس‌ها از $it به بعد") }
        constraints.latestEndTime?.let { activeLimits.add("پایان کلاس‌ها تا $it") }
        if (constraints.unavailableDays.isNotEmpty()) {
            val days = constraints.unavailableDays.sorted()
                .joinToString("، ") { PERSIAN_DAY_NAMES.getOrElse(it) { it.toString() } }
            activeLimits.add("عدم حضور در $days")
        }

        val suggestions = linkedSetOf<String>()
        val removalTypes = removals.flatMap { it.constraints }.toSet()
        if (PlannerConstraintType.BLOCKED_SLOT in removalTypes) {
            suggestions.add("بازه‌های مسدود را کوتاه‌تر کنید یا حذف کنید تا گروه‌های بیشتری بررسی شوند.")
        }
        if (PlannerConstraintType.BANNED_INSTRUCTOR in removalTypes) {
            suggestions.add("استاد ممنوع را از فهرست حذف کنید.")
        }
        if (PlannerConstraintType.LOCKED_GROUP in removalTypes) {
            suggestions.add("قفل گروه را بردارید یا گروه دیگری را قفل کنید.")
        }
        if (PlannerConstraintType.EARLIEST_START in removalTypes || PlannerConstraintType.LATEST_END in removalTypes) {
            suggestions.add("بازهٔ مجاز شروع و پایان کلاس‌ها را بازتر کنید.")
        }
        if (PlannerConstraintType.UNAVAILABLE_DAY in removalTypes) {
            suggestions.add("روزهای غیرقابل حضور را کمتر کنید.")
        }
        if (PlannerConstraintType.MAX_CLASSES_PER_DAY in removalTypes || constraints.maxClassesPerDay != null) {
            suggestions.add("سقف تعداد کلاس در هر روز را افزایش دهید.")
        }
        if (PlannerConstraintType.MAX_DAILY_CREDITS in removalTypes || constraints.maxDailyCredits != null) {
            suggestions.add("سقف واحد در هر روز را افزایش دهید.")
        }
        if (constraints.maxDaysPerWeek != null) {
            suggestions.add("سقف روزهای حضور در هفته را افزایش دهید.")
        }
        for (pair in pairs) {
            suggestions.add(
                "برای «${pair.courseA}» و «${pair.courseB}» گروه دیگری انتخاب کنید یا یکی را از برنامه‌ساز خارج کنید؛ همهٔ گروه‌های فعلی این دو درس با هم تداخل دارند."
            )
        }
        if (suggestions.isEmpty() && skipped.isEmpty()) {
            suggestions.add("گروه‌های بیشتری برای دروس اضافه کنید یا درس‌های دارای تداخل کامل را از برنامه‌ساز خارج کنید.")
        }
        return ScheduleDiagnosis(
            impossiblePairs = pairs,
            activeHardLimits = activeLimits,
            suggestions = suggestions.toList()
        )
    }

    /**
     * Legacy entry point kept for compatibility: returns the best-first raw
     * schedules (up to [maxCombinations]), same shape as before.
     */
    fun generateConflictFreeSchedules(
        courseGroups: List<List<SectionWithDetails>>,
        maxCombinations: Int = 100
    ): List<List<SectionWithDetails>> {
        return generateTopSchedules(
            courses = courseGroups.map { GeneratorCourse(courseName = "", sections = it) },
            topK = maxCombinations
        ).ranked.map { it.schedule }
    }

    /** Prepends the "top recommendation" tag without touching the real score. */
    private fun markBest(ranked: List<ScoredSchedule>): List<ScoredSchedule> {
        if (ranked.isEmpty()) return ranked
        val top = ranked[0]
        return listOf(top.copy(tags = listOf("پیشنهاد برتر هوشمند") + top.tags)) + ranked.drop(1)
    }

    /** Academic week parity, counted from the semester start (week 1 = first 7 days). */
    enum class WeekParity(val titleFa: String) {
        EVEN("زوج"),
        ODD("فرد")
    }

    /** Which academic week [todayEpochDay] falls in, or null when unknowable. */
    data class AcademicWeek(
        /** 1-based week number since the semester start. */
        val number: Int,
        val parity: WeekParity
    )

    fun academicWeek(
        todayEpochDay: Long,
        semesterStartEpochDay: Long?,
        firstWeekIsOdd: Boolean
    ): AcademicWeek? {
        if (semesterStartEpochDay == null || todayEpochDay < semesterStartEpochDay) return null
        val weekNumber = ((todayEpochDay - semesterStartEpochDay) / 7 + 1).toInt()
        val isEven = if (firstWeekIsOdd) weekNumber % 2 == 0 else weekNumber % 2 == 1
        return AcademicWeek(weekNumber, if (isEven) WeekParity.EVEN else WeekParity.ODD)
    }

    /** True when this session actually meets in a week of the given parity. */
    fun occursInWeek(session: ClassSession, parity: WeekParity?): Boolean {
        if (parity == null) return true
        return when (session.weekType) {
            WeekType.EVERY_WEEK -> true
            WeekType.EVEN_WEEKS -> parity == WeekParity.EVEN
            WeekType.ODD_WEEKS -> parity == WeekParity.ODD
        }
    }

    /**
     * Analyzes idle gap time between classes on each day.
     * Returns total gap minutes across the week.
     *
     * Parity-aware: a day mixing weekly and biweekly sessions is scored as the
     * average of its even-week and odd-week gaps. Example — weekly 8–10, even
     * 10–12, weekly 12–14: even weeks have no gap, odd weeks have a 120-minute
     * dead window, so the honest weekly figure is 60, not 0.
     */
    fun calculateTotalGaps(sections: List<SectionWithDetails>): Int {
        val sessionsByDay = sections.flatMap { it.sessions }.groupBy { it.dayOfWeek }
        var totalGapMinutes = 0

        for ((_, daySessions) in sessionsByDay) {
            if (daySessions.size <= 1) continue
            if (daySessions.none { it.weekType != WeekType.EVERY_WEEK }) {
                totalGapMinutes += gapOf(daySessions)
            } else {
                val evenSet = daySessions.filter {
                    it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.EVEN_WEEKS
                }
                val oddSet = daySessions.filter {
                    it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.ODD_WEEKS
                }
                totalGapMinutes += (gapOf(evenSet) + gapOf(oddSet)) / 2
            }
        }
        return totalGapMinutes
    }

    private fun gapOf(daySessions: List<ClassSession>): Int {
        if (daySessions.size <= 1) return 0
        val sorted = daySessions.sortedBy { it.startMinutes }
        var gap = 0
        for (i in 0 until sorted.size - 1) {
            val currentEnd = sorted[i].endMinutes
            val nextStart = sorted[i + 1].startMinutes
            if (nextStart > currentEnd) {
                gap += (nextStart - currentEnd)
            }
        }
        return gap
    }

    /**
     * True average class minutes per week: biweekly sessions count half, since
     * they meet every other week. Days without parity sessions are unchanged.
     */
    fun averageWeeklyMinutes(sections: List<SectionWithDetails>): Int {
        val all = sections.flatMap { it.sessions }
        if (all.none { it.weekType != WeekType.EVERY_WEEK }) {
            return all.sumOf { maxOf(0, it.endMinutes - it.startMinutes) }
        }
        fun minutesOf(parity: WeekParity): Int {
            return all.filter {
                it.weekType == WeekType.EVERY_WEEK ||
                    (parity == WeekParity.EVEN && it.weekType == WeekType.EVEN_WEEKS) ||
                    (parity == WeekParity.ODD && it.weekType == WeekType.ODD_WEEKS)
            }.sumOf { maxOf(0, it.endMinutes - it.startMinutes) }
        }
        return (minutesOf(WeekParity.EVEN) + minutesOf(WeekParity.ODD)) / 2
    }

    /**
     * Weekly-average attendance days (the figure the SCORE uses).
     *
     * Rule (single definition, so scoring can never "assume biweekly == weekly"):
     * - a day that has a weekly (EVERY_WEEK) class, or classes in BOTH parities,
     *   is attended every week → 1.0;
     * - a day whose only classes are biweekly (odd-only or even-only) is attended
     *   every other week → 0.5.
     *
     * Example: Saturday with an odd-week-only 8–10 class scores 0.5, whereas the
     * same class every week scores 1.0. [computeMetrics]/[ScoredSchedule.activeDaysCount]
     * intentionally keep the union count (a day you must keep free is a day you
     * must keep free) for display.
     */
    fun weeklyActiveDays(sections: List<SectionWithDetails>): Double {
        val sessionsByDay = sections.flatMap { it.sessions }.groupBy { it.dayOfWeek }
        if (sessionsByDay.isEmpty()) return 0.0
        return sessionsByDay.values.sumOf { daySessions ->
            val everyWeek = daySessions.any { it.weekType == WeekType.EVERY_WEEK } ||
                (
                    daySessions.any { it.weekType == WeekType.ODD_WEEKS } &&
                        daySessions.any { it.weekType == WeekType.EVEN_WEEKS }
                    )
            if (everyWeek) 1.0 else 0.5
        }
    }

    /** Weekly-average number of early sessions (biweekly early session = 0.5). */
    fun weeklyEarlyMorningCount(
        sections: List<SectionWithDetails>,
        cutoffMinutes: Int = EARLY_MORNING_CUTOFF_MINUTES
    ): Double = sections.flatMap { it.sessions }
        .filter { it.startMinutes <= cutoffMinutes }
        .sumOf { if (it.weekType == WeekType.EVERY_WEEK) 1.0 else 0.5 }

    /** 08:00 is the first slot of the university timetable (2-hour slots). */
    private const val EARLY_MORNING_CUTOFF_MINUTES = 8 * 60

    // ---- Scoring weights: the constants below ARE the documentation. ----
    /** Idle-time penalty block: every 30 minutes of gap costs 3 points. */
    private const val GAP_DEDUCTION_BLOCK_MINUTES = 30.0
    private const val GAP_DEDUCTION_PER_BLOCK = 3.0
    /** Up to this many effective weekly days is free (3 days is a good week). */
    private const val FREE_ACTIVE_DAYS = 3.0
    /** Every effective day above [FREE_ACTIVE_DAYS] costs 6 points. */
    private const val DAY_DEDUCTION_PER_EXTRA_DAY = 6.0
    /** Every effective 08:00 session costs 4 points. */
    private const val EARLY_MORNING_DEDUCTION_PER_SESSION = 4.0
    /** Soft preference: each selected group taught by a preferred instructor adds 5 points. */
    private const val PREFERRED_INSTRUCTOR_BONUS_PER_GROUP = 5

    /**
     * Evaluates and scores a schedule based on user preferences.
     *
     * Score model (must stay consistent with [ScoreComponent] rows):
     * `rawScore = 100 - weightedGaps - weightedDays - weightedEarly`, and the
     * published [ScoredSchedule.score] is `rawScore` limited to 0..100. When the
     * limit actually bites, an explicit clamp row is added to the breakdown so
     * the rows always add up to the displayed score.
     *
     * Parity semantics: gaps ([calculateTotalGaps]) and the day/early-morning
     * figures used for scoring ([weeklyActiveDays], [weeklyEarlyMorningCount])
     * are weekly AVERAGES — a class that meets every other week is charged half,
     * never as if it met every week.
     *
     * Optimization goals:
     * - Minimize idle gap time between classes in the same day.
     * - Minimize effective active days count.
     * - Avoid 8 AM classes if preferred.
     */
    fun evaluateSchedule(
        schedule: List<SectionWithDetails>,
        preference: OptimizationPreference = OptimizationPreference.BALANCED,
        constraints: PlannerConstraints = PlannerConstraints()
    ): ScoredSchedule {
        val effective = constraints.normalized()
        val allSessions = schedule.flatMap { it.sessions }
        val activeDays = allSessions.map { it.dayOfWeek }.toSet().size
        val totalGaps = calculateTotalGaps(schedule)
        // Configurable earliest start: the "no early morning" strategy avoids
        // sessions up to the user's configured start (never earlier than 08:00).
        val earlyCutoff = effective.earliestStartMinutes
            ?.coerceAtLeast(EARLY_MORNING_CUTOFF_MINUTES)
            ?: EARLY_MORNING_CUTOFF_MINUTES
        val earlyMorningCount = allSessions.count { it.startMinutes <= earlyCutoff }
        val weeklyDays = weeklyActiveDays(schedule)
        val weeklyEarly = weeklyEarlyMorningCount(schedule, earlyCutoff)

        val totalMinutes = averageWeeklyMinutes(schedule)

        // Base score starts at 100; every deduction below is recorded in the
        // breakdown so the UI can explain exactly why a schedule won.
        val breakdown = mutableListOf<ScoreComponent>()
        breakdown.add(ScoreComponent("امتیاز پایه", 100))

        // Idle-time penalty (3 points per 30 minutes of gap).
        val gapDeduction = (totalGaps / GAP_DEDUCTION_BLOCK_MINUTES) * GAP_DEDUCTION_PER_BLOCK
        // Day penalty (6 points for every weekly-average day above 3 — the
        // comment used to say "5" while the code used 6; the constant is now the
        // only source of truth and matches the behaviour v2.x shipped).
        val dayDeduction = maxOf(0.0, weeklyDays - FREE_ACTIVE_DAYS) * DAY_DEDUCTION_PER_EXTRA_DAY
        // Early-morning penalty (4 points per weekly-average early session).
        val earlyDeduction = weeklyEarly * EARLY_MORNING_DEDUCTION_PER_SESSION


        val weightedGap: Double
        val weightedDay: Double
        val weightedEarly: Double
        when (preference) {
            OptimizationPreference.BALANCED -> {
                weightedGap = gapDeduction * 1.0
                weightedDay = dayDeduction * 1.0
                weightedEarly = earlyDeduction * 0.5
            }
            OptimizationPreference.MIN_GAPS -> {
                weightedGap = gapDeduction * 2.2
                weightedDay = dayDeduction * 0.5
                weightedEarly = earlyDeduction * 0.3
            }
            OptimizationPreference.MIN_DAYS -> {
                weightedDay = dayDeduction * 2.5
                weightedGap = gapDeduction * 0.7
                weightedEarly = earlyDeduction * 0.3
            }
            OptimizationPreference.NO_EARLY_MORNING -> {
                weightedEarly = earlyDeduction * 3.0
                weightedGap = gapDeduction * 0.8
                weightedDay = dayDeduction * 0.6
            }
        }

        val gapDelta = -weightedGap.toInt()
        val dayDelta = -weightedDay.toInt()
        val earlyDelta = -weightedEarly.toInt()
        if (gapDelta != 0) {
            breakdown.add(ScoreComponent("گپ بین کلاس‌ها ($totalGaps دقیقه)", gapDelta))
        }
        if (dayDelta != 0) {
            breakdown.add(
                ScoreComponent("روزهای حضور در هفته (${formatWeekly(weeklyDays)} روز)", dayDelta)
            )
        }
        if (earlyDelta != 0) {
            val earlyLabel = if (earlyCutoff == EARLY_MORNING_CUTOFF_MINUTES) {
                "کلاس صبح زود در هفته (${formatWeekly(weeklyEarly)} جلسه)"
            } else {
                "کلاس پیش از ${formatTime(earlyCutoff)} در هفته (${formatWeekly(weeklyEarly)} جلسه)"
            }
            breakdown.add(ScoreComponent(earlyLabel, earlyDelta))
        }

        // Soft constraint: preferred instructors add a bonus per selected group,
        // recorded as its own breakdown row so peak scores can still clamp to 100.
        val normalizedPreferred = effective.preferredInstructors
            .map(::normalizeInstructorName)
            .filter { it.isNotBlank() }
            .toSet()
        val preferredGroupCount = if (normalizedPreferred.isEmpty()) {
            0
        } else {
            schedule.count { normalizeInstructorName(it.instructor) in normalizedPreferred }
        }
        val preferredBonusDelta = preferredGroupCount * PREFERRED_INSTRUCTOR_BONUS_PER_GROUP
        if (preferredBonusDelta != 0) {
            breakdown.add(
                ScoreComponent(
                    "پاداش استاد ترجیحی ($preferredGroupCount گروه)",
                    preferredBonusDelta
                )
            )
        }

        // ---- New soft preferences (only active when the student sets them) ----
        // They never remove a candidate; they shift the score and are explained
        // as explicit trade-off rows/violations when they cannot be met.
        val softViolations = mutableListOf<SoftViolation>()
        if (normalizedPreferred.isNotEmpty() && preferredGroupCount == 0) {
            softViolations.add(
                SoftViolation(
                    SoftPreferenceKind.PREFERRED_INSTRUCTOR,
                    "هیچ‌کدام از گروه‌های انتخابی با استاد ترجیحی نیست."
                )
            )
        }
        val softGapFactor: Double
        val softDayFactor: Double
        when (preference) {
            OptimizationPreference.BALANCED -> {
                softGapFactor = 1.0
                softDayFactor = 1.0
            }
            OptimizationPreference.MIN_GAPS -> {
                softGapFactor = 1.6
                softDayFactor = 0.5
            }
            OptimizationPreference.MIN_DAYS -> {
                softGapFactor = 0.6
                softDayFactor = 1.6
            }
            OptimizationPreference.NO_EARLY_MORNING -> {
                softGapFactor = 0.8
                softDayFactor = 0.8
            }
        }
        val extraRows = mutableListOf<ScoreComponent>()
        val sessionsByDay = allSessions.groupBy { it.dayOfWeek }

        fun dayNames(days: Set<Int>): String =
            days.sorted().joinToString("، ") { PERSIAN_DAY_NAMES.getOrElse(it) { it.toString() } }

        if (effective.preferredDays.isNotEmpty()) {
            val preferredDayCount = schedule.count { sec ->
                sec.sessions.any { it.dayOfWeek in effective.preferredDays }
            }
            if (preferredDayCount > 0) {
                val delta = (preferredDayCount * 3 * softDayFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("پاداش روز ترجیحی ($preferredDayCount گروه)", delta))
                }
            } else {
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.PREFERRED_DAY,
                        "هیچ کلاسی در روزهای ترجیحی (${dayNames(effective.preferredDays)}) قرار نگرفت."
                    )
                )
            }
        }
        if (effective.avoidedDays.isNotEmpty()) {
            val avoidedGroups = schedule.count { sec ->
                sec.sessions.any { it.dayOfWeek in effective.avoidedDays }
            }
            if (avoidedGroups > 0) {
                val delta = -(avoidedGroups * 4 * softDayFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("حضور در روز نامطلوب ($avoidedGroups گروه)", delta))
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.AVOIDED_DAY,
                        "$avoidedGroups گروه در روزهای نامطلوب (${dayNames(effective.avoidedDays)}) قرار دارد."
                    )
                )
            }
        }
        if (effective.preferredFreeSlots.isNotEmpty()) {
            val overlappingSessions = allSessions.count { session ->
                effective.preferredFreeSlots.any { slot ->
                    val slotStart = slot.startMinutes ?: return@any false
                    val slotEnd = slot.endMinutes ?: return@any false
                    session.dayOfWeek == slot.dayOfWeek &&
                        timesOverlap(session.startMinutes, session.endMinutes, slotStart, slotEnd)
                }
            }
            if (overlappingSessions > 0) {
                val delta = -(overlappingSessions * 4 * softGapFactor).toInt()
                if (delta != 0) {
                    extraRows.add(
                        ScoreComponent("تداخل با زمان آزاد ترجیحی ($overlappingSessions جلسه)", delta)
                    )
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.PREFERRED_FREE_TIME,
                        "$overlappingSessions جلسه با زمان آزاد ترجیحی تداخل دارد."
                    )
                )
            }
        }
        val preferredPerDay = effective.preferredClassesPerDay
        if (preferredPerDay != null) {
            val excess = sessionsByDay.values.sumOf { maxOf(0, it.size - preferredPerDay) }
            if (excess > 0) {
                val delta = -(excess * 3 * softDayFactor).toInt()
                if (delta != 0) {
                    extraRows.add(
                        ScoreComponent("بیش از حد ترجیحی کلاس در روز ($excess جلسه)", delta)
                    )
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.PREFERRED_CLASSES_PER_DAY,
                        "در $excess جلسه بیش از حد ترجیحی ($preferredPerDay کلاس در روز) کلاس وجود دارد."
                    )
                )
            }
        }
        if (effective.balanceDailyLoad) {
            val counts = sessionsByDay.values.map { it.size }
            val spread = if (counts.size >= 2) {
                (counts.maxOrNull() ?: 0) - (counts.minOrNull() ?: 0)
            } else {
                0
            }
            if (spread > 0) {
                val delta = -(spread * 2 * softDayFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("عدم توازن بار روزانه (اختلاف $spread جلسه)", delta))
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.BALANCED_LOAD,
                        "اختلاف تعداد کلاس بین روزهای فعال $spread جلسه است."
                    )
                )
            }
        }
        val maxGapTarget = effective.maxGapMinutes
        if (maxGapTarget != null && totalGaps > maxGapTarget) {
            val excess = totalGaps - maxGapTarget
            val blocks = kotlin.math.ceil(excess / 30.0).toInt()
            val delta = -(blocks * 3 * softGapFactor).toInt()
            if (delta != 0) {
                extraRows.add(ScoreComponent("گپ بیش از سقف دلخواه ($totalGaps دقیقه)", delta))
            }
            softViolations.add(
                SoftViolation(
                    SoftPreferenceKind.MAX_GAP,
                    "گپ هفتگی $totalGaps دقیقه است و از سقف دلخواه $maxGapTarget دقیقه بیشتر است."
                )
            )
        }
        // Gap predicates are evaluated per real academic week (odd/even lists
        // separately) so a biweekly session is never paired with a session that
        // only meets in the other parity. Per day the worst parity is reported.
        fun countGapsAcrossWeeks(
            daySessions: List<ClassSession>,
            predicate: (gapMinutes: Int) -> Boolean
        ): Int {
            fun countIn(list: List<ClassSession>): Int =
                list.sortedBy { it.startMinutes }
                    .zipWithNext()
                    .count { (a, b) ->
                        val gap = b.startMinutes - a.endMinutes
                        gap > 0 && predicate(gap)
                    }
            if (daySessions.none { it.weekType != WeekType.EVERY_WEEK }) return countIn(daySessions)
            val even = daySessions.filter {
                it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.EVEN_WEEKS
            }
            val odd = daySessions.filter {
                it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.ODD_WEEKS
            }
            return maxOf(countIn(even), countIn(odd))
        }
        if (effective.preferConsecutiveClasses) {
            val breaks = sessionsByDay.values.sumOf { daySessions ->
                countGapsAcrossWeeks(daySessions) { it > 0 }
            }
            if (breaks > 0) {
                val delta = -(breaks * 3 * softGapFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("کلاس‌های غیرپیوسته ($breaks وقفه)", delta))
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.CONSECUTIVE_CLASSES,
                        "$breaks وقفه بین کلاس‌های یک روز وجود دارد."
                    )
                )
            }
        }
        if (effective.preferShorterWaits) {
            val longWaits = sessionsByDay.values.sumOf { daySessions ->
                countGapsAcrossWeeks(daySessions) { it > 45 }
            }
            if (longWaits > 0) {
                val delta = -(longWaits * 2 * softGapFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("انتظار طولانی‌تر از ۴۵ دقیقه ($longWaits مورد)", delta))
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.SHORTER_WAITS,
                        "$longWaits انتظار طولانی‌تر از ۴۵ دقیقه وجود دارد."
                    )
                )
            }
        }
        val longGapAllowance = effective.maxLongGapsPerDay
        if (longGapAllowance != null) {
            val excessLongGaps = sessionsByDay.values.sumOf { daySessions ->
                val longGaps = countGapsAcrossWeeks(daySessions) { it >= 60 }
                maxOf(0, longGaps - longGapAllowance)
            }
            if (excessLongGaps > 0) {
                val delta = -(excessLongGaps * 3 * softGapFactor).toInt()
                if (delta != 0) {
                    extraRows.add(ScoreComponent("گپ بلند بیش از سهم روزانه ($excessLongGaps مورد)", delta))
                }
                softViolations.add(
                    SoftViolation(
                        SoftPreferenceKind.LONG_GAPS_PER_DAY,
                        "$excessLongGaps گپ بلند بیش از سهم مجاز روزانه وجود دارد."
                    )
                )
            }
        }
        breakdown.addAll(extraRows)
        val extraDeltaSum = extraRows.sumOf { it.delta }

        val rawScore = 100.0 + gapDelta + dayDelta + earlyDelta + preferredBonusDelta + extraDeltaSum
        val rawScoreInt = rawScore.toInt()
        // Honest clamp: a terrible schedule scores 0, a perfect one 100. The
        // difference is recorded as its own row so the breakdown always adds up
        // to the displayed score instead of silently contradicting it.
        val finalScore = rawScoreInt.coerceIn(0, 100)
        val clampDelta = finalScore - rawScoreInt
        if (clampDelta != 0) {
            breakdown.add(ScoreComponent("محدودسازی امتیاز به بازهٔ ۰ تا ۱۰۰", clampDelta))
        }

        // Generate descriptive tags
        val tags = mutableListOf<String>()
        if (totalGaps == 0) {
            tags.add("بدون گپ و زمان مرده (فشرده)")
        } else if (totalGaps <= 90) {
            tags.add("حداقل زمان انتظار (${totalGaps} دقیقه)")
        }

        if (activeDays <= 3) {
            tags.add("فقط $activeDays روز در هفته")
        }

        if (earlyMorningCount == 0) {
            tags.add(
                if (earlyCutoff == EARLY_MORNING_CUTOFF_MINUTES) {
                    "بدون کلاس صبح زود (۸ صبح)"
                } else {
                    "بدون کلاس زودهنگام (شروع بعد از ${formatTime(earlyCutoff)})"
                }
            )
        }

        return ScoredSchedule(
            schedule = schedule,
            score = finalScore,
            totalGapMinutes = totalGaps,
            activeDaysCount = activeDays,
            earlyMorningClassCount = earlyMorningCount,
            totalWeeklyHours = totalMinutes / 60f,
            tags = tags,
            breakdown = breakdown.toList(),
            rawScore = rawScoreInt,
            weeklyActiveDays = weeklyDays,
            weeklyEarlyMorningCount = weeklyEarly,
            earliestStartMinutes = allSessions.minOfOrNull { it.startMinutes },
            latestEndMinutes = allSessions.maxOfOrNull { it.endMinutes },
            dailyLoads = buildDailyLoads(schedule),
            softViolations = softViolations
        )
    }

    /** Formats minutes-from-midnight as a canonical 24h "HH:mm" string. */
    fun formatTime(minutes: Int): String =
        String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    /** Real per-day load, sorted by weekday (only weekdays that have sessions). */
    private fun buildDailyLoads(schedule: List<SectionWithDetails>): List<DayLoad> {
        val sessionsByDay = schedule.flatMap { it.sessions }.groupBy { it.dayOfWeek }
        return sessionsByDay.keys.sorted().map { day ->
            val daySessions = sessionsByDay.getValue(day)
            val credits = schedule
                .filter { sec -> sec.sessions.any { it.dayOfWeek == day } }
                .distinctBy { it.course.id }
                .sumOf { it.course.credits }
            val gap = if (daySessions.none { it.weekType != WeekType.EVERY_WEEK }) {
                gapOf(daySessions)
            } else {
                val evenSet = daySessions.filter {
                    it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.EVEN_WEEKS
                }
                val oddSet = daySessions.filter {
                    it.weekType == WeekType.EVERY_WEEK || it.weekType == WeekType.ODD_WEEKS
                }
                (gapOf(evenSet) + gapOf(oddSet)) / 2
            }
            DayLoad(
                dayOfWeek = day,
                sessionCount = daySessions.size,
                classMinutes = daySessions.sumOf { maxOf(0, it.endMinutes - it.startMinutes) },
                credits = credits,
                gapMinutes = gap
            )
        }
    }

    /** "3" / "3.5" — compact weekly-average formatting for the score breakdown. */
    private fun formatWeekly(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(java.util.Locale.ROOT, "%.1f", value)

    /**
     * Ranks generated conflict-free schedules according to selected optimization goal.
     * The best schedule keeps its real score; only the "top recommendation" tag is added.
     */
    fun rankSchedules(
        schedules: List<List<SectionWithDetails>>,
        preference: OptimizationPreference = OptimizationPreference.BALANCED,
        constraints: PlannerConstraints = PlannerConstraints()
    ): List<ScoredSchedule> {
        val scoredList = schedules.map { evaluateSchedule(it, preference, constraints) }
        return markBest(annotateHighlights(scoredList.sortedWith(rankingComparator)))
    }

    /**
     * Checks an arbitrary candidate schedule (e.g. after a manual group change)
     * against EVERY hard rule: pairwise overlaps, every pre-filter rule, and the
     * combined per-day / per-week caps. Returns human-readable Persian reasons;
     * an empty list means the schedule is valid and safe to save.
     */
    fun validateSchedule(
        schedule: List<SectionWithDetails>,
        constraints: PlannerConstraints = PlannerConstraints()
    ): List<String> {
        val effective = constraints.normalized()
        val violations = mutableListOf<String>()

        // 1) Pairwise overlaps (classes + definite exam clashes).
        for (i in schedule.indices) {
            for (j in i + 1 until schedule.size) {
                val conflict = checkConflict(schedule[i], schedule[j])
                if (conflict != null) violations.add(conflict.descriptionFa)
            }
        }

        // 2) Per-section hard pre-filters (locked group, banned instructor,
        // blocked slots, start/end window, unavailable days, per-section caps).
        for (section in schedule) {
            val filtered = filterCandidates(
                courses = listOf(
                    GeneratorCourse(
                        courseName = section.course.name,
                        sections = listOf(section),
                        courseId = section.course.id
                    )
                ),
                constraints = effective
            )
            if (filtered.courses.single().sections.isEmpty()) {
                val reasons = filtered.removals.firstOrNull()?.constraints
                    ?.joinToString("، ") { it.titleFa }
                    ?: "محدودیت سخت"
                violations.add(
                    "گروه «${section.course.name}» (${section.section.sectionCode}) با محدودیت سخت سازگار نیست: $reasons."
                )
            }
        }

        // 3) Combined hard caps across all placed courses.
        val sessionsByDay = schedule.flatMap { it.sessions }.groupBy { it.dayOfWeek }
        effective.maxDaysPerWeek?.let { cap ->
            if (sessionsByDay.size > cap) {
                violations.add(
                    "تعداد روزهای حضور (${sessionsByDay.size} روز) از سقف $cap روز در هفته بیشتر است."
                )
            }
        }
        effective.maxClassesPerDay?.let { cap ->
            sessionsByDay.forEach { (day, daySessions) ->
                if (daySessions.size > cap) {
                    violations.add(
                        "روز ${PERSIAN_DAY_NAMES.getOrElse(day) { day.toString() }} ${daySessions.size} جلسه کلاس دارد که از سقف $cap کلاس در روز بیشتر است."
                    )
                }
            }
        }
        effective.maxDailyCredits?.let { cap ->
            val creditsByDay = schedule.flatMap { sec ->
                sec.sessions.map { it.dayOfWeek }.distinct().map { it to sec }
            }.groupBy({ it.first }, { it.second })
                .mapValues { (_, sections) ->
                    sections.distinctBy { it.course.id }.sumOf { it.course.credits }
                }
            creditsByDay.forEach { (day, credits) ->
                if (credits > cap) {
                    violations.add(
                        "روز ${PERSIAN_DAY_NAMES.getOrElse(day) { day.toString() }} مجموع $credits واحد دارد که از سقف $cap واحد در روز بیشتر است."
                    )
                }
            }
        }
        return violations
    }

    /**
     * Explains a shown option using its ACTUAL properties and its position in
     * [all]: why it ranked here, what it trades off, and — for the winner — the
     * concrete differences to the runner-up. Deterministic and user-facing.
     */
    fun explainSchedule(
        scored: ScoredSchedule,
        preference: OptimizationPreference,
        all: List<ScoredSchedule>
    ): List<String> {
        val lines = mutableListOf<String>()
        val rank = all.indexOfFirst { it === scored }.let { if (it >= 0) it else all.indexOf(scored) }
        val position = (if (rank >= 0) rank else 0) + 1
        val hours = String.format(java.util.Locale.ROOT, "%.1f", scored.totalWeeklyHours).replace('.', '٫')
        val timeRange = if (scored.earliestStartMinutes != null && scored.latestEndMinutes != null) {
            " از ${formatTime(scored.earliestStartMinutes)} تا ${formatTime(scored.latestEndMinutes)}"
        } else ""
        if (all.size <= 1) {
            lines.add(
                "تنها گزینهٔ سازگار با محدودیت‌های سخت با ${scored.activeDaysCount} روز حضور، $hours ساعت کلاس در هفته و ${scored.totalGapMinutes} دقیقه گپ$timeRange."
            )
        } else {
            lines.add(
                "گزینهٔ $position از ${all.size} با امتیاز ${scored.score} در استراتژی «${preference.titleFa}»: " +
                    "${scored.activeDaysCount} روز حضور، $hours ساعت کلاس در هفته و ${scored.totalGapMinutes} دقیقه گپ$timeRange."
            )
        }
        val runnerUp = all.getOrNull(1)
        if (position == 1 && runnerUp != null) {
            val reasons = mutableListOf<String>()
            if (scored.totalGapMinutes < runnerUp.totalGapMinutes) {
                reasons.add("${runnerUp.totalGapMinutes - scored.totalGapMinutes} دقیقه گپ کمتر از گزینهٔ دوم")
            }
            if (scored.activeDaysCount < runnerUp.activeDaysCount) {
                reasons.add("${runnerUp.activeDaysCount - scored.activeDaysCount} روز حضور کمتر")
            }
            if (scored.earlyMorningClassCount < runnerUp.earlyMorningClassCount) {
                reasons.add("${runnerUp.earlyMorningClassCount - scored.earlyMorningClassCount} جلسهٔ زودهنگام کمتر")
            }
            val start = scored.earliestStartMinutes
            val otherStart = runnerUp.earliestStartMinutes
            if (start != null && otherStart != null && start > otherStart) {
                reasons.add("شروع دیرتر (${formatTime(start)} در برابر ${formatTime(otherStart)})")
            }
            if (scored.score > runnerUp.score && reasons.isEmpty()) {
                reasons.add("امتیاز ${scored.score} در برابر ${runnerUp.score} گزینهٔ دوم")
            }
            if (reasons.isNotEmpty()) {
                lines.add("دلیل برتری نسبت به گزینهٔ دوم: " + reasons.joinToString("، ") + ".")
            }
        }
        if (scored.highlights.isNotEmpty()) {
            lines.add("برچسب‌های واقعی این گزینه: " + scored.highlights.joinToString("، ") + ".")
        }
        if (scored.softViolations.isNotEmpty()) {
            lines.add("سازگاری کامل با ترجیحات نرم ممکن نشد و این مصالحه‌ها ثبت شد:")
            for (violation in scored.softViolations) {
                lines.add("• ${violation.titleFa}: ${violation.detailFa}")
            }
        }
        return lines
    }

    /**
     * Maps [java.util.Calendar.DAY_OF_WEEK] to the app's day index
     * (Saturday = 0 … Friday = 6, the Iranian academic week).
     */
    fun calendarDayOfWeekToAppDay(calendarDay: Int): Int = when (calendarDay) {
        java.util.Calendar.SATURDAY -> 0
        java.util.Calendar.SUNDAY -> 1
        java.util.Calendar.MONDAY -> 2
        java.util.Calendar.TUESDAY -> 3
        java.util.Calendar.WEDNESDAY -> 4
        java.util.Calendar.THURSDAY -> 5
        else -> 6 // Friday (and anything unexpected)
    }

    /** One class occurrence, possibly on a later day when scanning ahead. */
    data class UpcomingSession(
        val section: SectionWithDetails,
        val session: ClassSession,
        val dayOfWeek: Int,
        /** True when [nowMinutes] falls inside this session right now. */
        val ongoing: Boolean
    )

    /** Today's sessions sorted by start time (pure; UI supplies the weekday).
     * When [currentParity] is known, only sessions that actually meet in this
     * academic week are returned (an odd-week class is NOT today's class in an
     * even week). Null keeps the legacy unfiltered behavior. */
    fun sessionsOnDay(
        sections: List<SectionWithDetails>,
        dayOfWeek: Int,
        currentParity: WeekParity? = null
    ): List<UpcomingSession> {
        return sections.flatMap { sec ->
            sec.sessions.filter { it.dayOfWeek == dayOfWeek && occursInWeek(it, currentParity) }
                .map { UpcomingSession(sec, it, dayOfWeek, ongoing = false) }
        }.sortedBy { it.session.startMinutes }
    }

    /**
     * Next upcoming class at/after ([dayOfWeek], [nowMinutes]), scanning the
     * coming 7 days. A currently-running class counts as "next" (ongoing).
     * Null when nothing is scheduled at all.
     *
     * [todayParity] filters today's sessions by academic week parity (odd-week
     * classes never count as ongoing in an even week). [parityForOffset] gives
     * the parity of a future day N days ahead; when null, future days keep the
     * legacy unfiltered behavior. Both default to null (no filtering).
     */
    fun nextUpcomingSession(
        sections: List<SectionWithDetails>,
        dayOfWeek: Int,
        nowMinutes: Int,
        todayParity: WeekParity? = null,
        parityForOffset: ((offsetDays: Int) -> WeekParity?)? = null
    ): UpcomingSession? {
        for (offset in 0..6) {
            val parity = if (offset == 0) todayParity else parityForOffset?.invoke(offset)
            val day = (dayOfWeek + offset) % 7
            val todays = sections.flatMap { sec ->
                sec.sessions.filter { it.dayOfWeek == day && occursInWeek(it, parity) }
                    .map { sec to it }
            }.sortedBy { it.second.startMinutes }
            for ((sec, sess) in todays) {
                if (offset > 0 || sess.endMinutes > nowMinutes) {
                    val ongoing = offset == 0 && sess.startMinutes <= nowMinutes
                    return UpcomingSession(sec, sess, day, ongoing)
                }
            }
        }
        return null
    }

    /**
     * Computes basic metrics for a schedule.
     *
     * Day/early-morning semantics: a day (or an 08:00 session) counts when it
     * exists in the union of odd and even weeks — this is the "how many days do
     * I have to go to university" number shown to the user. The parity-aware
     * weekly averages used for scoring are [weeklyActiveDays] /
     * [weeklyEarlyMorningCount] / [averageWeeklyMinutes].
     */
    fun computeMetrics(sections: List<SectionWithDetails>): ScheduleMetrics {
        val totalCredits = sections.sumOf { it.course.credits }
        val activeDays = sections.flatMap { it.sessions }.map { it.dayOfWeek }.toSet().size
        val totalGaps = calculateTotalGaps(sections)
        val totalMinutes = averageWeeklyMinutes(sections)
        return ScheduleMetrics(
            totalCourses = sections.size,
            totalCredits = totalCredits,
            activeDaysCount = activeDays,
            totalWeeklyHours = totalMinutes / 60f,
            totalGapMinutes = totalGaps
        )
    }
}

data class ScheduleMetrics(
    val totalCourses: Int,
    val totalCredits: Int,
    val activeDaysCount: Int,
    val totalWeeklyHours: Float,
    val totalGapMinutes: Int = 0
)
