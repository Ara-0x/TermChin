package ir.courseplanner.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.PlannerConstraints
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single persisted planner-constraint row.
 *
 * The app currently has one active user study plan, so constraints live in one
 * row keyed by [SINGLETON_ID]. Collection-shaped fields are stored as compact
 * JSON columns; this keeps the schema additive (one table) and lets old
 * databases migrate without touching any existing table.
 */
@Entity(tableName = "planner_constraints")
data class PlannerConstraintsEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "blockedSlots")
    val blockedSlots: String = "[]",
    @ColumnInfo(name = "bannedInstructors")
    val bannedInstructors: String = "[]",
    @ColumnInfo(name = "preferredInstructors")
    val preferredInstructors: String = "[]",
    @ColumnInfo(name = "lockedGroups")
    val lockedGroups: String = "{}",
    @ColumnInfo(name = "maxDaysPerWeek")
    val maxDaysPerWeek: Int? = null
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

/**
 * JSON contract shared by Room columns and the full-backup archive.
 *
 * Missing or malformed optional fields default to empty constraints so an old
 * archive (written before constraints existed) imports cleanly. Instructor
 * names are normalized before storage/comparison while section rows keep their
 * original display text.
 *
 * Newer (v2) constraint fields are optional root keys in the backup JSON. For
 * the Room row they are packed inside the existing `lockedGroups` JSON object
 * under the non-numeric [EXTRA_KEY] key — old readers skip non-numeric keys as
 * course ids, and old databases need no schema migration.
 */
object PlannerConstraintsJson {
    private const val KEY_BLOCKED_SLOTS = "blockedSlots"
    private const val KEY_BANNED_INSTRUCTORS = "bannedInstructors"
    private const val KEY_PREFERRED_INSTRUCTORS = "preferredInstructors"
    private const val KEY_LOCKED_GROUPS = "lockedGroups"
    private const val KEY_MAX_DAYS_PER_WEEK = "maxDaysPerWeek"

    private const val KEY_EARLIEST_START = "earliestStartTime"
    private const val KEY_LATEST_END = "latestEndTime"
    private const val KEY_UNAVAILABLE_DAYS = "unavailableDays"
    private const val KEY_PREFERRED_DAYS = "preferredDays"
    private const val KEY_AVOIDED_DAYS = "avoidedDays"
    private const val KEY_PREFERRED_FREE_SLOTS = "preferredFreeSlots"
    private const val KEY_MAX_CLASSES_PER_DAY = "maxClassesPerDay"
    private const val KEY_PREFERRED_CLASSES_PER_DAY = "preferredClassesPerDay"
    private const val KEY_MAX_DAILY_CREDITS = "maxDailyCredits"
    private const val KEY_BALANCE_DAILY_LOAD = "balanceDailyLoad"
    private const val KEY_MAX_GAP_MINUTES = "maxGapMinutes"
    private const val KEY_PREFER_CONSECUTIVE = "preferConsecutiveClasses"
    private const val KEY_PREFER_SHORTER_WAITS = "preferShorterWaits"
    private const val KEY_MAX_LONG_GAPS_PER_DAY = "maxLongGapsPerDay"

    /** Non-numeric key inside the `lockedGroups` JSON column; ignored as a course id. */
    private const val EXTRA_KEY = "extra"

    private val EXTRA_KEYS = listOf(
        KEY_EARLIEST_START,
        KEY_LATEST_END,
        KEY_UNAVAILABLE_DAYS,
        KEY_PREFERRED_DAYS,
        KEY_AVOIDED_DAYS,
        KEY_PREFERRED_FREE_SLOTS,
        KEY_MAX_CLASSES_PER_DAY,
        KEY_PREFERRED_CLASSES_PER_DAY,
        KEY_MAX_DAILY_CREDITS,
        KEY_BALANCE_DAILY_LOAD,
        KEY_MAX_GAP_MINUTES,
        KEY_PREFER_CONSECUTIVE,
        KEY_PREFER_SHORTER_WAITS,
        KEY_MAX_LONG_GAPS_PER_DAY
    )

    private fun slotsToJson(slots: List<BlockedSlot>): JSONArray {
        val array = JSONArray()
        for (slot in slots) {
            val obj = JSONObject()
            obj.put("dayOfWeek", slot.dayOfWeek)
            obj.put("startTime", slot.startTime)
            obj.put("endTime", slot.endTime)
            array.put(obj)
        }
        return array
    }

    private fun slotsFromJson(array: JSONArray?): List<BlockedSlot> {
        if (array == null) return emptyList()
        val slots = mutableListOf<BlockedSlot>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val day = obj.optInt("dayOfWeek", -1)
            val start = obj.optString("startTime", "").trim()
            val end = obj.optString("endTime", "").trim()
            if (day !in 0..6) continue
            val startMinutes = ClassSession.parseTimeMinutesOrNull(start) ?: continue
            val endMinutes = ClassSession.parseTimeMinutesOrNull(end) ?: continue
            if (startMinutes >= endMinutes) continue
            slots.add(BlockedSlot(day, start, end))
        }
        return slots
    }

    private fun putNullableInt(root: JSONObject, key: String, value: Int?) {
        if (value == null) root.put(key, JSONObject.NULL) else root.put(key, value)
    }

    private fun putNullableString(root: JSONObject, key: String, value: String?) {
        if (value == null) root.put(key, JSONObject.NULL) else root.put(key, value)
    }

    fun toJson(constraints: PlannerConstraints): JSONObject {
        val normalized = constraints.normalized()
        val root = JSONObject()
        root.put(KEY_BLOCKED_SLOTS, slotsToJson(normalized.blockedSlots))
        root.put(KEY_BANNED_INSTRUCTORS, JSONArray(normalized.bannedInstructors.toList()))
        root.put(KEY_PREFERRED_INSTRUCTORS, JSONArray(normalized.preferredInstructors.toList()))

        val locked = JSONObject()
        for ((courseId, sectionId) in normalized.lockedGroups.toSortedMap()) {
            locked.put(courseId.toString(), sectionId)
        }
        root.put(KEY_LOCKED_GROUPS, locked)
        putNullableInt(root, KEY_MAX_DAYS_PER_WEEK, normalized.maxDaysPerWeek)

        // Additive v2 fields.
        putNullableString(root, KEY_EARLIEST_START, normalized.earliestStartTime)
        putNullableString(root, KEY_LATEST_END, normalized.latestEndTime)
        root.put(KEY_UNAVAILABLE_DAYS, JSONArray(normalized.unavailableDays.toList()))
        root.put(KEY_PREFERRED_DAYS, JSONArray(normalized.preferredDays.toList()))
        root.put(KEY_AVOIDED_DAYS, JSONArray(normalized.avoidedDays.toList()))
        root.put(KEY_PREFERRED_FREE_SLOTS, slotsToJson(normalized.preferredFreeSlots))
        putNullableInt(root, KEY_MAX_CLASSES_PER_DAY, normalized.maxClassesPerDay)
        putNullableInt(root, KEY_PREFERRED_CLASSES_PER_DAY, normalized.preferredClassesPerDay)
        putNullableInt(root, KEY_MAX_DAILY_CREDITS, normalized.maxDailyCredits)
        root.put(KEY_BALANCE_DAILY_LOAD, normalized.balanceDailyLoad)
        putNullableInt(root, KEY_MAX_GAP_MINUTES, normalized.maxGapMinutes)
        root.put(KEY_PREFER_CONSECUTIVE, normalized.preferConsecutiveClasses)
        root.put(KEY_PREFER_SHORTER_WAITS, normalized.preferShorterWaits)
        putNullableInt(root, KEY_MAX_LONG_GAPS_PER_DAY, normalized.maxLongGapsPerDay)
        return root
    }

    fun fromJson(root: JSONObject?): PlannerConstraints {
        if (root == null) return PlannerConstraints.EMPTY
        return try {
            fun readStringSet(key: String): Set<String> {
                val array = root.optJSONArray(key) ?: return emptySet()
                val values = linkedSetOf<String>()
                for (i in 0 until array.length()) {
                    val value = array.optString(i, "")
                    if (value.isNotBlank()) values.add(value)
                }
                return values
            }

            fun readIntSet(key: String): Set<Int> {
                val array = root.optJSONArray(key) ?: return emptySet()
                val values = linkedSetOf<Int>()
                for (i in 0 until array.length()) {
                    val value = array.optInt(i, -1)
                    if (value in 0..6) values.add(value)
                }
                return values
            }

            fun readNullableInt(key: String): Int? {
                if (!root.has(key) || root.isNull(key)) return null
                return root.optInt(key, -1).takeIf { it >= 0 }
            }

            fun readNullableString(key: String): String? {
                if (!root.has(key) || root.isNull(key)) return null
                return root.optString(key, "").trim().takeIf { it.isNotEmpty() }
            }

            val lockedGroups = mutableMapOf<Long, Long>()
            val lockedObj = root.optJSONObject(KEY_LOCKED_GROUPS)
            if (lockedObj != null) {
                val keys = lockedObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val courseId = key.toLongOrNull() ?: continue
                    val sectionId = lockedObj.optLong(key, 0L)
                    if (courseId > 0L && sectionId > 0L) {
                        lockedGroups[courseId] = sectionId
                    }
                }
            }

            PlannerConstraints(
                blockedSlots = slotsFromJson(root.optJSONArray(KEY_BLOCKED_SLOTS)),
                bannedInstructors = readStringSet(KEY_BANNED_INSTRUCTORS),
                preferredInstructors = readStringSet(KEY_PREFERRED_INSTRUCTORS),
                lockedGroups = lockedGroups,
                maxDaysPerWeek = readNullableInt(KEY_MAX_DAYS_PER_WEEK)?.takeIf { it > 0 },
                earliestStartTime = readNullableString(KEY_EARLIEST_START),
                latestEndTime = readNullableString(KEY_LATEST_END),
                unavailableDays = readIntSet(KEY_UNAVAILABLE_DAYS),
                preferredDays = readIntSet(KEY_PREFERRED_DAYS),
                avoidedDays = readIntSet(KEY_AVOIDED_DAYS),
                preferredFreeSlots = slotsFromJson(root.optJSONArray(KEY_PREFERRED_FREE_SLOTS)),
                maxClassesPerDay = readNullableInt(KEY_MAX_CLASSES_PER_DAY)?.takeIf { it > 0 },
                preferredClassesPerDay = readNullableInt(KEY_PREFERRED_CLASSES_PER_DAY)?.takeIf { it > 0 },
                maxDailyCredits = readNullableInt(KEY_MAX_DAILY_CREDITS)?.takeIf { it > 0 },
                balanceDailyLoad = root.optBoolean(KEY_BALANCE_DAILY_LOAD, false),
                maxGapMinutes = readNullableInt(KEY_MAX_GAP_MINUTES),
                preferConsecutiveClasses = root.optBoolean(KEY_PREFER_CONSECUTIVE, false),
                preferShorterWaits = root.optBoolean(KEY_PREFER_SHORTER_WAITS, false),
                maxLongGapsPerDay = readNullableInt(KEY_MAX_LONG_GAPS_PER_DAY)
            ).normalized()
        } catch (_: Exception) {
            PlannerConstraints.EMPTY
        }
    }

    fun toEntity(constraints: PlannerConstraints): PlannerConstraintsEntity {
        val normalized = constraints.normalized()
        val root = toJson(normalized)
        val extra = JSONObject()
        for (key in EXTRA_KEYS) {
            extra.put(key, root.get(key))
        }
        val locked = root.getJSONObject(KEY_LOCKED_GROUPS)
        locked.put(EXTRA_KEY, extra)
        return PlannerConstraintsEntity(
            blockedSlots = root.getJSONArray(KEY_BLOCKED_SLOTS).toString(),
            bannedInstructors = root.getJSONArray(KEY_BANNED_INSTRUCTORS).toString(),
            preferredInstructors = root.getJSONArray(KEY_PREFERRED_INSTRUCTORS).toString(),
            lockedGroups = locked.toString(),
            maxDaysPerWeek = normalized.maxDaysPerWeek
        )
    }

    fun fromEntity(entity: PlannerConstraintsEntity?): PlannerConstraints {
        if (entity == null) return PlannerConstraints.EMPTY
        return try {
            val root = JSONObject()
            root.put(KEY_BLOCKED_SLOTS, JSONArray(entity.blockedSlots))
            root.put(KEY_BANNED_INSTRUCTORS, JSONArray(entity.bannedInstructors))
            root.put(KEY_PREFERRED_INSTRUCTORS, JSONArray(entity.preferredInstructors))
            val locked = JSONObject(entity.lockedGroups)
            val extra = locked.optJSONObject(EXTRA_KEY)
            if (extra != null) {
                for (key in EXTRA_KEYS) {
                    if (extra.has(key)) root.put(key, extra.get(key))
                }
                locked.remove(EXTRA_KEY)
            }
            root.put(KEY_LOCKED_GROUPS, locked)
            if (entity.maxDaysPerWeek == null) {
                root.put(KEY_MAX_DAYS_PER_WEEK, JSONObject.NULL)
            } else {
                root.put(KEY_MAX_DAYS_PER_WEEK, entity.maxDaysPerWeek)
            }
            fromJson(root)
        } catch (_: Exception) {
            PlannerConstraints.EMPTY
        }
    }
}
