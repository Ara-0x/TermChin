package ir.courseplanner.app.engine

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure unit tests for user-defined planner constraints. */
class PlannerConstraintsTest {

    private var nextSectionId = 1L

    private fun section(
        courseId: Long,
        day: Int,
        start: String,
        end: String,
        instructor: String = "",
        courseName: String = "درس $courseId",
        sectionId: Long = nextSectionId++
    ): SectionWithDetails {
        return SectionWithDetails(
            section = CourseSection(
                id = sectionId,
                courseId = courseId,
                sectionCode = "0$sectionId",
                instructor = instructor
            ),
            course = Course(
                id = courseId,
                code = "C$courseId",
                name = courseName,
                credits = 3
            ),
            sessions = listOf(
                ClassSession(
                    sectionId = sectionId,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end
                )
            )
        )
    }

    // ------------------------------------------------------------ blocked slots

    @Test
    fun `blocked slot removes overlapping group and respects touching boundaries`() {
        val overlapping = section(1, day = 0, start = "10:00", end = "12:00", sectionId = 11)
        val touchingAfter = section(1, day = 0, start = "12:00", end = "14:00", sectionId = 12)
        val touchingBefore = section(1, day = 0, start = "08:00", end = "10:00", sectionId = 13)
        val otherDay = section(1, day = 1, start = "10:00", end = "12:00", sectionId = 14)
        val course = GeneratorCourse("ریاضی", listOf(overlapping, touchingAfter, touchingBefore, otherDay), 1)

        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(dayOfWeek = 0, startTime = "10:00", endTime = "12:00"))
        )
        val filtered = ScheduleEngine.filterCandidates(listOf(course), constraints)

        assertEquals(
            listOf(12L, 13L, 14L),
            filtered.courses.single().sections.map { it.section.id }
        )
        assertTrue(filtered.removals.isEmpty())
    }

    @Test
    fun `search excludes groups intersecting a blocked slot`() {
        val blocked = section(1, day = 0, start = "10:00", end = "11:00", sectionId = 21)
        val free = section(2, day = 1, start = "10:00", end = "12:00", sectionId = 22)
        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, "10:30", "12:00"))
        )
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("A", listOf(blocked), 1),
                GeneratorCourse("B", listOf(free), 2)
            ),
            constraints = constraints
        )

        assertTrue(result.ranked.isNotEmpty())
        assertEquals(listOf(22L), result.ranked.single().schedule.map { it.section.id })
        assertEquals(listOf("A"), result.skippedCourses)
        assertEquals(setOf(PlannerConstraintType.BLOCKED_SLOT), result.constraintRemovals.single().constraints)
    }

    // ------------------------------------------------------------- locked group

    @Test
    fun `locked group is the only candidate for that course`() {
        val first = section(1, day = 0, start = "08:00", end = "10:00", sectionId = 31)
        val locked = section(1, day = 1, start = "10:00", end = "12:00", sectionId = 32)
        val constraints = PlannerConstraints(lockedGroups = mapOf(1L to 32L))

        val filtered = ScheduleEngine.filterCandidates(
            listOf(GeneratorCourse("A", listOf(first, locked), 1)),
            constraints
        )

        assertEquals(listOf(32L), filtered.courses.single().sections.map { it.section.id })
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(GeneratorCourse("A", listOf(first, locked), 1)),
            constraints = constraints
        )
        assertEquals(32L, result.ranked.single().schedule.single().section.id)
    }

    // -------------------------------------------------------- banned instructors

    @Test
    fun `banned instructor excludes normalized matching groups`() {
        val banned = section(1, day = 0, "10:00", "12:00", instructor = "دکتر علي رضايي", sectionId = 41)
        val allowed = section(1, day = 1, "10:00", "12:00", instructor = "استاد سارا كاظمي", sectionId = 42)
        val constraints = PlannerConstraints(bannedInstructors = setOf("علی رضایی"))

        val filtered = ScheduleEngine.filterCandidates(
            listOf(GeneratorCourse("A", listOf(banned, allowed), 1)),
            constraints
        )

        assertEquals(listOf(42L), filtered.courses.single().sections.map { it.section.id })
        assertTrue(filtered.removals.isEmpty())
    }

    // ------------------------------------------------------------- max days

    @Test
    fun `max days per week prunes combinations using too many distinct weekdays`() {
        val aDay0 = section(1, day = 0, "10:00", "12:00", sectionId = 51)
        val bDay1 = section(2, day = 1, "10:00", "12:00", sectionId = 52)
        val courses = listOf(
            GeneratorCourse("A", listOf(aDay0), 1),
            GeneratorCourse("B", listOf(bDay1), 2)
        )

        val tooTight = ScheduleEngine.generateTopSchedules(
            courses = courses,
            constraints = PlannerConstraints(maxDaysPerWeek = 1)
        )
        assertTrue(tooTight.ranked.isEmpty())
        assertTrue(tooTight.constraintRemovals.isEmpty())

        val allowed = ScheduleEngine.generateTopSchedules(
            courses = courses,
            constraints = PlannerConstraints(maxDaysPerWeek = 2)
        )
        assertEquals(1, allowed.ranked.size)
        assertEquals(2, allowed.ranked.single().activeDaysCount)
    }

    @Test
    fun `max days pruning can pick a same-day section and backtracks cleanly`() {
        val courseASameDay = section(1, day = 1, "08:00", "10:00", sectionId = 53)
        val courseAOtherDay = section(1, day = 0, "08:00", "10:00", sectionId = 54)
        val courseB = section(2, day = 1, "10:00", "12:00", sectionId = 55)
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("A", listOf(courseAOtherDay, courseASameDay), 1),
                GeneratorCourse("B", listOf(courseB), 2)
            ),
            constraints = PlannerConstraints(maxDaysPerWeek = 1)
        )

        assertEquals(1, result.totalValid)
        assertEquals(
            setOf(53L, 55L),
            result.ranked.single().schedule.map { it.section.id }.toSet()
        )
    }

    // --------------------------------------------------- contradiction/structured

    @Test
    fun `locked group banned instructor contradiction reports both constraints`() {
        val lockedBanned = section(
            1, day = 0, "10:00", "12:00",
            instructor = "دکتر رضایی", sectionId = 61
        )
        val other = section(
            1, day = 1, "10:00", "12:00",
            instructor = "سارا کاظمی", sectionId = 62
        )
        val constraints = PlannerConstraints(
            bannedInstructors = setOf("استاد رضایی"),
            lockedGroups = mapOf(1L to 61L)
        )
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(GeneratorCourse("مدار الکتریکی", listOf(lockedBanned, other), 1)),
            constraints = constraints
        )

        assertTrue(result.ranked.isEmpty())
        assertFalse(result.isComplete)
        assertEquals(listOf("مدار الکتریکی"), result.skippedCourses)
        val removal = result.constraintRemovals.single()
        assertEquals("مدار الکتریکی", removal.courseName)
        assertTrue(PlannerConstraintType.LOCKED_GROUP in removal.constraints)
        assertTrue(PlannerConstraintType.BANNED_INSTRUCTOR in removal.constraints)
        assertEquals(2, removal.totalCount)
        assertEquals(2, removal.removedCount)
    }

    @Test
    fun `zero candidates names every affected course and each removing constraint`() {
        val a = section(1, day = 0, "10:00", "12:00", instructor = "استاد ممنوع", sectionId = 71)
        val b = section(2, day = 1, "10:00", "12:00", sectionId = 72)
        val result = ScheduleEngine.generateTopSchedules(
            courses = listOf(
                GeneratorCourse("شیمی", listOf(a), 1),
                GeneratorCourse("فیزیک", listOf(b), 2)
            ),
            constraints = PlannerConstraints(
                blockedSlots = listOf(BlockedSlot(1, "11:00", "13:00")),
                bannedInstructors = setOf("ممنوع")
            )
        )

        assertEquals(listOf("شیمی", "فیزیک"), result.skippedCourses)
        val byName = result.constraintRemovals.associateBy { it.courseName }
        assertEquals(setOf(PlannerConstraintType.BANNED_INSTRUCTOR), byName.getValue("شیمی").constraints)
        assertEquals(setOf(PlannerConstraintType.BLOCKED_SLOT), byName.getValue("فیزیک").constraints)
    }

    // ---------------------------------------------------------- preferred bonus

    @Test
    fun `preferred instructor adds score bonus and wins ranking without replacing scoring`() {
        fun fourDaySchedule(preferredIndex: Int?): List<SectionWithDetails> = (0..3).map { day ->
            section(
                courseId = day + 1L,
                day = day,
                start = "10:00",
                end = "12:00",
                instructor = if (day == preferredIndex) "دکتر مریم احمدی" else "سارا کاظمی",
                sectionId = 80L + day
            )
        }

        val preferred = fourDaySchedule(preferredIndex = 2)
        val other = fourDaySchedule(preferredIndex = null)
        val constraints = PlannerConstraints(preferredInstructors = setOf("مریم احمدی"))

        val baseline = ScheduleEngine.evaluateSchedule(other, OptimizationPreference.BALANCED)
        val boosted = ScheduleEngine.evaluateSchedule(preferred, OptimizationPreference.BALANCED, constraints)

        assertEquals(94, baseline.score)
        assertEquals(99, boosted.score)
        assertEquals(boosted.score, boosted.breakdown.sumOf { it.delta })
        assertTrue(boosted.breakdown.any { it.delta == 5 })

        val ranked = ScheduleEngine.rankSchedules(
            schedules = listOf(other, preferred),
            preference = OptimizationPreference.BALANCED,
            constraints = constraints
        )
        assertEquals(preferred.map { it.section.id }, ranked.first().schedule.map { it.section.id })
    }

    // ------------------------------------------------------------- normalization

    @Test
    fun `instructor normalization handles whitespace arabic letters titles and zwnj`() {
        assertEquals(
            "علی رضایی",
            normalizeInstructorName("  دکتر   علي رضايي  ")
        )
        assertEquals(
            "سارا کاظمی",
            normalizeInstructorName("استاد مهندس سارا كاظمي")
        )
        // Removing ZWNJ makes the two spellings identical without inventing spaces.
        assertEquals(
            "علیرضایی",
            normalizeInstructorName("دکتر علي‌رضايي")
        )
        assertEquals("", normalizeInstructorName("   "))
        assertEquals(
            "علی رضایی",
            normalizeInstructorName(normalizeInstructorName("دکتر علی رضایی"))
        )
    }

    @Test
    fun `normalized constraints trim slots normalize sets and drop blanks`() {
        val normalized = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, " 10:00 ", " 12:00 ")),
            bannedInstructors = setOf(" دکتر علي رضایی ", "   "),
            preferredInstructors = listOf("استاد سارا کاظمی").toSet()
        ).normalized()

        assertEquals(listOf(BlockedSlot(0, "10:00", "12:00")), normalized.blockedSlots)
        assertEquals(setOf("علی رضایی"), normalized.bannedInstructors)
        assertEquals(setOf("سارا کاظمی"), normalized.preferredInstructors)
        assertEquals(3, normalized.activeConstraintCount)
    }
}
