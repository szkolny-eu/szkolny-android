package pl.szczodrzynski.edziennik.ui.attendance.editor

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import pl.szczodrzynski.edziennik.App
import pl.szczodrzynski.edziennik.MainActivity
import pl.szczodrzynski.edziennik.R
import pl.szczodrzynski.edziennik.data.db.entity.Attendance
import pl.szczodrzynski.edziennik.databinding.AttendanceEditorFragmentBinding
import pl.szczodrzynski.edziennik.ext.getInt
import pl.szczodrzynski.edziennik.ext.getLong
import pl.szczodrzynski.edziennik.ext.observeOnce
import pl.szczodrzynski.edziennik.ext.onClick
import pl.szczodrzynski.edziennik.ext.setText
import pl.szczodrzynski.edziennik.ui.attendance.models.AttendanceCount

class AttendanceEditorFragment : Fragment() {

    private lateinit var app: App
    private lateinit var activity: MainActivity
    private lateinit var b: AttendanceEditorFragmentBinding

    private val manager
        get() = app.attendanceManager

    private var subjectId = -1L
    /** 0 means the whole school year */
    private var semester = 0

    private var countBefore = AttendanceCount(0, 0)
    private var addedAbsences = 0
    private var addedPresences = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        activity = (getActivity() as MainActivity?) ?: return null
        context ?: return null
        app = activity.application as App
        b = AttendanceEditorFragmentBinding.inflate(inflater)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!isAdded) return

        subjectId = arguments.getLong("subjectId", -1L)
        semester = arguments.getInt("semester", 0)

        b.absenceRemove.onClick { addedAbsences--; refreshViews() }
        b.absenceAdd.onClick { addedAbsences++; refreshViews() }
        b.presenceRemove.onClick { addedPresences--; refreshViews() }
        b.presenceAdd.onClick { addedPresences++; refreshViews() }
        b.restoreAttendance.onClick {
            addedAbsences = 0
            addedPresences = 0
            refreshViews()
        }

        // load the attendance only once, not to change the values after a sync
        app.db.attendanceDao().getAll(App.profileId).observeOnce(viewLifecycleOwner, Observer { items ->
            val attendance = items.filter {
                it.subjectId == subjectId && (semester == 0 || it.semester == semester)
            }
            if (attendance.isEmpty()) {
                MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.error_occured)
                    .setMessage(R.string.error_no_subject_id)
                    .setPositiveButton(R.string.ok) { _, _ -> activity.navigateUp() }
                    .show()
                return@Observer
            }

            countBefore = manager.countAttendance(attendance)

            b.subjectName.text = attendance.first().subjectLongName
            if (semester == 0)
                b.periodName.setText(R.string.attendance_editor_all_year)
            else
                b.periodName.setText(R.string.grades_semester_header_format, semester)

            setPercentage(b.percentageBefore, countBefore)
            refreshViews()
        })
    }

    private fun refreshViews() {
        val countAfter = AttendanceCount(
            presenceCount = countBefore.presenceCount + addedPresences,
            totalCount = countBefore.totalCount + addedPresences + addedAbsences
        )

        setPercentage(b.percentageAfter, countAfter)
        b.absenceLimit.text = manager.getAbsenceLimitString(activity, countAfter)
        b.attendanceBar.setAttendanceData(listOf(
            manager.getAttendanceColor(Attendance.TYPE_PRESENT) to countAfter.presenceCount,
            manager.getAttendanceColor(Attendance.TYPE_ABSENT) to countAfter.totalCount - countAfter.presenceCount
        ))

        b.absenceCount.text = addedAbsences.toString()
        b.presenceCount.text = addedPresences.toString()
        b.absenceRemove.isInvisible = addedAbsences == 0
        b.presenceRemove.isInvisible = addedPresences == 0
    }

    private fun setPercentage(view: TextView, count: AttendanceCount) {
        val percentage = count.percentage
        if (percentage == null)
            view.text = "-"
        else
            view.setText(R.string.attendance_percentage_format, percentage)

        val color = manager.getAttendanceColor(when {
            percentage == null -> Attendance.TYPE_RELEASED
            manager.getAbsenceLimit(count) >= 0 -> Attendance.TYPE_ABSENT_EXCUSED // green
            else -> Attendance.TYPE_ABSENT // red
        })
        view.background.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
    }
}
