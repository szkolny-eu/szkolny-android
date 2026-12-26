/*
 * Copyright (c) Kuba Szczodrzyński 2021-10-17.
 */

package pl.szczodrzynski.edziennik.ui.dialogs.settings

import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import pl.szczodrzynski.edziennik.R
import pl.szczodrzynski.edziennik.databinding.AttendanceConfigDialogBinding
import pl.szczodrzynski.edziennik.ext.onChange
import pl.szczodrzynski.edziennik.ext.setOnSelectedListener
import pl.szczodrzynski.edziennik.ui.dialogs.base.ConfigDialog
import pl.szczodrzynski.edziennik.utils.managers.AttendanceManager.Companion.RELEASED_MODE_ABSENT
import pl.szczodrzynski.edziennik.utils.managers.AttendanceManager.Companion.RELEASED_MODE_DEFAULT
import pl.szczodrzynski.edziennik.utils.managers.AttendanceManager.Companion.RELEASED_MODE_NOT_COUNTED
import pl.szczodrzynski.edziennik.utils.managers.AttendanceManager.Companion.RELEASED_MODE_PRESENT

class AttendanceConfigDialog(
    activity: AppCompatActivity,
    reloadOnDismiss: Boolean = true,
    onShowListener: ((tag: String) -> Unit)? = null,
    onDismissListener: ((tag: String) -> Unit)? = null,
) : ConfigDialog<AttendanceConfigDialogBinding>(
    activity,
    reloadOnDismiss,
    onShowListener,
    onDismissListener,
) {

    override val TAG = "AttendanceConfigDialog"

    override fun getTitleRes() = R.string.menu_attendance_config
    override fun inflate(layoutInflater: LayoutInflater) =
        AttendanceConfigDialogBinding.inflate(layoutInflater)

    override suspend fun loadConfig() {
        b.useSymbols.isChecked = app.profile.config.attendance.useSymbols
        b.groupConsecutiveDays.isChecked = app.profile.config.attendance.groupConsecutiveDays
        b.showPresenceInMonth.isChecked = app.profile.config.attendance.showPresenceInMonth
        b.showAbsenceLimit.isChecked = app.profile.config.attendance.showAbsenceLimit
        b.absenceThreshold.progress = app.attendanceManager.absenceThreshold.toFloat()

        when (app.profile.config.attendance.releasedMode) {
            RELEASED_MODE_DEFAULT -> b.releasedModeDefault
            RELEASED_MODE_PRESENT -> b.releasedModePresent
            RELEASED_MODE_ABSENT -> b.releasedModeAbsent
            RELEASED_MODE_NOT_COUNTED -> b.releasedModeNotCounted
            else -> null
        }?.isChecked = true
    }

    override suspend fun saveConfig() {
        app.profile.config.attendance.absenceThreshold = b.absenceThreshold.progress.toInt()
    }

    override fun initView() {
        b.useSymbols.onChange { _, isChecked ->
            app.profile.config.attendance.useSymbols = isChecked
        }
        b.groupConsecutiveDays.onChange { _, isChecked ->
            app.profile.config.attendance.groupConsecutiveDays = isChecked
        }
        b.showPresenceInMonth.onChange { _, isChecked ->
            app.profile.config.attendance.showPresenceInMonth = isChecked
        }
        b.showAbsenceLimit.onChange { _, isChecked ->
            app.profile.config.attendance.showAbsenceLimit = isChecked
        }

        b.releasedModeDefault.setOnSelectedListener {
            app.profile.config.attendance.releasedMode = RELEASED_MODE_DEFAULT
        }
        b.releasedModePresent.setOnSelectedListener {
            app.profile.config.attendance.releasedMode = RELEASED_MODE_PRESENT
        }
        b.releasedModeAbsent.setOnSelectedListener {
            app.profile.config.attendance.releasedMode = RELEASED_MODE_ABSENT
        }
        b.releasedModeNotCounted.setOnSelectedListener {
            app.profile.config.attendance.releasedMode = RELEASED_MODE_NOT_COUNTED
        }
    }
}
