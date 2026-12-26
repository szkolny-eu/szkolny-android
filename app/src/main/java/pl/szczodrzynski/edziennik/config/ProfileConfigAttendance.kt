/*
 * Copyright (c) Kuba Szczodrzyński 2020-4-29. 
 */

package pl.szczodrzynski.edziennik.config

import pl.szczodrzynski.edziennik.utils.managers.AttendanceManager.Companion.RELEASED_MODE_DEFAULT

@Suppress("RemoveExplicitTypeArguments")
class ProfileConfigAttendance(base: ProfileConfig) {

    var attendancePageSelection by base.config<Int>(1)
    var absenceThreshold by base.config<Int>(50)
    var groupConsecutiveDays by base.config<Boolean>(true)
    var releasedMode by base.config<Int>(RELEASED_MODE_DEFAULT)
    var showAbsenceLimit by base.config<Boolean>(true)
    var showPresenceInMonth by base.config<Boolean>(false)
    var useSymbols by base.config<Boolean>(false)
}
