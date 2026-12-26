/*
 * Copyright (c) Kuba Szczodrzyński 2020-4-30.
 */

package pl.szczodrzynski.edziennik.ui.attendance.models

data class AttendanceCount(
        val presenceCount: Int,
        val totalCount: Int
) {
    /** Attendance percentage, null if there are no counted lessons */
    val percentage: Float?
        get() = if (totalCount == 0)
            null
        else
            presenceCount.toFloat() / totalCount.toFloat() * 100f
}
