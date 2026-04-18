package com.ncu.acadamichub.ui.teaching

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentCreateClassSessionBinding

class CreateClassSessionFragment : Fragment() {

    private var _binding: FragmentCreateClassSessionBinding? = null
    private val binding get() = _binding!!

    private val days = listOf(
        "Monday", "Tuesday", "Wednesday", "Thursday",
        "Friday", "Saturday", "Sunday"
    )

    private var editingClassId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editingClassId = arguments?.getString("classSessionId")?.trim()?.takeIf { it.isNotEmpty() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCreateClassSessionBinding.inflate(inflater, container, false)
        binding.createClassDay.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            days
        )
        binding.createClassSubmit.setOnClickListener { submit() }
        binding.createClassDelete.setOnClickListener { confirmDelete() }
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            findNavController().navigate(R.id.nav_login)
            return
        }
        val uid = user.uid
        FirebaseRepository.getCurrentProfile { profile ->
            if (profile == null || profile.role != "teacher") {
                Toast.makeText(requireContext(), "Only teachers can manage classes", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
                return@getCurrentProfile
            }
            val editId = editingClassId
            if (editId != null) {
                binding.createClassTitle.text = "Edit class session"
                binding.createClassSubmit.text = "Save changes"
                binding.createClassDelete.visibility = View.VISIBLE
                FirebaseRepository.getClassSession(editId) { session ->
                    if (session == null) {
                        Toast.makeText(requireContext(), "Class not found", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getClassSession
                    }
                    if (session.teacherId != uid) {
                        Toast.makeText(requireContext(), "You can only edit your own classes", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getClassSession
                    }
                    binding.createClassCourseName.setText(session.courseName)
                    binding.createClassProfessorName.setText(session.professorName)
                    binding.createClassStart.setText(session.startTime)
                    binding.createClassEnd.setText(session.endTime)
                    binding.createClassLocation.setText(session.location)
                    binding.createClassDay.setSelection(days.indexOf(session.dayOfWeek).coerceAtLeast(0))
                }
            } else {
                binding.createClassTitle.text = "Add class session"
                binding.createClassSubmit.text = "Create class session"
                binding.createClassDelete.visibility = View.GONE
                if (binding.createClassProfessorName.text.isNullOrBlank()) {
                    binding.createClassProfessorName.setText(profile.name)
                }
            }
        }
    }

    private fun submit() {
        val uid = FirebaseRepository.currentUserId() ?: return
        val course = binding.createClassCourseName.text.toString().trim()
        val professor = binding.createClassProfessorName.text.toString().trim()
        val day = binding.createClassDay.selectedItem?.toString().orEmpty()
        val start = binding.createClassStart.text.toString().trim()
        val end = binding.createClassEnd.text.toString().trim()
        val location = binding.createClassLocation.text.toString().trim()
        if (course.isBlank() || professor.isBlank() || start.isBlank() || end.isBlank()) {
            Toast.makeText(requireContext(), "Fill required fields", Toast.LENGTH_SHORT).show()
            return
        }
        val editId = editingClassId
        if (editId != null) {
            FirebaseRepository.updateClassSession(
                classSessionId = editId,
                teacherId = uid,
                courseName = course,
                professorName = professor,
                dayOfWeek = day,
                startTime = start,
                endTime = end,
                location = location
            ) { ok, err ->
                if (ok) {
                    Toast.makeText(requireContext(), "Saved", Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                } else {
                    Toast.makeText(requireContext(), err ?: "Failed", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            FirebaseRepository.createClassSession(
                courseName = course,
                professorName = professor,
                dayOfWeek = day,
                startTime = start,
                endTime = end,
                location = location,
                teacherId = uid
            ) { ok, err ->
                if (ok) {
                    Toast.makeText(requireContext(), "Class session created", Toast.LENGTH_SHORT).show()
                    binding.createClassCourseName.text?.clear()
                    binding.createClassLocation.text?.clear()
                    findNavController().popBackStack()
                } else {
                    Toast.makeText(requireContext(), err ?: "Failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun confirmDelete() {
        val editId = editingClassId ?: return
        val uid = FirebaseRepository.currentUserId() ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete class?")
            .setMessage("All enrollments will be removed.")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteClassSession(editId, uid) { ok, err ->
                    if (ok) {
                        Toast.makeText(requireContext(), "Deleted", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                    } else {
                        Toast.makeText(requireContext(), err ?: "Failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
