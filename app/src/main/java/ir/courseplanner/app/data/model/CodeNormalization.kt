package ir.courseplanner.app.data.model

import ir.courseplanner.app.util.normalizeDigits
import java.util.Locale

/**
 * Canonical form of a course/section code.
 *
 * Every uniqueness check (`CourseRepository`) and every UI pre-check must use
 * this single definition, so that " math101 ", "MATH101", "Math101", "CE 205"
 * and their Persian-digit forms are the same code. Without it, the app happily
 * stored two rows for one course simply because of a stray space, a lower-case
 * letter or a Persian digit.
 *
 * NOTE: the *stored* value keeps the user's casing (only trimmed); only the
 * comparison is case/space/digit insensitive. Portal codes are numeric, so this
 * never changes how a re-import matches its own courses.
 */
fun normalizeCode(raw: String): String = normalizeDigits(raw)
    .trim()
    .filterNot { it.isWhitespace() }
    .uppercase(Locale.ROOT)
