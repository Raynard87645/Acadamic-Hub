package com.ncu.acadamichub.ui.courses

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.ClassSession
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentCoursesBinding
import com.ncu.acadamichub.ui.rowDeleteIcon
import com.ncu.acadamichub.ui.rowEditIcon

class CoursesFragment : Fragment() {
    private var _binding: FragmentCoursesBinding? = null
    private val binding get() = _binding!!
    private var currentRole: String = "student"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCoursesBinding.inflate(inflater, container, false)
        binding.coursesTeacherAddClass.setOnClickListener {
            findNavController().navigate(R.id.nav_create_class_session)
        }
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
            currentRole = profile?.role ?: "student"
            binding.coursesRoleLabel.text = "Role: ${currentRole.uppercase()}"
            val teacher = currentRole == "teacher"
            binding.coursesTeacherAddClass.visibility = if (teacher) View.VISIBLE else View.GONE
            loadClassSessions()
        }
    }

    private fun loadClassSessions() {
        val uid = FirebaseRepository.currentUserId() ?: return
        val onLoaded: (List<ClassSession>) -> Unit = { sessions ->
            binding.classSessionsContainer.removeAllViews()
            if (sessions.isEmpty()) {
                val tv = TextView(requireContext()).apply {
                    text = if (currentRole == "student") {
                        "You are not enrolled in any classes yet."
                    } else {
                        "No class sessions yet. Tap + to add one."
                    }
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                }
                binding.classSessionsContainer.addView(tv)
            } else {
                sessions.forEach { session ->
                    binding.classSessionsContainer.addView(classSessionCard(session, uid))
                }
            }
        }

        if (currentRole == "teacher") {
            FirebaseRepository.loadClassSessionsForTeacher(uid, onLoaded)
        } else {
            FirebaseRepository.loadClassSessionsForStudent(uid, onLoaded)
        }
    }

    private fun classSessionCard(session: ClassSession, uid: String): View {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 14, 20, 16)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
        }

        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(requireContext()).apply {
            text = session.courseName
            setTextColor(ContextCompat.getColor(context, R.color.navy_900))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val subtitle = TextView(requireContext()).apply {
            text =
                "${session.professorName}\n${session.dayOfWeek} • ${session.startTime}-${session.endTime}"
            setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            textSize = 13f
        }

        val textColumn = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textColumn.addView(title)
        textColumn.addView(subtitle)

        val openDetails = {
            findNavController().navigate(
                R.id.nav_class_details,
                Bundle().apply { putString("classSessionId", session.id) }
            )
        }
        textColumn.setOnClickListener { openDetails() }

        row.addView(textColumn)

        val showActions = currentRole == "teacher" && session.teacherId == uid
        if (showActions) {
            val icons = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            icons.addView(
                rowEditIcon {
                    findNavController().navigate(
                        R.id.nav_create_class_session,
                        bundleOf("classSessionId" to session.id)
                    )
                }
            )
            icons.addView(
                rowDeleteIcon {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Delete class?")
                        .setMessage("Students will be removed from this class.")
                        .setPositiveButton("Delete") { _, _ ->
                            FirebaseRepository.deleteClassSession(session.id, uid) { ok, err ->
                                if (ok) {
                                    toast("Class deleted")
                                    loadClassSessions()
                                } else {
                                    toast(err ?: "Failed")
                                }
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            )
            row.addView(icons)
        }

        card.addView(row)
        return card
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
