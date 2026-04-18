package com.ncu.acadamichub.ui.teaching

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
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
import com.ncu.acadamichub.data.BookingRequest
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.data.OfficeHourSlot
import com.ncu.acadamichub.databinding.FragmentOfficeHoursBinding
import com.ncu.acadamichub.ui.rowDeleteIcon
import com.ncu.acadamichub.ui.rowEditIcon

class OfficeHoursFragment : Fragment() {
    private var _binding: FragmentOfficeHoursBinding? = null
    private val binding get() = _binding!!
    private var currentRole: String = "student"
    private var currentName: String = "Student"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOfficeHoursBinding.inflate(inflater, container, false)
        binding.officeHoursTeacherAdd.setOnClickListener {
            findNavController().navigate(R.id.nav_add_office_hours)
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
            currentName = profile?.name ?: "Student"
            binding.officeHoursRoleLabel.text = "Role: ${currentRole.uppercase()}"
            val teacher = currentRole == "teacher"
            binding.officeHoursTeacherAdd.visibility = if (teacher) View.VISIBLE else View.GONE
            binding.teacherMySlotsLabel.visibility = if (teacher) View.VISIBLE else View.GONE
            binding.teacherOfficeTemplatesContainer.visibility = if (teacher) View.VISIBLE else View.GONE
            refreshLists()
        }
    }

    private fun refreshLists() {
        loadAvailableSlots()
        val uid = FirebaseRepository.currentUserId() ?: return
        if (currentRole == "teacher") {
            FirebaseRepository.loadOfficeHourSlotTemplatesForTeacher(uid) { templates ->
                binding.teacherOfficeTemplatesContainer.removeAllViews()
                if (templates.isEmpty()) {
                    val tv = TextView(requireContext()).apply {
                        text = "No slots yet. Tap + to add office hours."
                        setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                    }
                    binding.teacherOfficeTemplatesContainer.addView(tv)
                } else {
                    templates.forEach { slot ->
                        binding.teacherOfficeTemplatesContainer.addView(officeTemplateRow(slot))
                    }
                }
            }
            FirebaseRepository.loadBookingsForTeacher(uid) { renderBookings(it) }
        } else {
            binding.teacherOfficeTemplatesContainer.removeAllViews()
            FirebaseRepository.loadBookingsForStudent(uid) { renderBookings(it) }
        }
    }

    private fun officeTemplateRow(slot: OfficeHourSlot): View {
        val uid = FirebaseRepository.currentUserId().orEmpty()
        val outer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 12, 18, 14)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
        }

        val label = if (slot.scheduleType == "weekly") {
            "Weekly ${slot.dayOfWeek} • ${slot.startTime}-${slot.endTime} • ${slot.mode}"
        } else {
            "${slot.date} • ${slot.startTime}-${slot.endTime} • ${slot.mode}"
        }

        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(requireContext()).apply {
            text = label
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.navy_900))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(title)

        val icons = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        icons.addView(
            rowEditIcon {
                findNavController().navigate(
                    R.id.nav_add_office_hours,
                    bundleOf("slotId" to slot.id)
                )
            }
        )
        icons.addView(
            rowDeleteIcon {
                AlertDialog.Builder(requireContext())
                    .setTitle("Delete office hours?")
                    .setMessage("Bookings for this slot will be removed.")
                    .setPositiveButton("Delete") { _, _ ->
                        FirebaseRepository.deleteOfficeHourSlot(slot.id, uid) { ok, err ->
                            if (ok) {
                                toast("Deleted")
                                refreshLists()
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
        outer.addView(row)
        return outer
    }

    private fun loadAvailableSlots() {
        val uid = FirebaseRepository.currentUserId() ?: return
        val renderSlots: (List<OfficeHourSlot>) -> Unit = { slots ->
            binding.availableSlotsContainer.removeAllViews()
            if (slots.isEmpty()) {
                val tv = TextView(requireContext()).apply {
                    text = if (currentRole == "student") {
                        "No office hours from your instructors yet."
                    } else {
                        "No available slots"
                    }
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                }
                binding.availableSlotsContainer.addView(tv)
            } else {
                slots.forEach { slot -> binding.availableSlotsContainer.addView(slotView(slot)) }
            }
        }
        if (currentRole == "student") {
            FirebaseRepository.loadAvailableSlotsForStudent(uid, renderSlots)
        } else {
            FirebaseRepository.loadAvailableSlots(renderSlots)
        }
    }

    private fun slotView(slot: OfficeHourSlot): View {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
        }
        val title = TextView(requireContext()).apply {
            text = "${slot.teacherName} • ${slot.effectiveDate()}"
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.navy_900))
        }
        val subtitle = TextView(requireContext()).apply {
            text = "${slot.startTime} - ${slot.endTime} • ${slot.mode}\n${slot.locationOrLink}"
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.gray_700))
        }
        container.addView(title)
        container.addView(subtitle)

        if (currentRole == "student") {
            val requestBtn = Button(requireContext()).apply {
                text = "Request Booking"
                setOnClickListener {
                    val u = FirebaseRepository.currentUserId()
                    if (u == null) {
                        toast("Please sign in first")
                        return@setOnClickListener
                    }
                    FirebaseRepository.requestBooking(slot, u, currentName) { ok, err ->
                        if (ok) {
                            toast("Booking request sent")
                            refreshLists()
                        } else {
                            toast(err ?: "Failed to request booking")
                        }
                    }
                }
            }
            container.addView(requestBtn)
        }

        return container
    }

    private fun renderBookings(bookings: List<BookingRequest>) {
        binding.bookingsContainer.removeAllViews()
        if (bookings.isEmpty()) {
            val tv = TextView(requireContext()).apply {
                text = "No bookings yet"
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            }
            binding.bookingsContainer.addView(tv)
            return
        }
        bookings.forEach { booking ->
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 24, 24, 24)
                background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
            }
            val title = TextView(requireContext()).apply {
                text = if (currentRole == "teacher") {
                    "${booking.studentName} • ${booking.displayDate()}"
                } else {
                    "${booking.teacherName} • ${booking.displayDate()}"
                }
                textSize = 15f
                setTextColor(ContextCompat.getColor(context, R.color.navy_900))
            }
            val info = TextView(requireContext()).apply {
                text = "${booking.startTime}-${booking.endTime} • ${booking.mode}\nStatus: ${booking.status}"
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            }
            card.addView(title)
            card.addView(info)

            if (currentRole == "teacher" && booking.status == "requested") {
                val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
                val approve = Button(requireContext()).apply {
                    text = "Approve"
                    setOnClickListener { changeBooking(booking, "approved") }
                }
                val reject = Button(requireContext()).apply {
                    text = "Reject"
                    setOnClickListener { changeBooking(booking, "rejected") }
                }
                row.addView(approve)
                row.addView(reject)
                card.addView(row)
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
            binding.bookingsContainer.addView(card, params)
        }
    }

    private fun changeBooking(booking: BookingRequest, status: String) {
        FirebaseRepository.updateBookingStatus(booking, status) { ok, err ->
            if (ok) {
                toast("Booking $status")
                refreshLists()
            } else {
                toast(err ?: "Failed to update booking")
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
