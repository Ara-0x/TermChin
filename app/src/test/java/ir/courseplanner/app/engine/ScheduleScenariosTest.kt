package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Acceptance scenarios A–H from the Schedule Builder redesign spec, exercised
 * against the real pure engine (no mocks of scheduling logic):
 * A all selected courses included, B overlapping groups rejected, C multi-session
 * groups fully honored, D late-start ranking, E min-gap ranking, F compressed-days
 * ranking, G hard-conflict diagnosis, H soft-preference trade-offs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScheduleScenariosTest {

    private fun section(
        courseId: Long,
        code: String,
        name: String,
        sectionId: Long,
        sectionCode: String = "01",
        sessions: List<Pair<Int, Pair<String, String>>>,
        instructor: String = "استاد",
        credits: Int = 3,
        weekTypes: List<WeekType> = emptyList()
    ): SectionWithDetails {
        val course = Course(id = courseId, code = code, name = name, credits = credits)
        val section = CourseSection(
            id = sectionId,
            courseId = courseId,
            sectionCode = sectionCode,
            instructor = instructor
        )
        val entities = sessions.mapIndexed { index, (day, times) ->
            ClassSession(
                id = sectionId * 100 + index,
                sectionId = sectionId,
                dayOfWeek = day,
                startTime = times.first,
                endTime = times.second,
                weekType = weekTypes.getOrElse(index) { WeekType.EVERY_WEEK }
            )
        }
        return SectionWithDetails(section = section, course = course, sessions = entities)
    }

    // ---------------------------------------------------------------- Scenario A

    @Test
    fun `scenario A basic generation includes every selected course`() {
        val a = section(1, "MATH", "ریاضی ۱", 11, sessions = listOf(0 to ("08:00" to "10:00")))
        val b = section(2, "PHYS", "فیزیک ۱", 21, sessions = listOf(1 to ("08:00" to "10:00")))
        val c = section(3, "CHEM", "شیمی ۱", 31, sessions = listOf(2 to ("10:00" to "12:00")))
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(a), 1),
                GeneratorCourse("فیزیک ۱", listOf(b), 2),
                GeneratorCourse("شیمی ۱", listOf(c), 3)
            ),
            preference = OptimizationPreference.BALANCED
        )

        assertEquals(1, result.totalValid)
        assertEquals(1, result.ranked.size)
        assertTrue(result.skippedCourses.isEmpty())
        assertTrue(result.constraintRemovals.isEmpty())
        assertTrue(result.isComplete)

        val winner = result.ranked.single()
        assertEquals(setOf(1L, 2L, 3L), winner.schedule.map { it.course.id }.toSet())
        assertEquals(3, winner.schedule.size)
        assertEquals(3, winner.dailyLoads.size)
        assertEquals(8 * 60, winner.earliestStartMinutes)
        assertEquals(12 * 60, winner.latestEndMinutes)
        assertTrue(ScheduleEngine.validateSchedule(winner.schedule).isEmpty())
    }

    // ---------------------------------------------------------------- Scenario B

    @Test
    fun `scenario B overlapping groups are rejected while adjacent groups stay valid`() {
        val math01 = section(1, "MATH", "ریاضی ۱", 101, "01", listOf(0 to ("08:00" to "10:00")))
        val math02 = section(1, "MATH", "ریاضی ۱", 102, "02", listOf(0 to ("10:00" to "12:00")))
        // Physics 01 overlaps BOTH math groups (09:00–11:00); physics 02 is
        // adjacent to math02 (10:00–12:00 touching 12:00–14:00) and valid.
        val phys01 = section(2, "PHYS", "فیزیک ۱", 201, "01", listOf(0 to ("09:00" to "11:00")))
        val phys02 = section(2, "PHYS", "فیزیک ۱", 202, "02", listOf(0 to ("12:00" to "14:00")))

        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(math01, math02), 1),
                GeneratorCourse("فیزیک ۱", listOf(phys01, phys02), 2)
            ),
            preference = OptimizationPreference.BALANCED
        )

        // math01+phys02 and math02+phys02 are the only valid combinations;
        // touching borders (12:00) are NOT an overlap.
        assertEquals(2, result.totalValid)
        assertEquals(2, result.ranked.size)
        assertTrue(
            "the overlapping physics group must never be selected",
            result.ranked.all { scored ->
                scored.schedule.any { it.section.id == 202L } &&
                    scored.schedule.none { it.section.id == 201L }
            }
        )
        assertTrue(
            "the adjacent-on-the-same-day combination must be generated",
            result.ranked.any { scored ->
                scored.schedule.map { it.section.id }.toSet() == setOf(102L, 202L)
            }
        )

        // Manual validation catches the overlapping pair and names both courses.
        val violations = ScheduleEngine.validateSchedule(listOf(math01, phys01))
        assertTrue(violations.isNotEmpty())
        val joined = violations.joinToString(" ")
        assertTrue(joined.contains("ریاضی ۱"))
        assertTrue(joined.contains("فیزیک ۱"))
    }

    // ---------------------------------------------------------------- Scenario C

    @Test
    fun `scenario C multi-session group keeps all sessions and every session participates in conflicts`() {
        // Lab group meets twice: Saturday 08-10 and Wednesday 08-10.
        val lab = section(
            1, "LAB", "آزمایشگاه", 101,
            sessions = listOf(0 to ("08:00" to "10:00"), 4 to ("08:00" to "10:00"))
        )
        // Physics group conflicts with the SECOND session only (Wednesday 09-11).
        val physicsConflict = section(2, "PHYS", "فیزیک ۱", 201, "01", listOf(4 to ("09:00" to "11:00")))
        // Physics alternative is adjacent to the second session and valid.
        val physicsSafe = section(2, "PHYS", "فیزیک ۱", 202, "02", listOf(4 to ("10:00" to "12:00")))

        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("آزمایشگاه", listOf(lab), 1),
                GeneratorCourse("فیزیک ۱", listOf(physicsConflict, physicsSafe), 2)
            ),
            preference = OptimizationPreference.BALANCED
        )

        assertEquals(1, result.totalValid)
        val winner = result.ranked.single()
        assertEquals(setOf(101L, 202L), winner.schedule.map { it.section.id }.toSet())

        // Every session of the chosen multi-session group is present, not just the first.
        val chosenLab = winner.schedule.first { it.section.id == 101L }
        assertEquals(2, chosenLab.sessions.size)
        assertEquals(setOf(0, 4), chosenLab.sessions.map { it.dayOfWeek }.toSet())
        // The weekly preview distribution reflects BOTH meetings of the lab.
        val wednesday = winner.dailyLoads.first { it.dayOfWeek == 4 }
        assertEquals(2, wednesday.sessionCount)
        assertEquals(240, wednesday.classMinutes)

        // Conflict detection must look at the second session too.
        val violations = ScheduleEngine.validateSchedule(listOf(lab, physicsConflict))
        assertTrue(violations.isNotEmpty())
        assertTrue(violations.joinToString(" ").contains("چهارشنبه"))

        // Hard blocked slot that only hits the second session removes the whole group.
        val filtered = ScheduleEngine.filterCandidates(
            courses = listOf(GeneratorCourse("آزمایشگاه", listOf(lab), 1)),
            constraints = PlannerConstraints(
                blockedSlots = listOf(BlockedSlot(4, "08:30", "09:30"))
            )
        )
        assertTrue(filtered.courses.single().sections.isEmpty())
        assertEquals(
            setOf(PlannerConstraintType.BLOCKED_SLOT),
            filtered.removals.single().constraints
        )
    }

    // ---------------------------------------------------------------- Scenario D

    @Test
    fun `scenario D no-early strategy prefers later starts and honors configured earliest start`() {
        val early = section(1, "MATH", "ریاضی ۱", 101, "01", listOf(0 to ("08:00" to "10:00")))
        val late = section(1, "MATH", "ریاضی ۱", 102, "02", listOf(0 to ("10:00" to "12:00")))
        val courses = listOf(GeneratorCourse("ریاضی ۱", listOf(early, late), 1))

        val result = ScheduleEngine.generateTopSchedules(
            courses = courses,
            preference = OptimizationPreference.NO_EARLY_MORNING
        )
        assertEquals(2, result.totalValid)
        assertEquals(2, result.ranked.size)
        assertEquals(102L, result.ranked[0].schedule.single().section.id)
        assertEquals(10 * 60, result.ranked[0].earliestStartMinutes)
        assertTrue(result.ranked[0].score > result.ranked[1].score)
        assertTrue("شروع دیرتر" in result.ranked[0].highlights)

        // Deterministic for identical inputs.
        val again = ScheduleEngine.generateTopSchedules(
            courses = courses,
            preference = OptimizationPreference.NO_EARLY_MORNING
        )
        assertEquals(
            result.ranked.map { scored -> scored.schedule.map { it.section.id } },
            again.ranked.map { scored -> scored.schedule.map { it.section.id } }
        )
        assertEquals(result.ranked.map { it.score }, again.ranked.map { it.score })

        // Configurable earliest start raises the "early morning" cutoff: with the
        // window starting at 09:00, a 09:00 class still counts as early while a
        // 09:30 class does not, so the 09:30 option wins.
        val atNine = section(2, "PHYS", "فیزیک ۱", 201, "01", listOf(1 to ("09:00" to "10:00")))
        val atNineThirty = section(2, "PHYS", "فیزیک ۱", 202, "02", listOf(1 to ("09:30" to "10:30")))
        val lateResult = ScheduleEngine.generateTopSchedules(
            courses = listOf(GeneratorCourse("فیزیک ۱", listOf(atNine, atNineThirty), 2)),
            preference = OptimizationPreference.NO_EARLY_MORNING,
            constraints = PlannerConstraints(earliestStartTime = "09:00")
        )
        assertEquals(2, lateResult.totalValid)
        assertEquals(202L, lateResult.ranked[0].schedule.single().section.id)
        assertTrue(
            "09:00 option should carry an early deduction based on the configured cutoff",
            lateResult.ranked[1].breakdown.any { it.labelFa.contains("09:00") }
        )
    }

    // ---------------------------------------------------------------- Scenario E

    @Test
    fun `scenario E min-gaps strategy prioritizes zero gaps and weights gap deductions`() {
        val compact = section(1, "MATH", "ریاضی ۱", 101, "01", listOf(0 to ("08:00" to "10:00")))
        val gappy = section(1, "MATH", "ریاضی ۱", 102, "02", listOf(0 to ("16:00" to "18:00")))
        val physics = section(2, "PHYS", "فیزیک ۱", 201, "01", listOf(0 to ("10:00" to "12:00")))
        val courses = listOf(
            GeneratorCourse("ریاضی ۱", listOf(compact, gappy), 1),
            GeneratorCourse("فیزیک ۱", listOf(physics), 2)
        )

        val result = ScheduleEngine.generateTopSchedules(
            courses = courses,
            preference = OptimizationPreference.MIN_GAPS
        )
        assertEquals(2, result.totalValid)
        assertEquals(2, result.ranked.size)
        val winner = result.ranked[0]
        assertEquals(101L, winner.schedule.first { it.course.id == 1L }.section.id)
        assertEquals(0, winner.totalGapMinutes)
        assertTrue("کمترین گپ" in winner.highlights)

        val gappyScored = result.ranked.first { it.schedule.any { it.section.id == 102L } }
        assertEquals(240, gappyScored.totalGapMinutes)
        assertTrue(winner.score > gappyScored.score)

        // Same schedule under MIN_DAYS weights the gap far less (24 deduction vs 52).
        val sameSchedule = result.ranked[1].schedule
        val gapUnderMinGaps = ScheduleEngine.evaluateSchedule(
            sameSchedule, OptimizationPreference.MIN_GAPS
        ).breakdown.first { it.labelFa.contains("گپ") }.delta
        val gapUnderBalanced = ScheduleEngine.evaluateSchedule(
            sameSchedule, OptimizationPreference.BALANCED
        ).breakdown.first { it.labelFa.contains("گپ") }.delta
        assertEquals(-52, gapUnderMinGaps)
        assertEquals(-24, gapUnderBalanced)
        assertTrue(gapUnderMinGaps < gapUnderBalanced)
    }

    // ---------------------------------------------------------------- Scenario F

    @Test
    fun `scenario F min-days strategy prioritizes fewest attendance days`() {
        // A, B, C each offer a Saturday or Sunday group at fixed slots; D offers
        // Mon/Tue and E offers Wed/Thu. Putting A+B+C on one day yields 3 active
        // days; mixing them yields 4. Every combination has the same gaps (none)
        // and the same three 08:00 starts, isolating the day-count factor.
        fun dayOption(courseId: Long, code: String, name: String, baseId: Long, dayA: Int, dayB: Int): List<SectionWithDetails> {
            val slots = mapOf(
                1L to (("08:00" to "10:00") to 0),
                2L to (("10:00" to "12:00") to 1),
                3L to (("12:00" to "14:00") to 2)
            )
            val (times, index) = slots.getValue(courseId)
            return listOf(
                section(courseId, code, name, baseId + index * 10 + 1, "01", listOf(dayA to times)),
                section(courseId, code, name, baseId + index * 10 + 2, "02", listOf(dayB to times))
            )
        }
        val courses = listOf(
            GeneratorCourse("A", dayOption(1, "A", "A", 100, 0, 1), 1),
            GeneratorCourse("B", dayOption(2, "B", "B", 200, 0, 1), 2),
            GeneratorCourse("C", dayOption(3, "C", "C", 300, 0, 1), 3),
            GeneratorCourse(
                "D",
                listOf(
                    section(4, "D", "D", 401, "01", listOf(2 to ("08:00" to "10:00"))),
                    section(4, "D", "D", 402, "02", listOf(3 to ("08:00" to "10:00")))
                ),
                4
            ),
            GeneratorCourse(
                "E",
                listOf(
                    section(5, "E", "E", 501, "01", listOf(4 to ("08:00" to "10:00"))),
                    section(5, "E", "E", 502, "02", listOf(5 to ("08:00" to "10:00")))
                ),
                5
            )
        )

        val result = ScheduleEngine.generateTopSchedules(
            courses = courses,
            preference = OptimizationPreference.MIN_DAYS
        )
        assertEquals(32, result.totalValid)
        assertEquals(12, result.ranked.size)
        // All 8 three-day combinations outrank every four-day combination.
        assertTrue(result.ranked.take(8).all { it.activeDaysCount == 3 })
        assertTrue(result.ranked.drop(8).all { it.activeDaysCount == 4 })
        assertTrue("کمترین روزها" in result.ranked.first().highlights)

        // The day penalty is 2.5x stronger under MIN_DAYS than under BALANCED.
        val fourDay = result.ranked.last()
        val minDaysRow = fourDay.breakdown.first { it.labelFa.contains("روزهای حضور") }.delta
        val balancedRow = ScheduleEngine.evaluateSchedule(
            fourDay.schedule, OptimizationPreference.BALANCED
        ).breakdown.first { it.labelFa.contains("روزهای حضور") }.delta
        assertEquals(-15, minDaysRow)
        assertEquals(-6, balancedRow)
        assertTrue(minDaysRow < balancedRow)
    }

    // ---------------------------------------------------------------- Scenario G

    @Test
    fun `scenario G impossible hard constraints are explained with conflicting courses limits and relaxations`() {
        val math = section(1, "MATH", "ریاضی ۱", 11, sessions = listOf(0 to ("08:00" to "10:00")))
        val physics = section(2, "PHYS", "فیزیک ۱", 21, sessions = listOf(0 to ("09:00" to "11:00")))

        // Every group of each course overlaps every group of the other.
        val pairResult = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(math), 1),
                GeneratorCourse("فیزیک ۱", listOf(physics), 2)
            ),
            preference = OptimizationPreference.BALANCED
        )
        assertEquals(0, pairResult.totalValid)
        assertTrue(pairResult.ranked.isEmpty())
        val pairDiagnosis = pairResult.diagnosis
        assertNotNull(pairDiagnosis)
        val pair = pairDiagnosis!!.impossiblePairs.single()
        assertEquals("ریاضی ۱", pair.courseA)
        assertEquals("فیزیک ۱", pair.courseB)
        assertTrue(pair.detailFa.contains("ریاضی ۱"))
        assertTrue(pair.detailFa.contains("فیزیک ۱"))
        assertTrue(
            pairDiagnosis.suggestions.any { it.contains("ریاضی ۱") && it.contains("فیزیک ۱") }
        )

        // Day cap prunes the search across non-overlapping courses and is reported.
        val chemistry = section(3, "CHEM", "شیمی ۱", 31, sessions = listOf(1 to ("10:00" to "12:00")))
        val capResult = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(math), 1),
                GeneratorCourse("شیمی ۱", listOf(chemistry), 3)
            ),
            preference = OptimizationPreference.BALANCED,
            constraints = PlannerConstraints(maxDaysPerWeek = 1)
        )
        assertEquals(0, capResult.totalValid)
        val capDiagnosis = capResult.diagnosis!!
        assertTrue(capDiagnosis.activeHardLimits.any { it.contains("1 روز") })
        assertTrue(capDiagnosis.suggestions.any { it.contains("روزهای حضور") })

        // Pre-filter gap: earliest-start removes a course and reports the exact type.
        val removedResult = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(math), 1),
                GeneratorCourse("شیمی ۱", listOf(chemistry), 3)
            ),
            preference = OptimizationPreference.BALANCED,
            constraints = PlannerConstraints(earliestStartTime = "09:00")
        )
        assertEquals(listOf("ریاضی ۱"), removedResult.skippedCourses)
        assertFalse(removedResult.isComplete)
        assertEquals(1, removedResult.constraintRemovals.size)
        assertTrue(
            PlannerConstraintType.EARLIEST_START in removedResult.constraintRemovals.single().constraints
        )

        // When a hard window removes EVERY course the empty result carries a
        // diagnosis naming the active limit and a relaxation suggestion.
        val allRemoved = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("ریاضی ۱", listOf(math), 1),
                GeneratorCourse("شیمی ۱", listOf(chemistry), 3)
            ),
            preference = OptimizationPreference.BALANCED,
            constraints = PlannerConstraints(earliestStartTime = "11:00")
        )
        assertEquals(0, allRemoved.totalValid)
        assertTrue(allRemoved.ranked.isEmpty())
        assertTrue(allRemoved.diagnosis!!.activeHardLimits.any { it.contains("11:00") })
        assertTrue(allRemoved.diagnosis!!.suggestions.isNotEmpty())
    }

    // ---------------------------------------------------------------- Scenario H

    @Test
    fun `scenario H soft preferences keep valid schedules and explain trade-offs`() {
        val compact = section(1, "MATH", "ریاضی ۱", 101, "01", listOf(0 to ("08:00" to "10:00")))
        val gappy = section(1, "MATH", "ریاضی ۱", 102, "02", listOf(0 to ("13:00" to "15:00")))
        val physics = section(2, "PHYS", "فیزیک ۱", 201, "01", listOf(0 to ("10:00" to "12:00")))
        val courses = listOf(
            GeneratorCourse("ریاضی ۱", listOf(compact, gappy), 1),
            GeneratorCourse("فیزیک ۱", listOf(physics), 2)
        )
        val softConstraints = PlannerConstraints(
            maxGapMinutes = 30,
            avoidedDays = setOf(0)
        )

        val result = ScheduleEngine.generateTopSchedules(
            courses = courses,
            preference = OptimizationPreference.MIN_GAPS,
            constraints = softConstraints
        )
        // Soft preferences never remove candidates: both valid combinations stay.
        assertEquals(2, result.totalValid)
        assertEquals(2, result.ranked.size)
        assertTrue(result.isComplete)
        assertTrue(result.constraintRemovals.isEmpty())

        val best = result.ranked[0]
        val gappyScored = result.ranked[1]
        assertEquals(0, best.totalGapMinutes)
        assertEquals(60, gappyScored.totalGapMinutes)
        assertTrue(best.score > gappyScored.score)

        // The gappy option explains the max-gap violation; both name the avoided day.
        assertTrue(gappyScored.softViolations.any { it.kind == SoftPreferenceKind.MAX_GAP })
        assertTrue(best.softViolations.none { it.kind == SoftPreferenceKind.MAX_GAP })
        assertTrue(best.softViolations.any { it.kind == SoftPreferenceKind.AVOIDED_DAY })
        assertTrue(gappyScored.softViolations.any { it.kind == SoftPreferenceKind.AVOIDED_DAY })
        val maxGapViolation = gappyScored.softViolations.first { it.kind == SoftPreferenceKind.MAX_GAP }
        assertEquals("سقف گپ دلخواه", maxGapViolation.titleFa)
        assertTrue(maxGapViolation.detailFa.contains("60"))

        // Explanation uses the option's actual properties and trade-offs.
        val explanation = ScheduleEngine.explainSchedule(
            gappyScored,
            OptimizationPreference.MIN_GAPS,
            result.ranked
        )
        assertTrue(explanation.any { it.contains("ترجیحات نرم") || it.contains("مصالحه") })
        assertTrue(explanation.any { it.contains("60") && it.contains("گپ") })
        assertTrue(explanation.any { it.contains("روز نامطلوب") })
        assertTrue(explanation.any { it.contains("گزینهٔ") || it.contains("رتبه") })
    }

    // ---------------------------------------------------------------- Hard filters & validation

    @Test
    fun `new hard filters remove groups with precise constraint reasons`() {
        val early = section(1, "A", "ریاضی", 101, "01", listOf(0 to ("08:00" to "10:00")))
        val late = section(1, "A", "ریاضی", 102, "02", listOf(1 to ("17:00" to "19:00")))
        val friday = section(1, "A", "ریاضی", 103, "03", listOf(6 to ("10:00" to "12:00")))
        val doubled = section(
            1, "A", "ریاضی", 104, "04",
            listOf(2 to ("08:00" to "10:00"), 2 to ("10:00" to "12:00"))
        )

        fun removalFor(constraints: PlannerConstraints, target: SectionWithDetails): Set<PlannerConstraintType> {
            val filtered = ScheduleEngine.filterCandidates(
                listOf(GeneratorCourse("ریاضی", listOf(target), 1)),
                constraints
            )
            return filtered.removals.single().constraints
        }

        assertEquals(
            setOf(PlannerConstraintType.EARLIEST_START),
            removalFor(PlannerConstraints(earliestStartTime = "09:00"), early)
        )
        assertEquals(
            setOf(PlannerConstraintType.LATEST_END),
            removalFor(PlannerConstraints(latestEndTime = "18:00"), late)
        )
        assertEquals(
            setOf(PlannerConstraintType.UNAVAILABLE_DAY),
            removalFor(PlannerConstraints(unavailableDays = setOf(6)), friday)
        )
        assertEquals(
            setOf(PlannerConstraintType.MAX_CLASSES_PER_DAY),
            removalFor(PlannerConstraints(maxClassesPerDay = 1), doubled)
        )
        assertEquals(
            setOf(PlannerConstraintType.MAX_DAILY_CREDITS),
            removalFor(PlannerConstraints(maxDailyCredits = 2), early)
        )

        // Combined caps across courses are enforced by both search and validation.
        val a = section(2, "B", "فیزیک", 201, "01", listOf(0 to ("12:00" to "14:00")))
        val b = section(3, "C", "شیمی", 301, "01", listOf(1 to ("12:00" to "14:00")))
        val search = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("فیزیک", listOf(a), 2),
                GeneratorCourse("شیمی", listOf(b), 3)
            ),
            preference = OptimizationPreference.BALANCED,
            constraints = PlannerConstraints(maxDaysPerWeek = 1)
        )
        assertEquals(0, search.totalValid)
        assertNotNull(search.diagnosis)

        val dayViolation = ScheduleEngine.validateSchedule(
            listOf(a, b),
            PlannerConstraints(maxDaysPerWeek = 1)
        )
        assertTrue(dayViolation.isNotEmpty())
        assertTrue(dayViolation.joinToString(" ").contains("روز"))

        val sameDayA = section(2, "B", "فیزیک", 211, "01", listOf(0 to ("08:00" to "10:00")))
        val sameDayB = section(3, "C", "شیمی", 311, "01", listOf(0 to ("10:00" to "12:00")))
        val classesViolation = ScheduleEngine.validateSchedule(
            listOf(sameDayA, sameDayB),
            PlannerConstraints(maxClassesPerDay = 1)
        )
        assertTrue(classesViolation.any { it.contains("سقف 1 کلاس") })
        val creditsViolation = ScheduleEngine.validateSchedule(
            listOf(sameDayA, sameDayB),
            PlannerConstraints(maxDailyCredits = 4)
        )
        assertTrue(creditsViolation.any { it.contains("سقف 4 واحد") })
        // Without caps and without conflicts the same pair is valid.
        assertTrue(ScheduleEngine.validateSchedule(listOf(sameDayA, sameDayB)).isEmpty())
    }

    @Test
    fun `constraint normalization resolves overlapping day sets and invalid values`() {
        val raw = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, " 10:00 ", " 12:00 ")),
            earliestStartTime = " 8:30 ",
            latestEndTime = "25:99",
            unavailableDays = setOf(0, 9),
            preferredDays = setOf(0, 1, 1),
            avoidedDays = setOf(0, 1, 2),
            preferredFreeSlots = listOf(
                BlockedSlot(1, " 10:00 ", " 12:00 "),
                BlockedSlot(1, "12:00", "10:00") // invalid: end before start
            ),
            maxDaysPerWeek = 0,
            maxClassesPerDay = 0,
            preferredClassesPerDay = 3,
            maxDailyCredits = 30,
            maxGapMinutes = -5,
            maxLongGapsPerDay = 0
        ).normalized()

        assertEquals("8:30", raw.earliestStartTime)
        assertEquals(null, raw.latestEndTime)
        assertEquals(setOf(0), raw.unavailableDays)
        // unavailable > preferred > avoided
        assertEquals(setOf(1), raw.preferredDays)
        assertEquals(setOf(2), raw.avoidedDays)
        assertEquals(listOf(BlockedSlot(1, "10:00", "12:00")), raw.preferredFreeSlots)
        assertEquals(null, raw.maxDaysPerWeek)
        assertEquals(null, raw.maxClassesPerDay)
        assertEquals(3, raw.preferredClassesPerDay)
        assertEquals(30, raw.maxDailyCredits)
        assertEquals(null, raw.maxGapMinutes)
        assertEquals(0, raw.maxLongGapsPerDay)
        // blocked slot + earliest start + unavailable day + daily credit cap
        assertEquals(4, raw.hardConstraintCount)
        assertTrue(raw.hasHardConstraints)
        assertTrue(raw.hasSoftPreferences)
    }
}
