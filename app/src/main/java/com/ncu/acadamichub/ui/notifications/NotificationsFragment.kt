package com.ncu.acadamichub.ui.notifications

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.MainActivity
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.AppNotification
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentNotificationsBinding
import com.ncu.acadamichub.util.addNotificationTitleTimeMessage

class NotificationsFragment : Fragment() {
    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!
    private var role: String = "student"
    private var uid: String = ""
    private var muted: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        binding.notificationsTeacherAdd.setOnClickListener {
            findNavController().navigate(R.id.nav_add_notification)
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
            role = profile?.role ?: "student"
            uid = profile?.uid ?: ""
            muted = profile?.notificationsMuted ?: false
            binding.notificationsTeacherAdd.visibility =
                if (role == "teacher") View.VISIBLE else View.GONE
            loadNotifications()
        }
    }

    private fun loadNotifications() {
        if (muted) {
            binding.notificationsContainer.removeAllViews()
            val tv = TextView(requireContext()).apply {
                text = "Notifications are muted in Settings."
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            }
            binding.notificationsContainer.addView(tv)
            (activity as? MainActivity)?.refreshNotificationBadges()
            return
        }

        val applyList: (List<AppNotification>) -> Unit = { notifications ->
            binding.notificationsContainer.removeAllViews()
            if (notifications.isEmpty()) {
                val tv = TextView(requireContext()).apply {
                    text = "No notifications available"
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                }
                binding.notificationsContainer.addView(tv)
            } else {
                notifications.forEach { n ->
                    val card = buildNotificationCard(n)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 12 }
                    binding.notificationsContainer.addView(card, lp)
                }
            }
            (activity as? MainActivity)?.refreshNotificationBadges()
        }

        if (role == "student") {
            FirebaseRepository.loadClassSessionsForStudent(uid) { sessions ->
                val enrolled = sessions.map { it.id }.toSet()
                FirebaseRepository.loadNotifications(role, uid, enrolled, applyList)
            }
        } else {
            FirebaseRepository.loadNotifications(role, uid, null, applyList)
        }
    }

    private fun buildNotificationCard(n: AppNotification): View {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
        }
        card.addNotificationTitleTimeMessage(requireContext(), n)
        val classId = n.classSessionId.trim()
        if (classId.isNotEmpty()) {
            card.isClickable = true
            card.setOnClickListener {
                findNavController().navigate(
                    R.id.nav_class_details,
                    bundleOf("classSessionId" to classId)
                )
            }
        }
        if (role == "teacher" && n.createdBy == uid) {
            val actions = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val editBtn = android.widget.Button(requireContext()).apply {
                text = "Edit"
                setOnClickListener {
                    findNavController().navigate(
                        R.id.nav_add_notification,
                        bundleOf("notificationId" to n.id)
                    )
                }
            }
            val delBtn = android.widget.Button(requireContext()).apply {
                text = "Delete"
                setOnClickListener { confirmDeleteNotification(n.id) }
            }
            actions.addView(editBtn)
            actions.addView(delBtn)
            card.addView(actions)
        }
        return card
    }

    private fun confirmDeleteNotification(notificationId: String) {
        val u = FirebaseRepository.currentUserId() ?: return
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete notification?")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteNotification(notificationId, u) { ok, err ->
                    if (ok) {
                        toast("Deleted")
                        loadNotifications()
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
