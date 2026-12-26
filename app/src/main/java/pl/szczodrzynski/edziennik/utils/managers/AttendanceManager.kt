/*
 * Copyright (c) Kuba Szczodrzyński 2020-4-28.
 */

package pl.szczodrzynski.edziennik.utils.managers

import android.content.Context
import com.mikepenz.iconics.typeface.IIcon
import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial
import eu.szkolny.font.SzkolnyFont
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import pl.szczodrzynski.edziennik.App
import pl.szczodrzynski.edziennik.R
import pl.szczodrzynski.edziennik.data.db.entity.Attendance
import pl.szczodrzynski.edziennik.data.db.entity.AttendanceType
import pl.szczodrzynski.edziennik.data.db.full.AttendanceFull
import pl.szczodrzynski.edziennik.ext.startCoroutineTimer
import pl.szczodrzynski.edziennik.ui.attendance.models.AttendanceCount
import kotlin.coroutines.CoroutineContext

class AttendanceManager(val app: App) : CoroutineScope {
    companion object {
        const val RELEASED_MODE_DEFAULT = 0
        const val RELEASED_MODE_PRESENT = 1
        const val RELEASED_MODE_ABSENT = 2
        const val RELEASED_MODE_NOT_COUNTED = 3
    }

    private val job = Job()
    override val coroutineContext: CoroutineContext
        get() = job + Dispatchers.Default

    val useSymbols
        get() = app.profile.config.attendance.useSymbols
    val releasedMode
        get() = app.profile.config.attendance.releasedMode
    val showAbsenceLimit
        get() = app.profile.config.attendance.showAbsenceLimit
    val absenceThreshold
        get() = app.profile.config.attendance.absenceThreshold.coerceIn(1, 99)

    fun getTypeShort(baseType: Int): String {
        return when (baseType) {
            Attendance.TYPE_PRESENT -> "ob"
            Attendance.TYPE_PRESENT_CUSTOM -> "   "
            Attendance.TYPE_ABSENT -> "nb"
            Attendance.TYPE_ABSENT_EXCUSED -> "u"
            Attendance.TYPE_RELEASED -> "zw"
            Attendance.TYPE_BELATED -> "sp"
            Attendance.TYPE_BELATED_EXCUSED -> "su"
            Attendance.TYPE_DAY_FREE -> "w"
            else -> "?"
        }
    }

    fun getAttendanceColor(baseType: Int): Int {
        return when (baseType) {
            Attendance.TYPE_PRESENT -> 0xff009688.toInt()
            Attendance.TYPE_PRESENT_CUSTOM -> 0xff64b5f6.toInt()
            Attendance.TYPE_ABSENT -> 0xffff3d00.toInt()
            Attendance.TYPE_ABSENT_EXCUSED -> 0xff76ff03.toInt()
            Attendance.TYPE_RELEASED -> 0xff9e9e9e.toInt()
            Attendance.TYPE_BELATED -> 0xffffc107.toInt()
            Attendance.TYPE_BELATED_EXCUSED -> 0xffffc107.toInt()
            Attendance.TYPE_DAY_FREE -> 0xff43a047.toInt()
            else -> 0xff64b5f6.toInt()
        }
    }
    fun getAttendanceColor(typeObject: AttendanceType): Int {
        return (if (useSymbols) typeObject.typeColor else null)
                ?: if (typeObject.baseType == Attendance.TYPE_PRESENT_CUSTOM || !typeObject.isCounted)
                    typeObject.typeColor ?: 0xff64b5f6.toInt()
                else getAttendanceColor(typeObject.baseType)
    }
    fun getAttendanceColor(attendance: Attendance): Int {
        return (if (useSymbols) attendance.typeColor else null)
                ?: if (attendance.baseType == Attendance.TYPE_PRESENT_CUSTOM || !attendance.isCounted)
                    attendance.typeColor ?: 0xff64b5f6.toInt()
                else getAttendanceColor(attendance.baseType)
    }

    fun getAttendanceIcon(attendance: Attendance): IIcon? = when (attendance.baseType) {
        Attendance.TYPE_PRESENT, Attendance.TYPE_PRESENT_CUSTOM -> CommunityMaterial.Icon.cmd_check
        Attendance.TYPE_ABSENT -> CommunityMaterial.Icon.cmd_close
        Attendance.TYPE_ABSENT_EXCUSED -> CommunityMaterial.Icon3.cmd_progress_close
        Attendance.TYPE_RELEASED -> CommunityMaterial.Icon.cmd_account_arrow_right_outline
        Attendance.TYPE_BELATED -> CommunityMaterial.Icon.cmd_clock_alert_outline
        Attendance.TYPE_BELATED_EXCUSED -> CommunityMaterial.Icon.cmd_clock_check_outline
        Attendance.TYPE_DAY_FREE -> SzkolnyFont.Icon.szf_umbrella_beach_outline
        else -> null
    }

    /**
     * Check if the [attendance] is counted to the total number of lessons.
     */
    private fun isCounted(attendance: Attendance) = when {
        attendance.baseType == Attendance.TYPE_UNKNOWN -> false
        attendance.baseType == Attendance.TYPE_RELEASED && releasedMode != RELEASED_MODE_DEFAULT ->
            releasedMode != RELEASED_MODE_NOT_COUNTED
        else -> attendance.isCounted
    }

    /**
     * Check if the [attendance] is counted as a presence.
     */
    private fun isPresence(attendance: Attendance) = when (attendance.baseType) {
        Attendance.TYPE_PRESENT,
        Attendance.TYPE_PRESENT_CUSTOM,
        Attendance.TYPE_BELATED,
        Attendance.TYPE_BELATED_EXCUSED -> true
        Attendance.TYPE_RELEASED -> releasedMode != RELEASED_MODE_ABSENT
        else -> false
    }

    /**
     * Count presences and all lessons in the [attendances] list.
     */
    fun countAttendance(attendances: List<Attendance>): AttendanceCount {
        val counted = attendances.filter { isCounted(it) }
        return AttendanceCount(
            presenceCount = counted.count { isPresence(it) },
            totalCount = counted.size
        )
    }

    /**
     * Returns how many more lessons can be missed, while keeping
     * the attendance at or above the [threshold] (in percent, 1-99).
     *
     * A negative value is the number of presences needed to reach
     * the [threshold].
     */
    fun getAbsenceLimit(count: AttendanceCount, threshold: Int = absenceThreshold): Int {
        val difference = 100 * count.presenceCount - threshold * count.totalCount
        return if (difference >= 0)
            difference / threshold
        else
            -((-difference + 99 - threshold) / (100 - threshold))
    }

    /**
     * Returns the text describing the absence limit,
     * null if there are no counted lessons.
     */
    fun getAbsenceLimitString(context: Context, count: AttendanceCount): String? {
        if (count.totalCount == 0)
            return null
        val limit = getAbsenceLimit(count)
        return if (limit >= 0)
            context.getString(R.string.attendance_limit_absences_format, limit, absenceThreshold)
        else
            context.getString(R.string.attendance_limit_presences_format, -limit, absenceThreshold)
    }

    /*    _    _ _____    _____                 _  __ _
         | |  | |_   _|  / ____|               (_)/ _(_)
         | |  | | | |   | (___  _ __   ___  ___ _| |_ _  ___
         | |  | | | |    \___ \| '_ \ / _ \/ __| |  _| |/ __|
         | |__| |_| |_   ____) | |_) |  __/ (__| | | | | (__
          \____/|_____| |_____/| .__/ \___|\___|_|_| |_|\___|
                               | |
                               |*/
    fun markAsSeen(attendance: AttendanceFull) {
        attendance.seen = true
        startCoroutineTimer(500L, 0L) {
            app.db.metadataDao().setSeen(attendance.profileId, attendance, true)
        }
    }
}
