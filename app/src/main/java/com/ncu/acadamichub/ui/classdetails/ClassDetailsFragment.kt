package com.ncu.acadamichub.ui.classdetails

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import android.widget.Button
import com.ncu.acadamichub.data.UserProfile
import com.ncu.acadamichub.ui.rowDeleteIcon
import com.ncu.acadamichub.ui.rowEditIcon
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.ClassSession
import com.ncu.acadamichub.data.ClassStudent
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentClassDetailsBinding
import com.ncu.acadamichub.util.addNotificationTitleTimeMessage

class ClassDetailsFragment : Fragment() {
    private var _binding: FragmentClassDetailsBinding? = null
    private val binding get() = _binding!!

    private var role: String = "student"
    private var uid: String = ""
    private var notificationsMuted: Boolean = false
    private var classSessionId: String? = null
    private var latestSession: ClassSession? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentClassDetailsBinding.inflate(inflater, container, false)
        classSessionId = arguments?.getString("classSessionId")
        setupUi()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            findNavController().navigate(R.id.nav_login)
            return
        }
        FirebaseRepository.getCurrentProfile { profile ->
            if (profile == null) return@getCurrentProfile
            role = profile.role
            uid = profile.uid
            notificationsMuted = profile.notificationsMuted
            updateTeacherUiForSession()
            loadClassData()
        }
    }

    private fun setupUi() {
        binding.teacherSearchStudentButton.setOnClickListener {
            val clsId = classSessionId ?: return@setOnClickListener
            val idNum = binding.teacherSearchStudentIdNumber.text.toString().trim()
            if (idNum.isBlank()) {
                toast("Enter student ID number")
                return@setOnClickListener
            }
            binding.teacherSearchResultsContainer.removeAllViews()
            binding.teacherSearchResultsContainer.visibility = View.GONE
            FirebaseRepository.loadStudentsForClass(clsId) { roster ->
                val enrolled = roster.map { it.studentId }.toSet()
                FirebaseRepository.findStudentsByIdNumberPrefix(idNum) { candidates ->
                    val available = candidates.filter { it.uid !in enrolled }.take(10)
                    binding.teacherSearchResultsContainer.removeAllViews()
                    if (available.isEmpty()) {
                        toast(
                            when {
                                candidates.isEmpty() -> "No students match that ID"
                                else -> "All matches are already in this class"
                            }
                        )
                    } else {
                        binding.teacherSearchResultsContainer.visibility = View.VISIBLE
                        available.forEach { user ->
                            binding.teacherSearchResultsContainer.addView(studentSearchResultRow(clsId, user))
                        }
                    }
                }
            }
        }

        binding.teacherEditClassButton.setOnClickListener {
            val clsId = classSessionId ?: return@setOnClickListener
            findNavController().navigate(
                R.id.nav_create_class_session,
                bundleOf("classSessionId" to clsId)
            )
        }

        binding.teacherDeleteClassButton.setOnClickListener {
            val clsId = classSessionId ?: return@setOnClickListener
            val tUid = FirebaseRepository.currentUserId() ?: return@setOnClickListener
            AlertDialog.Builder(requireContext())
                .setTitle("Delete class?")
                .setMessage("All enrollments will be removed.")
                .setPositiveButton("Delete") { _, _ ->
                    FirebaseRepository.deleteClassSession(clsId, tUid) { ok, err ->
                        if (ok) {
                            toast("Deleted")
                            findNavController().popBackStack()
                        } else {
                            toast(err ?: "Failed")
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        binding.teacherAddClassNotificationNav.setOnClickListener {
            val clsId = classSessionId ?: return@setOnClickListener
            findNavController().navigate(
                R.id.nav_add_notification,
                bundleOf("classSessionId" to clsId)
            )
        }
    }

    private fun studentSearchResultRow(clsId: String, user: UserProfile): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(12, 10, 12, 10)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
        }
        val info = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        info.addView(
            TextView(requireContext()).apply {
                text = user.name.ifBlank { "Student" }
                setTextColor(ContextCompat.getColor(context, R.color.navy_900))
                textSize = 14f
            }
        )
        info.addView(
            TextView(requireContext()).apply {
                text = "${user.idNumber.ifBlank { "—" }} • ${user.email.ifBlank { user.uid }}"
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                textSize = 12f
            }
        )
        row.addView(info)
        row.addView(
            Button(requireContext()).apply {
                text = "Add"
                setOnClickListener { addStudentFromSearch(clsId, user) }
            }
        )
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8 }
        row.layoutParams = lp
        return row
    }

    private fun addStudentFromSearch(clsId: String, user: UserProfile) {
        FirebaseRepository.addStudentToClass(
            classSessionId = clsId,
            studentId = user.uid,
            studentName = user.name.ifBlank { "Student" },
            idNumber = user.idNumber.ifBlank { null }
        ) { ok, err ->
            if (ok) {
                toast("Student added")
                binding.teacherSearchStudentIdNumber.text?.clear()
                binding.teacherSearchResultsContainer.removeAllViews()
                binding.teacherSearchResultsContainer.visibility = View.GONE
                loadStudents(clsId)
            } else {
                toast(err ?: "Failed to add student")
            }
        }
    }

    private fun isClassOwner(): Boolean {
        val s = latestSession ?: return false
        return role == "teacher" && s.teacherId == uid
    }

    private fun updateTeacherUiForSession() {
        val own = isClassOwner()
        binding.classDetailsTeacherActions.visibility = if (own) View.VISIBLE else View.GONE
        binding.teacherAddClassNotificationNav.visibility = if (own) View.VISIBLE else View.GONE
        binding.teacherControlsContainer.visibility = if (own) View.VISIBLE else View.GONE
    }

    private fun loadClassData() {
        val clsId = classSessionId ?: return
        latestSession = null
        updateTeacherUiForSession()
        FirebaseRepository.getClassSession(clsId) { session ->
            if (session != null) {
                renderClassHeader(session)
            } else {
                latestSession = null
                updateTeacherUiForSession()
            }
            loadStudents(clsId) { students ->
                loadClassNotifications(clsId, session, students)
            }
        }
    }

    private fun renderClassHeader(session: ClassSession) {
        latestSession = session
        binding.classDetailsCourseName.text = session.courseName
        binding.classDetailsProfessorName.text = session.professorName
        binding.classDetailsSchedule.text = "${session.dayOfWeek} • ${session.startTime}-${session.endTime}"
        val loc = session.location.trim()
        if (loc.isNotEmpty()) {
            binding.classDetailsLocation.visibility = View.VISIBLE
            binding.classDetailsLocation.text = "Location: $loc"
        } else {
            binding.classDetailsLocation.visibility = View.GONE
        }
        updateTeacherUiForSession()
    }

    private fun loadStudents(clsId: String, after: ((List<ClassStudent>) -> Unit)? = null) {
        val owner = isClassOwner()
        FirebaseRepository.loadStudentsForClass(clsId) { students ->
            binding.studentsContainer.removeAllViews()
            if (students.isEmpty()) {
                val tv = TextView(requireContext()).apply {
                    text = "No students found for this class yet."
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                }
                binding.studentsContainer.addView(tv)
            } else {
                students.forEach { s ->
                    binding.studentsContainer.addView(buildStudentRow(clsId, s, owner))
                }
            }
            after?.invoke(students)
        }
    }

    private fun buildStudentRow(clsId: String, s: ClassStudent, owner: Boolean): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 10, 12, 10)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
        }
        val textColumn = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f)
        }

        // Student name: bold, larger, at the top
        textColumn.addView(TextView(requireContext()).apply {
            text = s.studentName
            setTextColor(ContextCompat.getColor(context, R.color.navy_900))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        // Student ID: below the name
        textColumn.addView(TextView(requireContext()).apply {
            text = if (s.idNumber.isNotBlank()) s.idNumber else "ID: not stored"
            setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            textSize = 13f
        })

        row.addView(textColumn)
        if (owner) {
            val editBtn = rowEditIcon { promptEditStudentName(clsId, s) }
            val removeBtn = rowDeleteIcon { confirmRemoveStudent(clsId, s) }
            row.addView(editBtn)
            row.addView(removeBtn)
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8 }
        row.layoutParams = lp
        return row
    }

    private fun promptEditStudentName(clsId: String, s: ClassStudent) {
        val input = EditText(requireContext()).apply { setText(s.studentName) }
        AlertDialog.Builder(requireContext())
            .setTitle("Student display name")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isBlank()) {
                    toast("Name required")
                    return@setPositiveButton
                }
                FirebaseRepository.updateStudentInClass(clsId, s.studentId, name) { ok, err ->
                    if (ok) {
                        toast("Updated")
                        loadStudents(clsId)
                    } else {
                        toast(err ?: "Failed")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmRemoveStudent(clsId: String, s: ClassStudent) {
        AlertDialog.Builder(requireContext())
            .setTitle("Remove student?")
            .setMessage(s.studentName)
            .setPositiveButton("Remove") { _, _ ->
                FirebaseRepository.removeStudentFromClass(clsId, s.studentId) { ok, err ->
                    if (ok) {
                        toast("Removed")
                        loadStudents(clsId)
                    } else {
                        toast(err ?: "Failed")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadClassNotifications(
        clsId: String,
        session: ClassSession?,
        students: List<ClassStudent>
    ) {
        binding.classNotificationsContainer.removeAllViews()
        if (notificationsMuted) {
            val tv = TextView(requireContext()).apply {
                text = "Notifications are muted in Settings."
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            }
            binding.classNotificationsContainer.addView(tv)
            return
        }

        val teacherId = session?.teacherId?.trim().orEmpty()
        val enrolledIds = students.map { it.studentId }.toSet()
        FirebaseRepository.loadClassNotifications(
            classSessionId = clsId,
            viewerRole = role,
            viewerUid = uid,
            classTeacherId = teacherId,
            enrolledStudentIds = enrolledIds
        ) { notifs ->
            if (notifs.isEmpty()) {
                val tv = TextView(requireContext()).apply {
                    text = "No class notifications yet."
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                }
                binding.classNotificationsContainer.addView(tv)
            } else {
                notifs.forEach { n ->
                    val card = LinearLayout(requireContext()).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(18, 14, 18, 14)
                        background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
                    }
                    card.addNotificationTitleTimeMessage(requireContext(), n)
                    if (role == "teacher" && n.createdBy == uid) {
                        val actions = LinearLayout(requireContext()).apply {
                            orientation = LinearLayout.HORIZONTAL
                        }
                        val editBtn = rowEditIcon {
                            findNavController().navigate(
                                R.id.nav_add_notification,
                                bundleOf("notificationId" to n.id)
                            )
                        }
                        val delBtn = rowDeleteIcon {
                            confirmDeleteClassNotification(n.id, clsId)
                        }
                        actions.addView(editBtn)
                        actions.addView(delBtn)
                        card.addView(actions)
                    }
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 10 }
                    binding.classNotificationsContainer.addView(card, params)
                }
            }
        }
    }

    private fun confirmDeleteClassNotification(notificationId: String, clsId: String) {
        val u = FirebaseRepository.currentUserId() ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete notification?")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteNotification(notificationId, u) { ok, err ->
                    if (ok) {
                        toast("Deleted")
                        FirebaseRepository.loadStudentsForClass(clsId) { roster ->
                            loadClassNotifications(clsId, latestSession, roster)
                        }
                    } else {
                        toast(err ?: "Failed")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(msg: String) = Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
