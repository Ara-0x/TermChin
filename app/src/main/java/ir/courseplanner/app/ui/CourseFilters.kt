package ir.courseplanner.app.ui

import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.util.normalizeDigits

/**
 * Extra catalog filters for the Courses screen.
 *
 * Everything here is a pure function over plain data classes so it stays
 * unit-testable without Robolectric (see CourseFiltersTest).
 */

/**
 * Top-level scope of the Courses list. Exactly one scope is active at a time,
 * keeping the page predictable: archived courses never mix into active counts.
 */
enum class CourseStatusFilter(val titleFa: String) {
    /** The student's workspace: planner-selected or timetable-enrolled courses. */
    MY_COURSES("دروس من"),

    /** Every active course, including portal-catalog rows not added yet. */
    ALL("همه دروس"),

    /** Active courses with an enrolled group in the weekly timetable. */
    IN_TIMETABLE("در برنامه هفتگی"),

    /** Active courses without an enrolled group. */
    NOT_IN_TIMETABLE("خارج از برنامه هفتگی"),

    /** Soft-archived courses with preserved history. */
    ARCHIVED("آرشیو");

    companion object {
        val activeScopes: List<CourseStatusFilter> =
            listOf(MY_COURSES, ALL, IN_TIMETABLE, NOT_IN_TIMETABLE)
    }
}

/** Group-presence filter for the Courses list. */
enum class CourseGroupFilter(val titleFa: String) {
    ALL("همه گروه‌ها"),
    WITH_GROUPS("دارای گروه"),
    WITHOUT_GROUPS("بدون گروه");

    fun matches(course: CourseWithSections): Boolean = when (this) {
        ALL -> true
        WITH_GROUPS -> course.sections.isNotEmpty()
        WITHOUT_GROUPS -> course.sections.isEmpty()
    }
}

/** Syllabus/material availability filter for the Courses list. */
enum class CourseMaterialFilter(val titleFa: String) {
    ALL("همه جزوه‌ها"),
    WITH_MATERIALS("دارای جزوه"),
    WITHOUT_MATERIALS("بدون جزوه");

    fun matches(documentCount: Int): Boolean = when (this) {
        ALL -> true
        WITH_MATERIALS -> documentCount > 0
        WITHOUT_MATERIALS -> documentCount == 0
    }
}

/** True when any group of the course is enrolled, i.e. really in the timetable. */
fun isCourseInTimetable(course: CourseWithSections): Boolean =
    course.sections.any { it.section.isEnrolled }

/** Scope predicate over one course's archived state + real memberships. */
fun CourseStatusFilter.matches(course: CourseWithSections): Boolean {
    val archived = course.course.isArchived
    return when (this) {
        CourseStatusFilter.ARCHIVED -> archived
        CourseStatusFilter.MY_COURSES -> !archived && isMyCourse(course)
        CourseStatusFilter.ALL -> !archived
        CourseStatusFilter.IN_TIMETABLE -> !archived && isCourseInTimetable(course)
        CourseStatusFilter.NOT_IN_TIMETABLE -> !archived && !isCourseInTimetable(course)
    }
}

private fun String.courseSearchKey(): String = normalizeDigits(lowercase())
    .replace('ي', 'ی')
    .replace('ك', 'ک')
    .replace('أ', 'ا')
    .replace('إ', 'ا')
    .replace('آ', 'ا')
    .replace('ة', 'ه')
    .replace("\u200c", "")
    .replace(" ", "")

/**
 * Search across every stored field the student can see on a card: course name,
 * code, department/faculty, instructor, group code and class schedule/group
 * metadata. Multi-word queries are ANDed so "رضایی ۱۰:۰۰" matches.
 */
fun courseMatchesSearch(course: CourseWithSections, rawQuery: String): Boolean {
    val tokens = rawQuery.trim()
        .split(Regex("\\s+"))
        .map { it.courseSearchKey() }
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    val haystack = buildString {
        append(course.course.name).append(' ')
        append(course.course.code).append(' ')
        append(course.course.department).append(' ')
        append(course.course.degree.orEmpty()).append(' ')
        course.sections.forEach { sectionWithSessions ->
            val section = sectionWithSessions.section
            // «گروه ۰۱» matches like the card label, while «01» still matches alone.
            append("گروه ").append(section.sectionCode).append(' ')
            append(section.instructor).append(' ')
            append(section.examDate).append(' ')
            append(section.examStartTime).append(' ')
            append(section.examEndTime).append(' ')
            sectionWithSessions.sessions.forEach { session ->
                append(ClassSession.getDayName(session.dayOfWeek)).append(' ')
                append(session.startTime).append(' ')
                append(session.endTime).append(' ')
                append(session.location).append(' ')
                append(session.weekType.titleFa).append(' ')
            }
        }
    }.courseSearchKey()
    return tokens.all { haystack.contains(it) }
}
enum class CourseUnitsFilter(val titleFa: String) {
    ALL("همه واحدها"),
    U1("۱ واحد"),
    U2("۲ واحد"),
    U3("۳ واحد"),
    U4_PLUS("۴+ واحد");

    fun matches(credits: Int): Boolean = when (this) {
        ALL -> true
        U1 -> credits == 1
        U2 -> credits == 2
        U3 -> credits == 3
        U4_PLUS -> credits >= 4
    }
}

/** Days shown as filter chips: Sat(0) .. Thu(5). Friday has no classes. */
val FILTERABLE_DAYS: List<Int> = listOf(0, 1, 2, 3, 4, 5)

/**
 * Degree-level filter. Portal values look like "کاردانی پیوسته", "کارشناسی",
 * "کارشناسی ناپیوسته", "کارشناسی ارشد".
 *
 * Safety rule: courses with an unknown degree (pre-migration rows, manual or
 * JSON entries) are NEVER hidden by this filter — a filter must not make
 * existing user data disappear.
 */
enum class CourseDegreeFilter(val titleFa: String) {
    ALL("همه مقاطع"),
    KARDANI("کاردانی"),
    KARSHENASI("کارشناسی"),
    ARSHAD("کارشناسی ارشد");

    fun matches(degree: String?): Boolean {
        val d = degree.orEmpty().trim()
        if (d.isEmpty()) return true
        return when (this) {
            ALL -> true
            ARSHAD -> d.contains("ارشد")
            KARDANI -> d.contains("کاردانی")
            // Exclude ارشد explicitly so the two levels stay separated.
            KARSHENASI -> d.contains("کارشناسی") && !d.contains("ارشد")
        }
    }
}

/** True when any group of the course meets on [dayOfWeek]. */
fun courseHasSessionOnDay(course: CourseWithSections, dayOfWeek: Int): Boolean =
    course.sections.any { section -> section.sessions.any { it.dayOfWeek == dayOfWeek } }

/** True when at least one group has real class time (excludes projects/internships). */
fun courseHasAnySession(course: CourseWithSections): Boolean =
    course.sections.any { it.sessions.isNotEmpty() }

/** True when the course is part of "my courses" (generator target or enrolled). */
fun isMyCourse(course: CourseWithSections): Boolean =
    course.course.isSelectedForGeneration ||
        course.sections.any { it.section.isEnrolled }
