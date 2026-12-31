package ir.courseplanner.app.data.backup

import ir.courseplanner.app.data.local.PlannerConstraintsJson
import ir.courseplanner.app.data.model.AcademicTerm
import ir.courseplanner.app.data.model.AcademicTermWithCourses
import ir.courseplanner.app.data.model.ArchivedClassSession
import ir.courseplanner.app.data.model.ArchivedCourse
import ir.courseplanner.app.data.model.ArchivedCourseWithSessions
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.data.model.TermCourseStatus
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REMINDER_TIME_MINUTES
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
import ir.courseplanner.app.data.preferences.DEFAULT_QUIET_HOURS_END_MINUTES
import ir.courseplanner.app.data.preferences.DEFAULT_QUIET_HOURS_START_MINUTES
import ir.courseplanner.app.data.preferences.normalizeExamRegistrationThreshold
import ir.courseplanner.app.data.preferences.normalizeExamViewMode
import ir.courseplanner.app.data.preferences.normalizeMinutesOfDay
import ir.courseplanner.app.data.preferences.normalizeReminderLeadMinutes
import ir.courseplanner.app.data.preferences.normalizeSemesterWeeks
import ir.courseplanner.app.engine.PlannerConstraints
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Reads and writes the full TermChin backup archive (a single ZIP file).
 *
 * Layout:
 * - `manifest.json` — format marker, version, creation time, counts;
 * - `data.json` — every Room table (courses, groups, sessions, documents,
 *   passed courses, attendance, finished-term archives) with original ids so
 *   references can be remapped on restore;
 * - `preferences.json` — every user preference;
 * - `attachments/<documentId>` — raw bytes of attached files when readable.
 *
 * The codec is pure JVM (no Android file APIs) so it can be round-trip tested
 * without a device. Attachments are supplied/collected through callbacks; the
 * Android side lives in [BackupAttachmentStore].
 */
object BackupCodec {

    const val FORMAT = "termchin-backup"
    const val VERSION = 1

    /**
     * Payload schema version (separate from the archive container [VERSION]):
     * 1 = tables + preferences; 2 adds `plannerConstraints` to data.json;
     * 3 adds `exams` and the exam reminder preferences. Older archives without
     * those keys still parse with empty exams/default preferences.
     */
    const val SCHEMA_VERSION = 3

    const val MANIFEST_ENTRY = "manifest.json"
    const val DATA_ENTRY = "data.json"
    const val PREFERENCES_ENTRY = "preferences.json"
    const val ATTACHMENTS_PREFIX = "attachments/"

    /** Hard safety caps so a malformed/zip-bomb archive cannot exhaust memory. */
    const val MAX_ENTRY_BYTES: Long = 32L * 1024 * 1024
    const val MAX_ATTACHMENT_BYTES: Long = 64L * 1024 * 1024
    const val MAX_TOTAL_UNCOMPRESSED_BYTES: Long = 160L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 2_000

    // ------------------------------------------------------------------ write

    /**
     * Writes a complete backup ZIP to [output]. The archive is finished but
     * the stream is NOT closed (the caller owns it and should use `use`). An
     * unreadable attachment is skipped instead of failing the whole backup;
     * its document metadata is still preserved in `data.json`.
     */
    fun write(
        output: OutputStream,
        data: BackupData,
        preferences: UserPreferences,
        appVersion: String,
        databaseVersion: Int,
        createdAtEpochMillis: Long = System.currentTimeMillis(),
        readAttachment: (CourseDocument) -> ByteArray? = { null }
    ): BackupManifest {
        val attachedDocumentIds = mutableSetOf<Long>()
        val zip = ZipOutputStream(output)
        for (doc in data.documents) {
            val bytes = try {
                readAttachment(doc)
            } catch (_: Exception) {
                null
            } ?: continue
            if (bytes.isEmpty() || bytes.size.toLong() > MAX_ATTACHMENT_BYTES) continue
            zip.putNextEntry(ZipEntry(attachmentEntryName(doc.id)))
            zip.write(bytes)
            zip.closeEntry()
            attachedDocumentIds.add(doc.id)
        }

        val dataJson = serializeData(data, attachedDocumentIds)
        writeEntry(zip, DATA_ENTRY, dataJson.toString(2))
        writeEntry(zip, PREFERENCES_ENTRY, serializePreferences(preferences).toString(2))

        val counts = computeCounts(data, attachedDocumentIds.size)
        val manifest = BackupManifest(
            format = FORMAT,
            version = VERSION,
            schemaVersion = SCHEMA_VERSION,
            createdAtEpochMillis = createdAtEpochMillis,
            appVersion = appVersion,
            databaseVersion = databaseVersion,
            counts = counts
        )
        writeEntry(zip, MANIFEST_ENTRY, serializeManifest(manifest).toString(2))
        zip.finish()
        zip.flush()
        return manifest
    }

    // ------------------------------------------------------------------- read

    fun read(input: InputStream): BackupReadResult {
        return try {
            val entries = readEntries(input)
            val manifestJson = entries.singleOrNull(MANIFEST_ENTRY)
                ?: return BackupReadResult.Failure("این فایل ZIP، پشتیبان TermChin نیست (manifest.json پیدا نشد).")
            val dataJson = entries.singleOrNull(DATA_ENTRY)
                ?: return BackupReadResult.Failure("فایل پشتیبان ناقص است (data.json پیدا نشد).")
            val preferencesJson = entries.singleOrNull(PREFERENCES_ENTRY)
                ?: return BackupReadResult.Failure("فایل پشتیبان ناقص است (preferences.json پیدا نشد).")

            val manifest = parseManifest(JSONObject(manifestJson))
            val data = parseData(JSONObject(dataJson))
            val preferences = parsePreferences(JSONObject(preferencesJson))
            val attachments = entries.attachments
            val documentIds = data.documents.mapTo(mutableSetOf()) { it.id }
            val orphanAttachmentId = attachments.keys.firstOrNull { it !in documentIds }
            if (orphanAttachmentId != null) {
                throw BackupFormatException("پیوست بدون سند در پشتیبان پیدا شد: $orphanAttachmentId")
            }

            // Recompute counts from the real payload: the manifest is metadata,
            // never the source of truth for what will be restored.
            val verifiedManifest = manifest.copy(counts = computeCounts(data, attachments.size))
            BackupReadResult.Success(
                BackupArchive(
                    manifest = verifiedManifest,
                    data = data,
                    preferences = preferences,
                    attachments = attachments
                )
            )
        } catch (e: BackupFormatException) {
            BackupReadResult.Failure(e.message ?: "فایل پشتیبان نامعتبر است.")
        } catch (e: Exception) {
            BackupReadResult.Failure("فایل انتخاب‌شده یک آرشیو ZIP معتبر یا پشتیبان TermChin نیست: ${e.localizedMessage}")
        }
    }

    private class ZipEntries(
        val values: Map<String, String>,
        val attachments: Map<Long, ByteArray>
    ) {
        fun singleOrNull(name: String): String? = values[name]
    }

    private fun readEntries(input: InputStream): ZipEntries {
        val zip = ZipInputStream(input)
        val values = mutableMapOf<String, String>()
        val attachments = mutableMapOf<Long, ByteArray>()
        val seenNames = mutableSetOf<String>()
        val tracker = SizeTracker()
        var entryCount = 0

        while (true) {
            val entry = zip.nextEntry ?: break
            entryCount++
            if (entryCount > MAX_ZIP_ENTRIES) {
                throw BackupFormatException("تعداد فایل‌های داخل آرشیو بیش از حد مجاز است.")
            }
            if (entry.isDirectory) {
                zip.closeEntry()
                continue
            }
            val name = entry.name
            if (!seenNames.add(name)) {
                throw BackupFormatException("آرشیو پشتیبان شامل فایل تکراری است: $name")
            }
            if (name == MANIFEST_ENTRY || name == DATA_ENTRY || name == PREFERENCES_ENTRY) {
                val bytes = readEntryBytes(zip, MAX_ENTRY_BYTES, tracker)
                values[name] = bytes.toString(Charsets.UTF_8)
            } else if (name.startsWith(ATTACHMENTS_PREFIX)) {
                val id = name.removePrefix(ATTACHMENTS_PREFIX).toLongOrNull()
                    ?: throw BackupFormatException("نام فایل پیوست در آرشیو نامعتبر است: $name")
                if (id <= 0L) throw BackupFormatException("شناسه فایل پیوست نامعتبر است: $name")
                val bytes = readEntryBytes(zip, MAX_ATTACHMENT_BYTES, tracker)
                if (attachments.containsKey(id)) {
                    throw BackupFormatException("فایل پیوست تکراری برای سند $id پیدا شد.")
                }
                attachments[id] = bytes
            } else {
                // Unknown extra entries are ignored, but still bounded against
                // decompression bombs before moving on.
                drainEntry(zip, tracker)
            }
            zip.closeEntry()
        }
        return ZipEntries(values, attachments)
    }

    private class SizeTracker {
        var total: Long = 0L
        fun account(bytes: Int, maxTotal: Long) {
            total += bytes
            if (total > maxTotal) {
                throw BackupFormatException("حجم محتوای فایل پشتیبان بیش از حد مجاز است.")
            }
        }
    }

    private fun readEntryBytes(
        zip: ZipInputStream,
        maxBytes: Long,
        tracker: SizeTracker
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var entryBytes = 0L
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            entryBytes += read
            if (entryBytes > maxBytes) {
                throw BackupFormatException("یکی از فایل‌های پشتیبان بیش از حد مجاز بزرگ است.")
            }
            tracker.account(read, MAX_TOTAL_UNCOMPRESSED_BYTES)
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun drainEntry(zip: ZipInputStream, tracker: SizeTracker) {
        val buffer = ByteArray(8192)
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            tracker.account(read, MAX_TOTAL_UNCOMPRESSED_BYTES)
        }
    }

    // --------------------------------------------------------------- manifest

    private fun serializeManifest(manifest: BackupManifest): JSONObject {
        val root = JSONObject()
        root.put("format", manifest.format)
        root.put("version", manifest.version)
        root.put("schemaVersion", manifest.schemaVersion)
        root.put("createdAtEpochMillis", manifest.createdAtEpochMillis)
        root.put("appVersion", manifest.appVersion)
        root.put("databaseVersion", manifest.databaseVersion)
        val counts = JSONObject()
        counts.put("courses", manifest.counts.courses)
        counts.put("sections", manifest.counts.sections)
        counts.put("sessions", manifest.counts.sessions)
        counts.put("documents", manifest.counts.documents)
        counts.put("attachments", manifest.counts.attachments)
        counts.put("passedCourses", manifest.counts.passedCourses)
        counts.put("attendanceRecords", manifest.counts.attendanceRecords)
        counts.put("academicTerms", manifest.counts.academicTerms)
        counts.put("archivedCourses", manifest.counts.archivedCourses)
        counts.put("exams", manifest.counts.exams)
        root.put("counts", counts)
        return root
    }

    private fun parseManifest(root: JSONObject): BackupManifest {
        val format = root.optStringOrEmpty("format")
        if (format != FORMAT) {
            throw BackupFormatException("این فایل، پشتیبان معتبر TermChin نیست.")
        }
        val version = root.optInt("version", 0)
        if (version < 1) {
            throw BackupFormatException("نسخهٔ فایل پشتیبان نامعتبر است.")
        }
        if (version > VERSION) {
            throw BackupFormatException(
                "این پشتیبان با نسخهٔ جدیدتری از برنامه ساخته شده است؛ ابتدا برنامه را به‌روزرسانی کنید."
            )
        }
        val schemaVersion = if (root.has("schemaVersion") && !root.isNull("schemaVersion")) {
            root.optInt("schemaVersion", 0)
        } else {
            1
        }
        if (schemaVersion < 1) {
            throw BackupFormatException("نسخهٔ ساختار داده‌های پشتیبان نامعتبر است.")
        }
        if (schemaVersion > SCHEMA_VERSION) {
            throw BackupFormatException(
                "ساختار این پشتیبان با نسخهٔ جدیدتری از برنامه ساخته شده است؛ ابتدا برنامه را به‌روزرسانی کنید."
            )
        }
        return BackupManifest(
            format = format,
            version = version,
            schemaVersion = schemaVersion,
            createdAtEpochMillis = root.optLong("createdAtEpochMillis", 0L),
            appVersion = root.optStringOrEmpty("appVersion"),
            databaseVersion = root.optInt("databaseVersion", 0)
        )
    }

    private fun computeCounts(data: BackupData, attachments: Int): BackupCounts {
        var sections = 0
        var sessions = 0
        for (course in data.courses) {
            sections += course.sections.size
            sessions += course.sections.sumOf { it.sessions.size }
        }
        var archivedCourses = 0
        for (term in data.academicTerms) {
            archivedCourses += term.courses.size
        }
        return BackupCounts(
            courses = data.courses.size,
            sections = sections,
            sessions = sessions,
            documents = data.documents.size,
            attachments = attachments,
            passedCourses = data.passedCourses.size,
            attendanceRecords = data.attendanceRecords.size,
            academicTerms = data.academicTerms.size,
            archivedCourses = archivedCourses,
            exams = data.exams.size
        )
    }

    // ------------------------------------------------------------------- data

    private fun serializeData(data: BackupData, attachedDocumentIds: Set<Long>): JSONObject {
        val root = JSONObject()

        val coursesArray = JSONArray()
        for (cws in data.courses) {
            val course = cws.course
            val cObj = JSONObject()
            cObj.put("id", course.id)
            cObj.put("code", course.code)
            cObj.put("name", course.name)
            cObj.put("department", course.department)
            cObj.put("credits", course.credits)
            cObj.put("isSelectedForGeneration", course.isSelectedForGeneration)
            putNullable(cObj, "degree", course.degree)
            cObj.put("isArchived", course.isArchived)

            val sectionsArray = JSONArray()
            for (sectionWithSessions in cws.sections) {
                val section = sectionWithSessions.section
                val sObj = JSONObject()
                sObj.put("id", section.id)
                sObj.put("sectionCode", section.sectionCode)
                sObj.put("instructor", section.instructor)
                sObj.put("capacity", section.capacity)
                sObj.put("examDate", section.examDate)
                sObj.put("examStartTime", section.examStartTime)
                sObj.put("examEndTime", section.examEndTime)
                sObj.put("isEnrolled", section.isEnrolled)

                val sessionsArray = JSONArray()
                for (session in sectionWithSessions.sessions) {
                    val sess = JSONObject()
                    sess.put("id", session.id)
                    sess.put("dayOfWeek", session.dayOfWeek)
                    sess.put("startTime", session.startTime)
                    sess.put("endTime", session.endTime)
                    sess.put("location", session.location)
                    sess.put("weekType", session.weekType.name)
                    sessionsArray.put(sess)
                }
                sObj.put("sessions", sessionsArray)
                sectionsArray.put(sObj)
            }
            cObj.put("sections", sectionsArray)
            coursesArray.put(cObj)
        }
        root.put("courses", coursesArray)

        val documentsArray = JSONArray()
        for (doc in data.documents) {
            val dObj = JSONObject()
            dObj.put("id", doc.id)
            dObj.put("courseId", doc.courseId)
            dObj.put("title", doc.title)
            dObj.put("category", doc.category.name)
            dObj.put("contentNotes", doc.contentNotes)
            putNullable(dObj, "fileUri", doc.fileUri)
            putNullable(dObj, "fileName", doc.fileName)
            dObj.put("fileSizeBytes", doc.fileSizeBytes)
            dObj.put("isBookmarked", doc.isBookmarked)
            dObj.put("createdAt", doc.createdAt)
            dObj.put("hasAttachment", doc.id in attachedDocumentIds)
            documentsArray.put(dObj)
        }
        root.put("documents", documentsArray)

        val passedArray = JSONArray()
        for (passed in data.passedCourses) {
            val pObj = JSONObject()
            pObj.put("id", passed.id)
            pObj.put("code", passed.code)
            pObj.put("name", passed.name)
            pObj.put("credits", passed.credits)
            putNullable(pObj, "grade", passed.grade)
            putNullable(pObj, "termLabel", passed.termLabel)
            pObj.put("note", passed.note)
            pObj.put("recordedAt", passed.recordedAt)
            passedArray.put(pObj)
        }
        root.put("passedCourses", passedArray)

        val attendanceArray = JSONArray()
        for (record in data.attendanceRecords) {
            val aObj = JSONObject()
            aObj.put("id", record.id)
            aObj.put("sectionId", record.sectionId)
            aObj.put("dateEpochDay", record.dateEpochDay)
            aObj.put("startTime", record.startTime)
            aObj.put("endTime", record.endTime)
            aObj.put("status", record.status.name)
            aObj.put("note", record.note)
            aObj.put("updatedAt", record.updatedAt)
            aObj.put("createdAt", record.createdAt)
            attendanceArray.put(aObj)
        }
        root.put("attendanceRecords", attendanceArray)

        val sessionStateArray = JSONArray()
        for (state in data.attendanceSessionStates) {
            val sObj = JSONObject()
            sObj.put("id", state.id)
            sObj.put("sectionId", state.sectionId)
            sObj.put("dateEpochDay", state.dateEpochDay)
            sObj.put("startTime", state.startTime)
            sObj.put("endTime", state.endTime)
            sObj.put("isCancelled", state.isCancelled)
            sObj.put("note", state.note)
            sObj.put("updatedAt", state.updatedAt)
            sessionStateArray.put(sObj)
        }
        root.put("attendanceSessionStates", sessionStateArray)

        val policyArray = JSONArray()
        for (policy in data.attendancePolicies) {
            val pObj = JSONObject()
            pObj.put("courseId", policy.courseId)
            if (policy.absenceLimit == null) pObj.put("absenceLimit", JSONObject.NULL)
            else pObj.put("absenceLimit", policy.absenceLimit)
            if (policy.lateCountsAsPresent == null) pObj.put("lateCountsAsPresent", JSONObject.NULL)
            else pObj.put("lateCountsAsPresent", policy.lateCountsAsPresent)
            if (policy.excusedCountsAsAbsence == null) pObj.put("excusedCountsAsAbsence", JSONObject.NULL)
            else pObj.put("excusedCountsAsAbsence", policy.excusedCountsAsAbsence)
            pObj.put("updatedAt", policy.updatedAt)
            policyArray.put(pObj)
        }
        root.put("attendancePolicies", policyArray)

        val termsArray = JSONArray()
        for (termWithCourses in data.academicTerms) {
            val term = termWithCourses.term
            val tObj = JSONObject()
            tObj.put("id", term.id)
            tObj.put("name", term.name)
            if (term.startEpochDay == null) {
                tObj.put("startEpochDay", JSONObject.NULL)
            } else {
                tObj.put("startEpochDay", term.startEpochDay)
            }
            tObj.put("endEpochDay", term.endEpochDay)
            tObj.put("endedAt", term.endedAt)
            tObj.put("note", term.note)

            val archivedArray = JSONArray()
            for (archivedWithSessions in termWithCourses.courses) {
                val archived = archivedWithSessions.course
                val acObj = JSONObject()
                acObj.put("id", archived.id)
                acObj.put("courseId", archived.courseId)
                acObj.put("code", archived.code)
                acObj.put("name", archived.name)
                acObj.put("credits", archived.credits)
                acObj.put("department", archived.department)
                acObj.put("sectionCode", archived.sectionCode)
                acObj.put("instructor", archived.instructor)
                acObj.put("status", archived.status.name)
                putNullable(acObj, "grade", archived.grade)
                acObj.put("attendancePresent", archived.attendancePresent)
                acObj.put("attendanceAbsent", archived.attendanceAbsent)
                acObj.put("attendanceLate", archived.attendanceLate)
                acObj.put("attendanceExcused", archived.attendanceExcused)
                acObj.put("archivedAt", archived.archivedAt)

                val sessionsArray = JSONArray()
                for (session in archivedWithSessions.sessions) {
                    val sObj = JSONObject()
                    sObj.put("id", session.id)
                    sObj.put("dayOfWeek", session.dayOfWeek)
                    sObj.put("startTime", session.startTime)
                    sObj.put("endTime", session.endTime)
                    sObj.put("location", session.location)
                    sObj.put("weekType", session.weekType.name)
                    sessionsArray.put(sObj)
                }
                acObj.put("sessions", sessionsArray)
                archivedArray.put(acObj)
            }
            tObj.put("courses", archivedArray)
            termsArray.put(tObj)
        }
        root.put("academicTerms", termsArray)

        val examsArray = JSONArray()
        for (exam in data.exams) {
            val eObj = JSONObject()
            eObj.put("id", exam.id)
            eObj.put("courseId", exam.courseId)
            eObj.put("examType", exam.examType.name)
            eObj.put("examDateEpochDay", exam.examDateEpochDay)
            eObj.put("examTime", exam.examTime)
            eObj.put("location", exam.location)
            eObj.put("notes", exam.notes)
            eObj.put("remind7Days", exam.remind7Days)
            eObj.put("remind3Days", exam.remind3Days)
            eObj.put("remind1Day", exam.remind1Day)
            eObj.put("createdAt", exam.createdAt)
            eObj.put("updatedAt", exam.updatedAt)
            examsArray.put(eObj)
        }
        root.put("exams", examsArray)
        root.put("plannerConstraints", PlannerConstraintsJson.toJson(data.plannerConstraints))
        return root
    }

    private fun parseData(root: JSONObject): BackupData {
        val courses = mutableListOf<CourseWithSections>()
        val courseIds = mutableSetOf<Long>()
        val sectionIds = mutableSetOf<Long>()

        val coursesArray = root.arrayOrEmpty("courses")
        for (i in 0 until coursesArray.length()) {
            val cObj = coursesArray.objectAt(i, "دروس")
            val courseId = cObj.requirePositiveId("id", "درس ردیف ${i + 1}")
            if (!courseIds.add(courseId)) {
                throw BackupFormatException("شناسهٔ درس تکراری در پشتیبان: $courseId")
            }
            val course = Course(
                id = courseId,
                code = cObj.optStringOrEmpty("code"),
                name = cObj.optStringOrEmpty("name"),
                department = cObj.optStringOrEmpty("department"),
                credits = cObj.optInt("credits", 3),
                isSelectedForGeneration = cObj.optBoolean("isSelectedForGeneration", false),
                degree = cObj.optNullableString("degree")?.ifBlank { null },
                // Backups written before database v9 had no isArchived field;
                // every pre-v9 course was active, so false is the safe default.
                isArchived = cObj.optBoolean("isArchived", false)
            )

            val sections = mutableListOf<SectionWithSessions>()
            val sectionsArray = cObj.arrayOrEmpty("sections")
            for (j in 0 until sectionsArray.length()) {
                val sObj = sectionsArray.objectAt(j, "گروه‌های درس ${course.code.ifBlank { courseId.toString() }}")
                val sectionId = sObj.requirePositiveId("id", "گروه ردیف ${j + 1}")
                if (!sectionIds.add(sectionId)) {
                    throw BackupFormatException("شناسهٔ گروه تکراری در پشتیبان: $sectionId")
                }
                val section = CourseSection(
                    id = sectionId,
                    courseId = courseId,
                    sectionCode = sObj.optStringOrEmpty("sectionCode"),
                    instructor = sObj.optStringOrEmpty("instructor"),
                    capacity = sObj.optInt("capacity", 40),
                    examDate = sObj.optStringOrEmpty("examDate"),
                    examStartTime = sObj.optStringOrEmpty("examStartTime"),
                    examEndTime = sObj.optStringOrEmpty("examEndTime"),
                    isEnrolled = sObj.optBoolean("isEnrolled", false)
                )

                val sessions = mutableListOf<ClassSession>()
                val sessionsArray = sObj.arrayOrEmpty("sessions")
                for (k in 0 until sessionsArray.length()) {
                    val sessObj = sessionsArray.objectAt(k, "جلسات گروه ${section.sectionCode}")
                    sessions.add(
                        ClassSession(
                            id = sessObj.optLong("id", 0L),
                            sectionId = sectionId,
                            dayOfWeek = sessObj.optInt("dayOfWeek", 0),
                            startTime = sessObj.optStringOrEmpty("startTime"),
                            endTime = sessObj.optStringOrEmpty("endTime"),
                            location = sessObj.optStringOrEmpty("location"),
                            weekType = sessObj.parseWeekType()
                        )
                    )
                }
                sections.add(SectionWithSessions(section = section, sessions = sessions))
            }
            courses.add(CourseWithSections(course = course, sections = sections))
        }

        val documents = mutableListOf<CourseDocument>()
        val documentIds = mutableSetOf<Long>()
        val documentsArray = root.arrayOrEmpty("documents")
        for (i in 0 until documentsArray.length()) {
            val dObj = documentsArray.objectAt(i, "جزوات")
            val id = dObj.requirePositiveId("id", "جزوه ردیف ${i + 1}")
            if (!documentIds.add(id)) {
                throw BackupFormatException("شناسهٔ جزوه تکراری در پشتیبان: $id")
            }
            val courseId = dObj.optLong("courseId", 0L)
            if (courseId !in courseIds) {
                throw BackupFormatException("جزوهٔ «${dObj.optStringOrEmpty("title")}» به درسی اشاره دارد که در پشتیبان نیست.")
            }
            documents.add(
                CourseDocument(
                    id = id,
                    courseId = courseId,
                    title = dObj.optStringOrEmpty("title"),
                    category = dObj.parseEnum("category", "دستهٔ جزوه", DocumentCategory.PAMPHLET),
                    contentNotes = dObj.optStringOrEmpty("contentNotes"),
                    fileUri = dObj.optNullableString("fileUri"),
                    fileName = dObj.optNullableString("fileName"),
                    fileSizeBytes = dObj.optLong("fileSizeBytes", 0L),
                    isBookmarked = dObj.optBoolean("isBookmarked", false),
                    createdAt = dObj.optLong("createdAt", 0L)
                )
            )
        }

        val passedCourses = mutableListOf<PassedCourse>()
        val passedArray = root.arrayOrEmpty("passedCourses")
        for (i in 0 until passedArray.length()) {
            val pObj = passedArray.objectAt(i, "دروس پاس‌شده")
            passedCourses.add(
                PassedCourse(
                    id = pObj.optLong("id", 0L),
                    code = pObj.optStringOrEmpty("code"),
                    name = pObj.optStringOrEmpty("name"),
                    credits = pObj.optInt("credits", 3),
                    grade = pObj.optNullableString("grade"),
                    termLabel = pObj.optNullableString("termLabel"),
                    note = pObj.optStringOrEmpty("note"),
                    recordedAt = pObj.optLong("recordedAt", 0L)
                )
            )
        }

        val attendanceRecords = mutableListOf<AttendanceRecord>()
        val attendanceArray = root.arrayOrEmpty("attendanceRecords")
        for (i in 0 until attendanceArray.length()) {
            val aObj = attendanceArray.objectAt(i, "حضور و غیاب")
            val sectionId = aObj.optLong("sectionId", 0L)
            if (sectionId !in sectionIds) {
                throw BackupFormatException("رکورد حضور و غیاب به گروهی اشاره دارد که در پشتیبان نیست.")
            }
            attendanceRecords.add(
                AttendanceRecord(
                    id = aObj.optLong("id", 0L),
                    sectionId = sectionId,
                    dateEpochDay = aObj.optLong("dateEpochDay", 0L),
                    startTime = aObj.optStringOrEmpty("startTime"),
                    endTime = aObj.optStringOrEmpty("endTime"),
                    status = aObj.parseEnum("status", "وضعیت حضور و غیاب", AttendanceStatus.PRESENT),
                    note = aObj.optStringOrEmpty("note"),
                    updatedAt = aObj.optLong("updatedAt", 0L),
                    // Backups written before database v8 had no createdAt field;
                    // fall back to updatedAt so their audit time is preserved.
                    createdAt = if (aObj.has("createdAt") && !aObj.isNull("createdAt")) {
                        aObj.optLong("createdAt", 0L)
                    } else {
                        aObj.optLong("updatedAt", 0L)
                    }
                )
            )
        }

        val attendanceSessionStates = mutableListOf<AttendanceSessionOverride>()
        val sessionStateArray = root.arrayOrEmpty("attendanceSessionStates")
        for (i in 0 until sessionStateArray.length()) {
            val sObj = sessionStateArray.objectAt(i, "وضعیت جلسه")
            val sectionId = sObj.optLong("sectionId", 0L)
            if (sectionId !in sectionIds) {
                throw BackupFormatException("وضعیت جلسه به گروهی اشاره دارد که در پشتیبان نیست.")
            }
            attendanceSessionStates.add(
                AttendanceSessionOverride(
                    id = sObj.optLong("id", 0L),
                    sectionId = sectionId,
                    dateEpochDay = sObj.optLong("dateEpochDay", 0L),
                    startTime = sObj.optStringOrEmpty("startTime"),
                    endTime = sObj.optStringOrEmpty("endTime"),
                    isCancelled = sObj.optBoolean("isCancelled", false),
                    note = sObj.optStringOrEmpty("note"),
                    updatedAt = sObj.optLong("updatedAt", 0L)
                )
            )
        }

        val attendancePolicies = mutableListOf<AttendancePolicyEntity>()
        val policyArray = root.arrayOrEmpty("attendancePolicies")
        for (i in 0 until policyArray.length()) {
            val pObj = policyArray.objectAt(i, "سیاست حضور و غیاب")
            val courseId = pObj.optLong("courseId", 0L)
            if (courseId !in courseIds) {
                throw BackupFormatException("سیاست حضور و غیاب به درسی اشاره دارد که در پشتیبان نیست.")
            }
            attendancePolicies.add(
                AttendancePolicyEntity(
                    courseId = courseId,
                    absenceLimit = pObj.optNullableInt("absenceLimit"),
                    lateCountsAsPresent = pObj.optNullableBoolean("lateCountsAsPresent"),
                    excusedCountsAsAbsence = pObj.optNullableBoolean("excusedCountsAsAbsence"),
                    updatedAt = pObj.optLong("updatedAt", 0L)
                )
            )
        }

        val academicTerms = mutableListOf<AcademicTermWithCourses>()
        val termsArray = root.arrayOrEmpty("academicTerms")
        for (i in 0 until termsArray.length()) {
            val tObj = termsArray.objectAt(i, "ترم‌های پایان‌یافته")
            val termId = tObj.optLong("id", 0L)
            val term = AcademicTerm(
                id = termId,
                name = tObj.optStringOrEmpty("name"),
                startEpochDay = tObj.optNullableLong("startEpochDay"),
                endEpochDay = tObj.optLong("endEpochDay", 0L),
                endedAt = tObj.optLong("endedAt", 0L),
                note = tObj.optStringOrEmpty("note")
            )
            val archivedCourses = mutableListOf<ArchivedCourseWithSessions>()
            val archivedArray = tObj.arrayOrEmpty("courses")
            for (j in 0 until archivedArray.length()) {
                val acObj = archivedArray.objectAt(j, "دروس ترم پایان‌یافته")
                val archivedCourseId = acObj.optLong("id", 0L)
                val archived = ArchivedCourse(
                    id = archivedCourseId,
                    termId = termId,
                    courseId = acObj.optLong("courseId", 0L),
                    code = acObj.optStringOrEmpty("code"),
                    name = acObj.optStringOrEmpty("name"),
                    credits = acObj.optInt("credits", 3),
                    department = acObj.optStringOrEmpty("department"),
                    sectionCode = acObj.optStringOrEmpty("sectionCode"),
                    instructor = acObj.optStringOrEmpty("instructor"),
                    status = acObj.parseEnum("status", "وضعیت درس ترم", TermCourseStatus.INCOMPLETE),
                    grade = acObj.optNullableString("grade"),
                    attendancePresent = acObj.optInt("attendancePresent", 0),
                    attendanceAbsent = acObj.optInt("attendanceAbsent", 0),
                    attendanceLate = acObj.optInt("attendanceLate", 0),
                    attendanceExcused = acObj.optInt("attendanceExcused", 0),
                    archivedAt = acObj.optLong("archivedAt", 0L)
                )
                val sessions = mutableListOf<ArchivedClassSession>()
                val sessionsArray = acObj.arrayOrEmpty("sessions")
                for (k in 0 until sessionsArray.length()) {
                    val sObj = sessionsArray.objectAt(k, "جلسات ترم پایان‌یافته")
                    sessions.add(
                        ArchivedClassSession(
                            id = sObj.optLong("id", 0L),
                            archivedCourseId = archivedCourseId,
                            dayOfWeek = sObj.optInt("dayOfWeek", 0),
                            startTime = sObj.optStringOrEmpty("startTime"),
                            endTime = sObj.optStringOrEmpty("endTime"),
                            location = sObj.optStringOrEmpty("location"),
                            weekType = sObj.parseWeekType()
                        )
                    )
                }
                archivedCourses.add(
                    ArchivedCourseWithSessions(course = archived, sessions = sessions)
                )
            }
            academicTerms.add(
                AcademicTermWithCourses(term = term, courses = archivedCourses)
            )
        }

        val exams = mutableListOf<Exam>()
        val examIds = mutableSetOf<Long>()
        val examsArray = root.arrayOrEmpty("exams")
        for (i in 0 until examsArray.length()) {
            val eObj = examsArray.objectAt(i, "امتحان‌ها")
            val id = eObj.requirePositiveId("id", "امتحان ردیف ${i + 1}")
            if (!examIds.add(id)) {
                throw BackupFormatException("شناسهٔ امتحان تکراری در پشتیبان: $id")
            }
            val courseId = eObj.optLong("courseId", 0L)
            if (courseId !in courseIds) {
                throw BackupFormatException("امتحان به درسی اشاره دارد که در پشتیبان نیست.")
            }
            val examDate = eObj.optLong("examDateEpochDay", 0L)
            if (examDate <= 0L) {
                throw BackupFormatException("تاریخ یکی از امتحان‌های پشتیبان نامعتبر است.")
            }
            exams.add(
                Exam(
                    id = id,
                    courseId = courseId,
                    examType = eObj.parseEnum("examType", "نوع امتحان", ExamType.FINAL),
                    examDateEpochDay = examDate,
                    examTime = eObj.optStringOrEmpty("examTime"),
                    location = eObj.optStringOrEmpty("location"),
                    notes = eObj.optStringOrEmpty("notes"),
                    remind7Days = eObj.optBoolean("remind7Days", true),
                    remind3Days = eObj.optBoolean("remind3Days", true),
                    remind1Day = eObj.optBoolean("remind1Day", true),
                    createdAt = eObj.optLong("createdAt", 0L),
                    updatedAt = eObj.optLong("updatedAt", 0L)
                )
            )
        }

        val plannerConstraints = if (root.has("plannerConstraints") && !root.isNull("plannerConstraints")) {
            val constraintsObj = root.optJSONObject("plannerConstraints")
                ?: throw BackupFormatException("ساختار فایل پشتیبان نامعتبر است: فیلد «plannerConstraints» باید شیء باشد.")
            PlannerConstraintsJson.fromJson(constraintsObj)
        } else {
            // Backups written before schemaVersion 2 have no constraints:
            // import them with an empty constraint set, never reject them.
            PlannerConstraints.EMPTY
        }

        return BackupData(
            courses = courses,
            documents = documents,
            passedCourses = passedCourses,
            attendanceRecords = attendanceRecords,
            attendanceSessionStates = attendanceSessionStates,
            attendancePolicies = attendancePolicies,
            academicTerms = academicTerms,
            plannerConstraints = plannerConstraints,
            exams = exams
        )
    }

    // ------------------------------------------------------------ preferences

    private fun serializePreferences(preferences: UserPreferences): JSONObject {
        val root = JSONObject()
        root.put("theme", preferences.theme.id)
        root.put("themeMode", preferences.themeMode.id)
        root.put("studentName", preferences.studentName)
        root.put("major", preferences.major)
        root.put("semesterName", preferences.semesterName)
        root.put("creditTarget", preferences.creditTarget)
        root.put("showThursday", preferences.showThursday)
        root.put("timetableDensity", preferences.timetableDensity.id)
        if (preferences.semesterStartEpochDay == null) {
            root.put("semesterStartEpochDay", JSONObject.NULL)
        } else {
            root.put("semesterStartEpochDay", preferences.semesterStartEpochDay)
        }
        root.put("firstWeekIsOdd", preferences.firstWeekIsOdd)
        root.put("semesterWeeks", preferences.semesterWeeks)
        root.put("absenceLimit", preferences.absenceLimit)
        root.put("isTermActive", preferences.isTermActive)
        root.put("notificationsEnabled", preferences.notificationsEnabled)
        root.put("reminderLeadMinutes", preferences.reminderLeadMinutes)
        root.put("examReminder7DaysEnabled", preferences.examReminder7DaysEnabled)
        root.put("examReminder3DaysEnabled", preferences.examReminder3DaysEnabled)
        root.put("examReminder1DayEnabled", preferences.examReminder1DayEnabled)
        root.put("examReminderTimeMinutes", preferences.examReminderTimeMinutes)
        root.put("examRegistrationReminderEnabled", preferences.examRegistrationReminderEnabled)
        root.put(
            "examRegistrationFirstThresholdPercent",
            preferences.examRegistrationFirstThresholdPercent
        )
        root.put(
            "examRegistrationFollowUpThresholdPercent",
            preferences.examRegistrationFollowUpThresholdPercent
        )
        root.put("examRegistrationFirstDismissed", preferences.examRegistrationFirstDismissed)
        root.put("examRegistrationFirstNotified", preferences.examRegistrationFirstNotified)
        root.put("examRegistrationFollowUpDismissed", preferences.examRegistrationFollowUpDismissed)
        root.put("examRegistrationFollowUpNotified", preferences.examRegistrationFollowUpNotified)
        root.put("examViewMode", preferences.examViewMode)
        root.put("quietHoursEnabled", preferences.quietHoursEnabled)
        root.put("quietHoursStartMinutes", preferences.quietHoursStartMinutes)
        root.put("quietHoursEndMinutes", preferences.quietHoursEndMinutes)
        root.put("notificationSoundEnabled", preferences.notificationSoundEnabled)
        root.put("notificationVibrationEnabled", preferences.notificationVibrationEnabled)
        root.put("classNotificationsEnabled", preferences.classNotificationsEnabled)
        root.put("classNotifyOnTimetableChange", preferences.classNotifyOnTimetableChange)
        root.put("examNotificationsEnabled", preferences.examNotificationsEnabled)
        root.put("attendanceNotificationsEnabled", preferences.attendanceNotificationsEnabled)
        root.put(
            "attendanceMissingRecordReminderEnabled",
            preferences.attendanceMissingRecordReminderEnabled
        )
        root.put(
            "attendanceAbsenceLimitReminderEnabled",
            preferences.attendanceAbsenceLimitReminderEnabled
        )
        root.put("semesterNotificationsEnabled", preferences.semesterNotificationsEnabled)
        root.put("semesterMilestoneReminderEnabled", preferences.semesterMilestoneReminderEnabled)
        root.put(
            "semesterMissingExamReminderEnabled",
            preferences.semesterMissingExamReminderEnabled
        )
        return root
    }

    private fun parsePreferences(root: JSONObject): UserPreferences {
        val defaults = UserPreferences()
        return UserPreferences(
            theme = AppColorTheme.fromId(root.optNullableString("theme")),
            themeMode = ThemeMode.fromId(root.optNullableString("themeMode")),
            studentName = root.optStringOrEmpty("studentName"),
            major = root.optStringOrEmpty("major"),
            semesterName = root.optStringOrEmpty("semesterName").ifBlank { defaults.semesterName },
            creditTarget = root.optInt("creditTarget", defaults.creditTarget),
            showThursday = root.optBoolean("showThursday", defaults.showThursday),
            timetableDensity = TimetableDensity.fromId(root.optNullableString("timetableDensity")),
            semesterStartEpochDay = root.optNullableLong("semesterStartEpochDay"),
            firstWeekIsOdd = root.optBoolean("firstWeekIsOdd", defaults.firstWeekIsOdd),
            // Backups written before configurable semester length default to 16
            // weeks; any out-of-range stored value normalizes like the setter.
            semesterWeeks = normalizeSemesterWeeks(
                root.optInt("semesterWeeks", defaults.semesterWeeks)
            ),
            absenceLimit = root.optInt("absenceLimit", defaults.absenceLimit),
            isTermActive = root.optBoolean("isTermActive", defaults.isTermActive),
            // Older backups predate reminders: missing keys fall back to the
            // same defaults as a fresh install; unknown lead values normalize
            // to the 15-minute option exactly like the editor setter.
            notificationsEnabled = root.optBoolean(
                "notificationsEnabled",
                defaults.notificationsEnabled
            ),
            reminderLeadMinutes = normalizeReminderLeadMinutes(
                root.optInt("reminderLeadMinutes", defaults.reminderLeadMinutes)
            ),
            examReminder7DaysEnabled = root.optBoolean(
                "examReminder7DaysEnabled",
                defaults.examReminder7DaysEnabled
            ),
            examReminder3DaysEnabled = root.optBoolean(
                "examReminder3DaysEnabled",
                defaults.examReminder3DaysEnabled
            ),
            examReminder1DayEnabled = root.optBoolean(
                "examReminder1DayEnabled",
                defaults.examReminder1DayEnabled
            ),
            examReminderTimeMinutes = normalizeMinutesOfDay(
                root.optInt("examReminderTimeMinutes", DEFAULT_EXAM_REMINDER_TIME_MINUTES),
                DEFAULT_EXAM_REMINDER_TIME_MINUTES
            ),
            examRegistrationReminderEnabled = root.optBoolean(
                "examRegistrationReminderEnabled",
                defaults.examRegistrationReminderEnabled
            ),
            examRegistrationFirstThresholdPercent = normalizeExamRegistrationThreshold(
                root.optInt(
                    "examRegistrationFirstThresholdPercent",
                    DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
                ),
                DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
            ),
            examRegistrationFollowUpThresholdPercent = normalizeExamRegistrationThreshold(
                root.optInt(
                    "examRegistrationFollowUpThresholdPercent",
                    DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
                ),
                DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
            ),
            examRegistrationFirstDismissed = root.optBoolean(
                "examRegistrationFirstDismissed",
                defaults.examRegistrationFirstDismissed
            ),
            examRegistrationFirstNotified = root.optBoolean(
                "examRegistrationFirstNotified",
                defaults.examRegistrationFirstNotified
            ),
            examRegistrationFollowUpDismissed = root.optBoolean(
                "examRegistrationFollowUpDismissed",
                defaults.examRegistrationFollowUpDismissed
            ),
            examRegistrationFollowUpNotified = root.optBoolean(
                "examRegistrationFollowUpNotified",
                defaults.examRegistrationFollowUpNotified
            ),
            examViewMode = normalizeExamViewMode(
                root.optNullableString("examViewMode") ?: defaults.examViewMode
            ),
            quietHoursEnabled = root.optBoolean("quietHoursEnabled", defaults.quietHoursEnabled),
            quietHoursStartMinutes = normalizeMinutesOfDay(
                root.optInt("quietHoursStartMinutes", defaults.quietHoursStartMinutes),
                DEFAULT_QUIET_HOURS_START_MINUTES
            ),
            quietHoursEndMinutes = normalizeMinutesOfDay(
                root.optInt("quietHoursEndMinutes", defaults.quietHoursEndMinutes),
                DEFAULT_QUIET_HOURS_END_MINUTES
            ),
            notificationSoundEnabled = root.optBoolean(
                "notificationSoundEnabled",
                defaults.notificationSoundEnabled
            ),
            notificationVibrationEnabled = root.optBoolean(
                "notificationVibrationEnabled",
                defaults.notificationVibrationEnabled
            ),
            classNotificationsEnabled = root.optBoolean(
                "classNotificationsEnabled",
                defaults.classNotificationsEnabled
            ),
            classNotifyOnTimetableChange = root.optBoolean(
                "classNotifyOnTimetableChange",
                defaults.classNotifyOnTimetableChange
            ),
            examNotificationsEnabled = root.optBoolean(
                "examNotificationsEnabled",
                defaults.examNotificationsEnabled
            ),
            attendanceNotificationsEnabled = root.optBoolean(
                "attendanceNotificationsEnabled",
                defaults.attendanceNotificationsEnabled
            ),
            attendanceMissingRecordReminderEnabled = root.optBoolean(
                "attendanceMissingRecordReminderEnabled",
                defaults.attendanceMissingRecordReminderEnabled
            ),
            attendanceAbsenceLimitReminderEnabled = root.optBoolean(
                "attendanceAbsenceLimitReminderEnabled",
                defaults.attendanceAbsenceLimitReminderEnabled
            ),
            semesterNotificationsEnabled = root.optBoolean(
                "semesterNotificationsEnabled",
                defaults.semesterNotificationsEnabled
            ),
            semesterMilestoneReminderEnabled = root.optBoolean(
                "semesterMilestoneReminderEnabled",
                defaults.semesterMilestoneReminderEnabled
            ),
            semesterMissingExamReminderEnabled = root.optBoolean(
                "semesterMissingExamReminderEnabled",
                defaults.semesterMissingExamReminderEnabled
            )
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun attachmentEntryName(documentId: Long): String = "$ATTACHMENTS_PREFIX$documentId"

    private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun putNullable(obj: JSONObject, key: String, value: String?) {
        if (value == null) obj.put(key, JSONObject.NULL) else obj.put(key, value)
    }

    private fun JSONObject.optStringOrEmpty(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "")
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "")
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return optLong(key, 0L)
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optInt(key, 0)
    }

    private fun JSONObject.optNullableBoolean(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return optBoolean(key, false)
    }

    private fun JSONObject.arrayOrEmpty(key: String): JSONArray {
        if (!has(key) || isNull(key)) return JSONArray()
        return optJSONArray(key)
            ?: throw BackupFormatException("ساختار فایل پشتیبان نامعتبر است: فیلد «$key» باید آرایه باشد.")
    }

    private fun JSONArray.objectAt(index: Int, context: String): JSONObject {
        return optJSONObject(index)
            ?: throw BackupFormatException("ساختار فایل پشتیبان نامعتبر است: $context ردیف ${index + 1}.")
    }

    private fun JSONObject.requirePositiveId(key: String, context: String): Long {
        val id = optLong(key, 0L)
        if (id <= 0L) {
            throw BackupFormatException("$context: شناسهٔ «$key» نامعتبر است.")
        }
        return id
    }

    private fun JSONObject.parseWeekType(key: String = "weekType"): WeekType {
        val raw = optNullableString(key)?.trim().orEmpty()
        if (raw.isBlank()) return WeekType.EVERY_WEEK
        return WeekType.values().firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: throw BackupFormatException("نوع هفتهٔ نامعتبر در پشتیبان: $raw")
    }

    private inline fun <reified T : Enum<T>> JSONObject.parseEnum(
        key: String,
        context: String,
        defaultValue: T
    ): T {
        val raw = optNullableString(key)?.trim().orEmpty()
        if (raw.isBlank()) return defaultValue
        return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: throw BackupFormatException("$context نامعتبر در پشتیبان: $raw")
    }
}
