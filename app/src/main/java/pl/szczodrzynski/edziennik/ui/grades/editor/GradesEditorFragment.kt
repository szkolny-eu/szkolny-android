package pl.szczodrzynski.edziennik.ui.grades.editor

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import pl.szczodrzynski.edziennik.App
import pl.szczodrzynski.edziennik.MainActivity
import pl.szczodrzynski.edziennik.R
import pl.szczodrzynski.edziennik.data.db.entity.Grade
import pl.szczodrzynski.edziennik.data.db.full.GradeFull
import pl.szczodrzynski.edziennik.databinding.FragmentGradesEditorBinding
import pl.szczodrzynski.edziennik.ext.getInt
import pl.szczodrzynski.edziennik.ext.getLong
import pl.szczodrzynski.edziennik.ext.input
import pl.szczodrzynski.edziennik.ext.observeOnce
import pl.szczodrzynski.edziennik.ext.setMessage
import pl.szczodrzynski.edziennik.ui.grades.models.GradesAverages
import pl.szczodrzynski.edziennik.ui.grades.models.GradesSemester
import pl.szczodrzynski.edziennik.utils.Colors
import pl.szczodrzynski.edziennik.utils.managers.GradesManager.Companion.EDITOR_GRADE_NAMES
import java.text.DecimalFormat
import java.util.*

class GradesEditorFragment : Fragment() {

    private lateinit var app: App
    private lateinit var activity: MainActivity
    private lateinit var b: FragmentGradesEditorBinding
/*
    private val navController: NavController by lazy { Navigation.findNavController(b.root) }
*/

    private val manager
        get() = app.gradesManager

    private var subjectId: Long = -1
    private var semester: Int = 1

    /** All grades of the subject (from both semesters), as saved in the database. */
    private var subjectGrades = listOf<GradeFull>()
    /** Grades of the current semester, that can be modified by the user. */
    private val editorGrades = ArrayList<EditorGrade>()
    private lateinit var addingGrade: EditorGrade

    private var averagesSemester = GradesAverages()
    private var averagesYear = GradesAverages()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        activity = (getActivity() as MainActivity?) ?: return null
        if (context == null)
            return null
        app = activity.application as App
        // activity, context and profile is valid
        b = FragmentGradesEditorBinding.inflate(inflater)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (!isAdded)
            return

        subjectId = arguments.getLong("subjectId", -1)
        semester = arguments.getInt("semester", 1)

        if (subjectId == -1L) {
            showSubjectError()
            return
        }

        b.listView.setHasFixedSize(false)
        b.listView.isNestedScrollingEnabled = false
        b.listView.layoutManager = LinearLayoutManager(context)
        b.listView.adapter = GradesEditorAdapter(activity, editorGrades, object : GradesEditorAdapter.OnGradeActionListener {
            override fun onClickRemove(gradeId: Long) {
                val removePos = editorGrades.indexOfFirst { it.id == gradeId }
                if (removePos == -1)
                    return
                editorGrades.removeAt(removePos)
                refreshAveragesAfter()
                b.listView.adapter!!.notifyItemRemoved(removePos)
            }

            override fun onClickEdit(gradeId: Long) {
                refreshDataset()
            }

            override fun onClickAdd() {

            }
        })
        b.listView.visibility = View.VISIBLE

        b.restoreGrades.setOnClickListener { refreshViews() }

        b.addGrade.setOnClickListener { v ->
            addingGrade = EditorGrade(System.currentTimeMillis(), "0", 0.0f, getString(R.string.grades_editor_new_grade), 0f)
            addGradeHandler(v, addingGrade) {
                editorGrades.add(0, addingGrade)
                refreshDataset()
            }
        }

        b.requiredGrade.setOnClickListener { v -> requiredGradeHandler(v) }

        // load the grades only once, not to lose the user's changes after a sync
        app.db.subjectDao().getById(App.profileId, subjectId).observeOnce(viewLifecycleOwner, Observer { subject ->
            if (subject == null || subject.id == -1L) {
                showSubjectError()
                return@Observer
            }

            b.subjectName.text = subject.longName
            b.semesterName.text = getString(R.string.grades_semester_header_format, semester)

            app.db.gradeDao().getAllBySubject(App.profileId, subject.id).observeOnce(viewLifecycleOwner, Observer { grades ->
                subjectGrades = grades
                refreshViews()
            })
        })
    }

    private fun showSubjectError() {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.error_occured)
            .setMessage(R.string.error_no_subject_id)
            .setPositiveButton(R.string.ok) { _, _ -> activity.navigateUp() }
            .show()
    }

    /**
     * Calculate the semester and yearly averages, using
     * the same methods as the grades list does.
     *
     * The current semester's grades are taken from [editorGrades].
     */
    private fun calculateAverages() {
        val currentSemester = GradesSemester(subjectId, semester)
        val semesters = mutableListOf(currentSemester)
        averagesSemester = currentSemester.averages
        averagesYear = GradesAverages()

        for (grade in subjectGrades) {
            val gradeSemester = semesters.firstOrNull { it.number == grade.semester }
                ?: GradesSemester(subjectId, grade.semester).also { semesters += it }

            when (grade.type) {
                Grade.TYPE_SEMESTER1_FINAL,
                Grade.TYPE_SEMESTER2_FINAL -> gradeSemester.finalGrade = grade
                Grade.TYPE_NORMAL -> {
                    if (gradeSemester == currentSemester || grade.weight < 0)
                        continue
                    manager.countNormalGrade(grade.name, grade.value, grade.weight, gradeSemester.averages)
                    manager.countNormalGrade(grade.name, grade.value, grade.weight, averagesYear)
                }
            }
        }
        for (grade in editorGrades) {
            manager.countNormalGrade(grade.name, grade.value, grade.weight, averagesSemester)
            manager.countNormalGrade(grade.name, grade.value, grade.weight, averagesYear)
        }

        semesters.forEach { manager.calculateAverages(it.averages) }
        manager.calculateAverages(averagesYear, semesters)
    }

    private fun setAverage(view: TextView, average: Float?) {
        view.text = average?.let { String.format(Locale.getDefault(), "%.02f", it) }
            ?: getString(R.string.grades_average_no)
        val gradeName = average?.let { manager.getRoundedGrade(it).toString() } ?: ""
        view.background.colorFilter = PorterDuffColorFilter(Colors.gradeNameToColor(gradeName), PorterDuff.Mode.MULTIPLY)
    }

    private fun refreshAveragesAfter() {
        calculateAverages()
        setAverage(b.averageAfter, averagesSemester.normalAvg)
        setAverage(b.yearAverageAfter, averagesYear.normalAvg)
    }

    private fun refreshDataset() {
        refreshAveragesAfter()
        b.listView.adapter!!.notifyDataSetChanged()
    }

    private fun refreshViews() {
        editorGrades.clear()
        for (grade in subjectGrades) {
            // do not show *normal* grades with negative weight - these are historical grades - Iuczniowie
            if (grade.type != Grade.TYPE_NORMAL || grade.semester != semester || grade.weight < 0)
                continue
            editorGrades.add(EditorGrade(grade.id, grade.name, grade.value, grade.description + " - " + grade.category, grade.weight))
        }

        refreshDataset()
        setAverage(b.averageBefore, averagesSemester.normalAvg)
        setAverage(b.yearAverageBefore, averagesYear.normalAvg)
        b.yearAverageContainer.isVisible = true
    }

    private fun requiredGradeHandler(v: View) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.grades_editor_required_grade)
            .input(
                message = getString(R.string.grades_editor_required_grade_average),
                type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
                positiveButton = R.string.ok,
                positiveListener = { _, input ->
                    val average = parseNumber(input)
                    if (average == null || average == 0f) {
                        Toast.makeText(activity, R.string.grades_editor_invalid_number, Toast.LENGTH_SHORT).show()
                    } else {
                        val grade = EditorGrade(-1, "", 0f, "", 0f)
                        modifyGradeWeight(v, grade) {
                            showRequiredGrade(average, grade.weight)
                        }
                    }
                    true
                }
            )
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showRequiredGrade(average: Float, weight: Float) {
        val format = DecimalFormat("#.##")
        val gradeName = manager.getRequiredGrade(averagesSemester, weight, average)
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.grades_editor_required_grade)
            .setPositiveButton(R.string.ok, null)
        if (gradeName != null)
            dialog.setMessage(R.string.grades_editor_required_grade_format, format.format(average), gradeName, format.format(weight))
        else
            dialog.setMessage(R.string.grades_editor_required_grade_impossible_format, format.format(average), format.format(weight))
        dialog.show()
    }

    data class EditorGrade(
            var id: Long,
            var name: String,
            var value: Float,
            var category: String,
            var weight: Float
    )

    companion object {
        /**
         * Parse a non-negative number entered by the user,
         * with either a comma or a dot as the decimal separator.
         */
        private fun parseNumber(input: String): Float? =
            input.trim().replace(',', '.').toFloatOrNull()?.takeIf { it >= 0f && it < Float.MAX_VALUE }

        fun modifyGradeChooser(v: View, editorGrade: EditorGrade, callback: () -> Unit) {
            val popup = PopupMenu(v.context, v)
            popup.menu.add(0, 0, 0, R.string.grades_editor_change_grade)
            popup.menu.add(0, 1, 1, R.string.grades_editor_change_weight)

            popup.setOnMenuItemClickListener { item ->
                if (item.itemId == 0) {
                    modifyGradeName(v, editorGrade, callback)
                }
                if (item.itemId == 1) {
                    modifyGradeWeight(v, editorGrade, callback)
                }
                true
            }

            popup.show()
        }

        fun addGradeHandler(v: View, editorGrade: EditorGrade, callback: () -> Unit) {
            modifyGradeName(v, editorGrade) {
                modifyGradeWeight(v, editorGrade, callback)
            }
        }

        fun modifyGradeName(v: View, editorGrade: EditorGrade, callback: () -> Unit) {
            val manager = (v.context.applicationContext as App).gradesManager
            val popup = PopupMenu(v.context, v)
            (EDITOR_GRADE_NAMES + "0").forEachIndexed { index, name ->
                popup.menu.add(0, index, index, name)
            }

            popup.setOnMenuItemClickListener { item ->
                editorGrade.name = item.title.toString()
                editorGrade.value = manager.getGradeValue(editorGrade.name)
                callback()
                true
            }

            popup.show()
        }

        fun modifyGradeWeight(v: View, editorGrade: EditorGrade, callback: () -> Unit) {
            val popup = PopupMenu(v.context, v)
            for (i in 0..6) {
                popup.menu.add(0, i, i, v.context.getString(R.string.grades_editor_weight_format, DecimalFormat("#.##").format(i.toLong())))
            }
            popup.menu.add(1, 100, 100, v.context.getString(R.string.grades_editor_weight_other))

            popup.setOnMenuItemClickListener { item ->
                if (item.itemId == 100) {
                    MaterialAlertDialogBuilder(v.context)
                        .setTitle(R.string.grades_editor_add_grade_title)
                        .input(
                            message = v.context.getString(R.string.grades_editor_add_grade_weight),
                            type = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
                            positiveButton = R.string.ok,
                            positiveListener = { _, input ->
                                val weight = parseNumber(input)
                                if (weight == null) {
                                    Toast.makeText(v.context, R.string.grades_editor_invalid_number, Toast.LENGTH_SHORT).show()
                                } else {
                                    editorGrade.weight = weight
                                    callback()
                                }
                                true
                            }
                        )
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                } else {
                    editorGrade.weight = item.itemId.toFloat()
                    callback()
                }
                true
            }

            popup.show()
        }
    }
}
