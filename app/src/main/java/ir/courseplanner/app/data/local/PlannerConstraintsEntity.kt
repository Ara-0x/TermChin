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
 */
object PlannerConstraintsJson {
    private const val KEY_BLOCKED_SLOTS = "blockedSlots"
    private const val KEY_BANNED_INSTRUCTORS = "bannedInstructors"
    private const val KEY_PREFERRED_INSTRUCTORS = "preferredInstructors"
    private const val KEY_LOCKED_GROUPS = "lockedGroups"
    private const val KEY_MAX_DAYS_PER_WEEK = "maxDaysPerWeek"

    fun toJson(constraints: PlannerConstraints): JSONObject {
        val normalized = constraints.normalized()
        val blockedArray = JSONArray()
        for (slot in normalized.blockedSlots) {
            val obj = JSONObject()
            obj.put("dayOfWeek", slot.dayOfWeek)
            obj.put("startTime", slot.startTime)
            obj.put("endTime", slot.endTime)
            blockedArray.put(obj)
        }

        val root = JSONObject()
        root.put(KEY_BLOCKED_SLOTS, blockedArray)
        root.put(KEY_BANNED_INSTRUCTORS, JSONArray(normalized.bannedInstructors.toList()))
        root.put(KEY_PREFERRED_INSTRUCTORS, JSONArray(normalized.preferredInstructors.toList()))

        val locked = JSONObject()
        for ((courseId, sectionId) in normalized.lockedGroups.toSortedMap()) {
            locked.put(courseId.toString(), sectionId)
        }
        root.put(KEY_LOCKED_GROUPS, locked)
        if (normalized.maxDaysPerWeek == null) {
            root.put(KEY_MAX_DAYS_PER_WEEK, JSONObject.NULL)
        } else {
            root.put(KEY_MAX_DAYS_PER_WEEK, normalized.maxDaysPerWeek)
        }
        return root
    }

    fun fromJson(root: JSONObject?): PlannerConstraints {
        if (root == null) return PlannerConstraints.EMPTY
        return try {
            val blockedSlots = mutableListOf<BlockedSlot>()
            val blockedArray = root.optJSONArray(KEY_BLOCKED_SLOTS)
            if (blockedArray != null) {
                for (i in 0 until blockedArray.length()) {
                    val obj = blockedArray.optJSONObject(i) ?: continue
                    val day = obj.optInt("dayOfWeek", -1)
                    val start = obj.optString("startTime", "").trim()
                    val end = obj.optString("endTime", "").trim()
                    if (day !in 0..6) continue
                    if (ClassSession.parseTimeMinutesOrNull(start) == null) continue
                    if (ClassSession.parseTimeMinutesOrNull(end) == null) continue
                    blockedSlots.add(BlockedSlot(day, start, end))
                }
            }

            fun readStringSet(key: String): Set<String> {
                val array = root.optJSONArray(key) ?: return emptySet()
                val values = linkedSetOf<String>()
                for (i in 0 until array.length()) {
                    val value = array.optString(i, "")
                    if (value.isNotBlank()) values.add(value)
                }
                return values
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

            val maxDays = if (!root.has(KEY_MAX_DAYS_PER_WEEK) || root.isNull(KEY_MAX_DAYS_PER_WEEK)) {
                null
            } else {
                root.optInt(KEY_MAX_DAYS_PER_WEEK, 0).takeIf { it > 0 }
            }

            PlannerConstraints(
                blockedSlots = blockedSlots,
                bannedInstructors = readStringSet(KEY_BANNED_INSTRUCTORS),
                preferredInstructors = readStringSet(KEY_PREFERRED_INSTRUCTORS),
                lockedGroups = lockedGroups,
                maxDaysPerWeek = maxDays
            ).normalized()
        } catch (_: Exception) {
            PlannerConstraints.EMPTY
        }
    }

    fun toEntity(constraints: PlannerConstraints): PlannerConstraintsEntity {
        val normalized = constraints.normalized()
        val root = toJson(normalized)
        return PlannerConstraintsEntity(
            blockedSlots = root.getJSONArray(KEY_BLOCKED_SLOTS).toString(),
            bannedInstructors = root.getJSONArray(KEY_BANNED_INSTRUCTORS).toString(),
            preferredInstructors = root.getJSONArray(KEY_PREFERRED_INSTRUCTORS).toString(),
            lockedGroups = root.getJSONObject(KEY_LOCKED_GROUPS).toString(),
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
            root.put(KEY_LOCKED_GROUPS, JSONObject(entity.lockedGroups))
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
