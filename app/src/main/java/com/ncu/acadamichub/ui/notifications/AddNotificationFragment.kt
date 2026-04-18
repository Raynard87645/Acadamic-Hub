package com.ncu.acadamichub.ui.notifications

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
import com.ncu.acadamichub.databinding.FragmentAddNotificationBinding

class AddNotificationFragment : Fragment() {

    private var _binding: FragmentAddNotificationBinding? = null
    private val binding get() = _binding!!

    private val audiences = listOf("student", "teacher", "all")
    private var editingNotificationId: String? = null
    private var presetClassSessionId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editingNotificationId = arguments?.getString("notificationId")?.trim()?.takeIf { it.isNotEmpty() }
        presetClassSessionId = arguments?.getString("classSessionId")?.trim()?.takeIf { it.isNotEmpty() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddNotificationBinding.inflate(inflater, container, false)
        binding.addNotificationAudienceSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            audiences
        )
        binding.addNotificationSubmit.setOnClickListener { submit() }
        binding.addNotificationDelete.setOnClickListener { confirmDelete() }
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
                Toast.makeText(requireContext(), "Only teachers can send notifications", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
                return@getCurrentProfile
            }
            val editId = editingNotificationId
            val classId = presetClassSessionId
            if (classId != null && editId == null) {
                binding.addNotificationAudienceSpinner.visibility = View.GONE
                binding.addNotificationScopeHint.visibility = View.VISIBLE
                binding.addNotificationScopeHint.text = "This notification goes to students enrolled in this class."
            } else {
                binding.addNotificationAudienceSpinner.visibility = View.VISIBLE
                binding.addNotificationScopeHint.visibility = View.GONE
            }
            if (editId != null) {
                binding.addNotificationTitleLabel.text = "Edit notification"
                binding.addNotificationSubmit.text = "Save"
                binding.addNotificationDelete.visibility = View.VISIBLE
                FirebaseRepository.getNotification(editId) { n ->
                    if (n == null) {
                        Toast.makeText(requireContext(), "Notification not found", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getNotification
                    }
                    if (n.createdBy != uid) {
                        Toast.makeText(requireContext(), "You can only edit your own notifications", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getNotification
                    }
                    if (n.classSessionId.isNotBlank()) {
                        binding.addNotificationAudienceSpinner.visibility = View.GONE
                        binding.addNotificationScopeHint.visibility = View.VISIBLE
                        binding.addNotificationScopeHint.text = "Class-scoped notification (audience stays students in that class)."
                    }
                    binding.addNotificationTitleInput.setText(n.title)
                    binding.addNotificationMessageInput.setText(n.message)
                    if (n.classSessionId.isBlank()) {
                        val idx = audiences.indexOf(n.audience).coerceAtLeast(0)
                        binding.addNotificationAudienceSpinner.setSelection(idx)
                    }
                }
            } else {
                binding.addNotificationTitleLabel.text = "New notification"
                binding.addNotificationSubmit.text = "Send"
                binding.addNotificationDelete.visibility = View.GONE
            }
        }
    }

    private fun submit() {
        val uid = FirebaseRepository.currentUserId() ?: return
        val title = binding.addNotificationTitleInput.text.toString().trim()
        val message = binding.addNotificationMessageInput.text.toString().trim()
        if (title.isBlank() || message.isBlank()) {
            Toast.makeText(requireContext(), "Title and message required", Toast.LENGTH_SHORT).show()
            return
        }
        val editId = editingNotificationId
        if (editId != null) {
            FirebaseRepository.updateNotification(editId, uid, title, message) { ok, err ->
                if (ok) {
                    Toast.makeText(requireContext(), "Saved", Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                } else {
                    Toast.makeText(requireContext(), err ?: "Failed", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        val classId = presetClassSessionId
        val audience = if (classId != null) "student" else {
            binding.addNotificationAudienceSpinner.selectedItem?.toString() ?: "all"
        }
        FirebaseRepository.createNotification(
            audience = audience,
            title = title,
            message = message,
            classSessionId = classId
        ) { ok, err ->
            if (ok) {
                Toast.makeText(requireContext(), "Notification sent", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            } else {
                Toast.makeText(requireContext(), err ?: "Failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmDelete() {
        val editId = editingNotificationId ?: return
        val uid = FirebaseRepository.currentUserId() ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete notification?")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteNotification(editId, uid) { ok, err ->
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
