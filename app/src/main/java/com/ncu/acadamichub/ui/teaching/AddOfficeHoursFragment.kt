package com.ncu.acadamichub.ui.teaching

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentAddOfficeHoursBinding
import com.ncu.acadamichub.util.OfficeHoursTimeSplit
import com.ncu.acadamichub.util.formatLocalTime
import com.ncu.acadamichub.util.parseTimeToLocalTime
import com.ncu.acadamichub.util.showMaterialDatePicker
import com.ncu.acadamichub.util.showMaterialTimePicker
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class AddOfficeHoursFragment : Fragment() {

    private var _binding: FragmentAddOfficeHoursBinding? = null
    private val binding get() = _binding!!

    private var teacherName: String = "Teacher"
    private var editingSlotId: String? = null

    private val weekdays = listOf(
        "Monday", "Tuesday", "Wednesday", "Thursday",
        "Friday", "Saturday", "Sunday"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        editingSlotId = arguments?.getString("slotId")?.trim()?.takeIf { it.isNotEmpty() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddOfficeHoursBinding.inflate(inflater, container, false)
        binding.inputSlotMode.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("in_person", "virtual")
        )
        binding.inputSlotSchedule.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            listOf("One specific date", "Every week (same weekday)")
        )
        binding.inputSlotWeekday.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            weekdays
        )

        fun applyScheduleUi() {
            val weekly = binding.inputSlotSchedule.selectedItemPosition == 1
            binding.inputSlotDateLayout.visibility = if (weekly) View.GONE else View.VISIBLE
            binding.labelSlotWeekday.visibility = if (weekly) View.VISIBLE else View.GONE
            binding.inputSlotWeekday.visibility = if (weekly) View.VISIBLE else View.GONE
        }
        applyScheduleUi()
        binding.inputSlotSchedule.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                applyScheduleUi()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.inputSlotDate.setOnClickListener {
            val current = runCatching {
                LocalDate.parse(binding.inputSlotDate.text.toString().trim(), DateTimeFormatter.ISO_LOCAL_DATE)
            }.getOrNull()
            showMaterialDatePicker(current) { picked ->
                binding.inputSlotDate.setText(picked.format(DateTimeFormatter.ISO_LOCAL_DATE))
            }
        }
        binding.inputSlotStart.setOnClickListener {
            val t = parseTimeToLocalTime(binding.inputSlotStart.text.toString()) ?: LocalTime.of(9, 0)
            showMaterialTimePicker(t, "Start time") { h, m ->
                binding.inputSlotStart.setText(formatLocalTime(h, m))
            }
        }
        binding.inputSlotEnd.setOnClickListener {
            val t = parseTimeToLocalTime(binding.inputSlotEnd.text.toString()) ?: LocalTime.of(10, 0)
            showMaterialTimePicker(t, "End time") { h, m ->
                binding.inputSlotEnd.setText(formatLocalTime(h, m))
            }
        }

        binding.buttonCreateSlot.setOnClickListener { submitSlots() }
        binding.buttonDeleteSlot.setOnClickListener { confirmDelete() }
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
                Toast.makeText(requireContext(), "Teachers only", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
                return@getCurrentProfile
            }
            teacherName = profile.name.ifBlank { "Teacher" }

            val editId = editingSlotId
            if (editId != null) {
                binding.addOfficeTitle.text = "Edit office hours"
                binding.buttonCreateSlot.text = "Save changes"
                binding.buttonDeleteSlot.visibility = View.VISIBLE
                binding.inputSlotCount.visibility = View.GONE
                FirebaseRepository.getOfficeHourSlot(editId) { slot ->
                    if (slot == null) {
                        Toast.makeText(requireContext(), "Slot not found", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getOfficeHourSlot
                    }
                    if (slot.teacherId != uid) {
                        Toast.makeText(requireContext(), "Not your slot", Toast.LENGTH_SHORT).show()
                        findNavController().popBackStack()
                        return@getOfficeHourSlot
                    }
                    binding.inputSlotSchedule.setSelection(if (slot.scheduleType == "weekly") 1 else 0)
                    binding.inputSlotDate.setText(slot.date)
                    val widx = weekdays.indexOf(slot.dayOfWeek).coerceAtLeast(0)
                    binding.inputSlotWeekday.setSelection(widx)
                    binding.inputSlotStart.setText(slot.startTime)
                    binding.inputSlotEnd.setText(slot.endTime)
                    binding.inputSlotMode.setSelection(
                        if (slot.mode == "virtual") 1 else 0
                    )
                    binding.inputSlotLocation.setText(slot.locationOrLink)
                    val weekly = slot.scheduleType == "weekly"
                    binding.inputSlotDateLayout.visibility = if (weekly) View.GONE else View.VISIBLE
                    binding.labelSlotWeekday.visibility = if (weekly) View.VISIBLE else View.GONE
                    binding.inputSlotWeekday.visibility = if (weekly) View.VISIBLE else View.GONE
                }
            } else {
                binding.addOfficeTitle.text = "Add office hours"
                binding.buttonCreateSlot.text = "Create slot"
                binding.buttonDeleteSlot.visibility = View.GONE
                binding.inputSlotCount.visibility = View.VISIBLE
                if (binding.inputSlotDate.text.isNullOrBlank()) {
                    binding.inputSlotDate.setText(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
                }
                if (binding.inputSlotStart.text.isNullOrBlank()) {
                    binding.inputSlotStart.setText("09:00")
                }
                if (binding.inputSlotEnd.text.isNullOrBlank()) {
                    binding.inputSlotEnd.setText("10:00")
                }
            }
        }
    }

    private fun submitSlots() {
        val weekly = binding.inputSlotSchedule.selectedItemPosition == 1
        val date = binding.inputSlotDate.text.toString().trim()
        val dayOfWeek = binding.inputSlotWeekday.selectedItem?.toString()?.trim().orEmpty()
        val start = binding.inputSlotStart.text.toString().trim()
        val end = binding.inputSlotEnd.text.toString().trim()
        val mode = binding.inputSlotMode.selectedItem.toString()
        val location = binding.inputSlotLocation.text.toString().trim()
        val uid = FirebaseRepository.currentUserId()
        if (uid == null || start.isBlank() || end.isBlank()) {
            toast("Fill start and end time")
            return
        }
        if (weekly) {
            if (dayOfWeek.isBlank()) {
                toast("Pick a weekday")
                return
            }
        } else if (date.isBlank()) {
            toast("Choose a date")
            return
        }
        val scheduleType = if (weekly) "weekly" else "one_off"

        val editId = editingSlotId
        if (editId != null) {
            FirebaseRepository.updateOfficeHourSlot(
                slotId = editId,
                teacherId = uid,
                teacherName = teacherName,
                scheduleType = scheduleType,
                date = date,
                dayOfWeek = dayOfWeek,
                startTime = start,
                endTime = end,
                mode = mode,
                locationOrLink = location
            ) { ok, err ->
                if (ok) {
                    toast("Saved")
                    findNavController().popBackStack()
                } else {
                    toast(err ?: "Failed")
                }
            }
            return
        }

        val slotCount = binding.inputSlotCount.text.toString().trim()
            .toIntOrNull()?.coerceIn(1, 48) ?: 1
        val ranges = OfficeHoursTimeSplit.splitEvenHHmm(start, end, slotCount)
        if (ranges == null) {
            toast("Check times and slot count")
            return
        }
        createOfficeSlotsSequentially(
            index = 0,
            ranges = ranges,
            scheduleType = scheduleType,
            date = date,
            dayOfWeek = dayOfWeek,
            mode = mode,
            location = location,
            uid = uid,
            name = teacherName
        ) { ok, err ->
            if (ok) {
                binding.inputSlotDate.text?.clear()
                binding.inputSlotStart.text?.clear()
                binding.inputSlotEnd.text?.clear()
                binding.inputSlotLocation.text?.clear()
                binding.inputSlotCount.setText("1")
                toast(if (ranges.size > 1) "${ranges.size} slots created" else "Slot created")
                findNavController().popBackStack()
            } else {
                toast(err ?: "Failed")
            }
        }
    }

    private fun confirmDelete() {
        val editId = editingSlotId ?: return
        val uid = FirebaseRepository.currentUserId() ?: return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete office hours?")
            .setMessage("Related bookings will be removed.")
            .setPositiveButton("Delete") { _, _ ->
                FirebaseRepository.deleteOfficeHourSlot(editId, uid) { ok, err ->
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

    private fun createOfficeSlotsSequentially(
        index: Int,
        ranges: List<Pair<String, String>>,
        scheduleType: String,
        date: String,
        dayOfWeek: String,
        mode: String,
        location: String,
        uid: String,
        name: String,
        onDone: (Boolean, String?) -> Unit
    ) {
        if (index >= ranges.size) {
            onDone(true, null)
            return
        }
        val (slotStart, slotEnd) = ranges[index]
        FirebaseRepository.createOfficeHourSlot(
            teacherId = uid,
            teacherName = name,
            scheduleType = scheduleType,
            date = date,
            dayOfWeek = dayOfWeek,
            startTime = slotStart,
            endTime = slotEnd,
            mode = mode,
            locationOrLink = location
        ) { ok, err ->
            if (!ok) {
                onDone(false, err)
                return@createOfficeHourSlot
            }
            createOfficeSlotsSequentially(
                index + 1, ranges, scheduleType, date, dayOfWeek,
                mode, location, uid, name, onDone
            )
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
