package ir.courseplanner.app.ui

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithSessions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JUnit: filter helpers are pure functions over data classes. */
class CourseFiltersTest {

    private fun course(
        code: String,
        credits: Int,
        sessionsBySection: List<List<Pair<Int, Pair<String, String>>>>,
        selected: Boolean = false
    ): CourseWithSections {
        val sections = sessionsBySection.mapIndexed { idx, sessions ->
            SectionWithSessions(
                section = CourseSection(
                    id = idx.toLong() + 1,
                    courseId = 1,
                    sectionCode = "0${idx + 1}",
                    instructor = "استاد $idx"
                ),
                sessions = sessions.map { (day, times) ->
                    ClassSession(
                        sectionId = idx.toLong() + 1,
                        dayOfWeek = day,
                        startTime = times.first,
                        endTime = times.second
                    )
                }
            )
        }
        return CourseWithSections(
            course = Course(
                id = 1,
                code = code,
                name = "درس $code",
                credits = credits,
                isSelectedForGeneration = selected
            ),
            sections = sections
        )
    }

    @Test
    fun `units filter matches exact and 4plus buckets`() {
        assertTrue(CourseUnitsFilter.ALL.matches(3))
        assertTrue(CourseUnitsFilter.U2.matches(2))
        assertFalse(CourseUnitsFilter.U2.matches(3))
        assertTrue(CourseUnitsFilter.U4_PLUS.matches(4))
        assertTrue(CourseUnitsFilter.U4_PLUS.matches(6))
        assertFalse(CourseUnitsFilter.U4_PLUS.matches(3))
    }

    @Test
    fun `day filter finds courses meeting on that day`() {
        val c = course("10559", 2, listOf(listOf(2 to ("14:00" to "16:00"))))
        assertTrue(courseHasSessionOnDay(c, 2))
        assertFalse(courseHasSessionOnDay(c, 0))
    }

    @Test
    fun `sessionless project courses are detected`() {
        val project = course("10318", 2, listOf(emptyList()))
        assertFalse(courseHasAnySession(project))
        val normal = course("10309", 2, listOf(listOf(2 to ("08:00" to "10:00"))))
        assertTrue(courseHasAnySession(normal))
    }

    @Test
    fun `isMyCourse covers selected and enrolled courses`() {
        val selected = course("A", 3, listOf(emptyList()), selected = true)
        assertTrue(isMyCourse(selected))
        val catalog = course("B", 3, listOf(listOf(0 to ("08:00" to "10:00"))))
        assertFalse(isMyCourse(catalog))
    }

    @Test
    fun `degree filter separates kardani karshenasi and arshad`() {
        assertTrue(CourseDegreeFilter.ALL.matches("کاردانی پیوسته"))
        assertTrue(CourseDegreeFilter.KARDANI.matches("کاردانی پیوسته"))
        assertFalse(CourseDegreeFilter.KARSHENASI.matches("کاردانی پیوسته"))
        assertFalse(CourseDegreeFilter.ARSHAD.matches("کاردانی پیوسته"))

        assertTrue(CourseDegreeFilter.KARSHENASI.matches("کارشناسی"))
        assertTrue(CourseDegreeFilter.KARSHENASI.matches("کارشناسی ناپیوسته"))
        assertFalse(CourseDegreeFilter.KARDANI.matches("کارشناسی"))

        // ارشد stays separated: it must not leak into the کارشناسی bucket.
        assertTrue(CourseDegreeFilter.ARSHAD.matches("کارشناسی ارشد"))
        assertFalse(CourseDegreeFilter.KARSHENASI.matches("کارشناسی ارشد"))
        assertFalse(CourseDegreeFilter.KARDANI.matches("کارشناسی ارشد"))
    }

    @Test
    fun `unknown degree is never hidden by degree filter`() {
        for (filter in CourseDegreeFilter.values()) {
            assertTrue(filter.matches(null))
            assertTrue(filter.matches(""))
            assertTrue(filter.matches("   "))
        }
    }

    private fun richCourse(
        id: Long = 1,
        code: String = "CE205",
        name: String = "ساختمان داده",
        department: String = "مهندسی کامپیوتر",
        credits: Int = 3,
        degree: String? = "کارشناسی",
        archived: Boolean = false,
        selected: Boolean = false,
        instructor: String = "دکتر کریمی",
        sectionCode: String = "01",
        enrolled: Boolean = false,
        day: Int = 1,
        start: String = "10:00",
        end: String = "11:30",
        location: String = "کلاس ۱۰۱",
        sessions: Boolean = true,
    ): CourseWithSections {
        val section = CourseSection(
            id = id * 10,
            courseId = id,
            sectionCode = sectionCode,
            instructor = instructor,
            isEnrolled = enrolled,
        )
        val sessionList = if (sessions) listOf(
            ClassSession(
                id = id * 100,
                sectionId = section.id,
                dayOfWeek = day,
                startTime = start,
                endTime = end,
                location = location,
            )
        ) else emptyList()
        return CourseWithSections(
            course = Course(
                id = id,
                code = code,
                name = name,
                department = department,
                credits = credits,
                degree = degree,
                isSelectedForGeneration = selected,
                isArchived = archived,
            ),
            sections = listOf(SectionWithSessions(section, sessionList)),
        )
    }

    @Test
    fun `status scopes separate active enrollment archive and archived rows never leak`() {
        val myEnrolled = richCourse(id = 1, selected = true, enrolled = true)
        val catalog = richCourse(id = 2, selected = false, enrolled = false)
        val archived = richCourse(id = 3, archived = true, selected = false, enrolled = false)

        assertTrue(CourseStatusFilter.MY_COURSES.matches(myEnrolled))
        assertTrue(CourseStatusFilter.ALL.matches(catalog))
        assertTrue(CourseStatusFilter.IN_TIMETABLE.matches(myEnrolled))
        assertFalse(CourseStatusFilter.NOT_IN_TIMETABLE.matches(myEnrolled))
        assertTrue(CourseStatusFilter.NOT_IN_TIMETABLE.matches(catalog))

        assertTrue(CourseStatusFilter.ARCHIVED.matches(archived))
        assertFalse(CourseStatusFilter.ALL.matches(archived))
        assertFalse(CourseStatusFilter.MY_COURSES.matches(archived))
        assertFalse(CourseStatusFilter.IN_TIMETABLE.matches(archived))
        assertFalse(CourseStatusFilter.NOT_IN_TIMETABLE.matches(archived))
    }

    @Test
    fun `group and material filters combine independently`() {
        val withGroup = richCourse(id = 1)
        val noGroup = richCourse(id = 2).let { it.copy(sections = emptyList()) }

        assertTrue(CourseGroupFilter.ALL.matches(withGroup))
        assertTrue(CourseGroupFilter.WITH_GROUPS.matches(withGroup))
        assertFalse(CourseGroupFilter.WITHOUT_GROUPS.matches(withGroup))
        assertTrue(CourseGroupFilter.WITHOUT_GROUPS.matches(noGroup))

        assertTrue(CourseMaterialFilter.ALL.matches(0))
        assertTrue(CourseMaterialFilter.WITH_MATERIALS.matches(2))
        assertFalse(CourseMaterialFilter.WITH_MATERIALS.matches(0))
        assertTrue(CourseMaterialFilter.WITHOUT_MATERIALS.matches(0))
        assertFalse(CourseMaterialFilter.WITHOUT_MATERIALS.matches(1))
    }

    @Test
    fun `search covers name code department instructor group and schedule`() {
        val c = richCourse()

        assertTrue(courseMatchesSearch(c, "ساختمان"))
        assertTrue(courseMatchesSearch(c, "ce205"))
        assertTrue(courseMatchesSearch(c, "CE 205"))
        assertTrue(courseMatchesSearch(c, "مهندسی"))
        assertTrue(courseMatchesSearch(c, "کریمی"))
        assertTrue(courseMatchesSearch(c, "گروه ۰۱"))
        assertTrue(courseMatchesSearch(c, "يكشنبه")) // Arabic ي + Persian digits/case
        assertTrue(courseMatchesSearch(c, "10:00"))
        assertTrue(courseMatchesSearch(c, "کلاس ۱۰۱"))

        // Multi-token queries are ANDed.
        assertTrue(courseMatchesSearch(c, "کریمی ۱۰:۰۰"))
        assertFalse(courseMatchesSearch(c, "کریمی ۱۲:۰۰"))
        assertFalse(courseMatchesSearch(c, "فیزیک"))
        assertTrue(courseMatchesSearch(c, "   "))
    }

    @Test
    fun `timetable helpers read real enrollment not planner selection`() {
        val selectedOnly = richCourse(id = 1, selected = true, enrolled = false)
        val enrolledOnly = richCourse(id = 2, selected = false, enrolled = true)

        assertFalse(isCourseInTimetable(selectedOnly))
        assertTrue(isCourseInTimetable(enrolledOnly))
        assertTrue(isMyCourse(selectedOnly))
        assertTrue(isMyCourse(enrolledOnly))
    }
}
