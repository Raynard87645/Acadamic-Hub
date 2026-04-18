package com.ncu.acadamichub.ui.home

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.view.MonthDayBinder
import com.kizitonwose.calendar.view.ViewContainer
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.AgendaEvent
import com.ncu.acadamichub.data.BookingRequest
import com.ncu.acadamichub.data.ClassSession
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.data.OfficeHourSlot
import com.ncu.acadamichub.data.UserProfile
import com.ncu.acadamichub.data.buildAgendaEventsForDateRange
import com.ncu.acadamichub.data.buildUpcomingAgendaEvents
import com.ncu.acadamichub.data.dayOfWeekFromClassSchedule
import com.ncu.acadamichub.databinding.FragmentHomeBinding
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

private enum class ScheduleViewMode { DAY, WEEK, MONTH }

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var nextClassSessionId: String? = null
    private var agendaEventsCache: List<AgendaEvent> = emptyList()
    private var selectedCalendarDate: LocalDate = LocalDate.now()
    private var scheduleViewMode: ScheduleViewMode = ScheduleViewMode.MONTH

    private val selectedLabelFmt: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

    private val datesWithEvents: Set<LocalDate>
        get() = agendaEventsCache.map { it.eventDate }.toSet()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        binding.homeNextClassDetails.setOnClickListener {
            val id = nextClassSessionId ?: return@setOnClickListener
            findNavController().navigate(
                R.id.nav_class_details,
                bundleOf("classSessionId" to id)
            )
        }
        setupScheduleTabs()
        setupMonthCalendar()
        setScheduleMode(ScheduleViewMode.MONTH)
        updateSelectedLabel()
        binding.homeDayPrev.setOnClickListener {
            selectedCalendarDate = selectedCalendarDate.minusDays(1)
            updateDayNavLabel()
            refreshSelectedDayUi()
        }
        binding.homeDayNext.setOnClickListener {
            selectedCalendarDate = selectedCalendarDate.plusDays(1)
            updateDayNavLabel()
            refreshSelectedDayUi()
        }
        return binding.root
    }

    private fun setupScheduleTabs() {
        binding.homeScheduleTabDay.setOnClickListener { setScheduleMode(ScheduleViewMode.DAY) }
        binding.homeScheduleTabWeek.setOnClickListener { setScheduleMode(ScheduleViewMode.WEEK) }
        binding.homeScheduleTabMonth.setOnClickListener { setScheduleMode(ScheduleViewMode.MONTH) }
    }

    private fun setScheduleMode(mode: ScheduleViewMode) {
        scheduleViewMode = mode
        val sel = R.drawable.bg_segment_selected
        val unsel = R.drawable.bg_segment_unselected
        binding.homeScheduleTabDay.setBackgroundResource(if (mode == ScheduleViewMode.DAY) sel else unsel)
        binding.homeScheduleTabWeek.setBackgroundResource(if (mode == ScheduleViewMode.WEEK) sel else unsel)
        binding.homeScheduleTabMonth.setBackgroundResource(if (mode == ScheduleViewMode.MONTH) sel else unsel)

        when (mode) {
            ScheduleViewMode.MONTH -> {
                binding.homeMonthCalendar.visibility = View.VISIBLE
                binding.homeCalendarWeekHost.visibility = View.GONE
                binding.homeDayNavRow.visibility = View.GONE
            }
            ScheduleViewMode.WEEK -> {
                binding.homeMonthCalendar.visibility = View.GONE
                binding.homeCalendarWeekHost.visibility = View.VISIBLE
                binding.homeDayNavRow.visibility = View.GONE
                populateWeekCalendarHost()
            }
            ScheduleViewMode.DAY -> {
                binding.homeMonthCalendar.visibility = View.GONE
                binding.homeCalendarWeekHost.visibility = View.GONE
                binding.homeDayNavRow.visibility = View.VISIBLE
                updateDayNavLabel()
            }
        }
        refreshSelectedDayUi()
    }

    private fun updateDayNavLabel() {
        binding.homeDayNavLabel.text = selectedCalendarDate.format(selectedLabelFmt)
    }

    private fun setupMonthCalendar() {
        val start = YearMonth.now().minusMonths(36)
        val end = YearMonth.now().plusMonths(36)
        binding.homeMonthCalendar.setup(start, end, DayOfWeek.MONDAY)
        binding.homeMonthCalendar.dayBinder = object : MonthDayBinder<DayCellContainer> {
            override fun create(view: View) = DayCellContainer(view)
            override fun bind(container: DayCellContainer, data: CalendarDay) {
                container.bind(data)
            }
        }
    }

    private inner class DayCellContainer(view: View) : ViewContainer(view) {
        val textView: TextView = view.findViewById(R.id.calendarDayText)
        val dotView: View = view.findViewById(R.id.calendarDayDot)
        private lateinit var boundDay: CalendarDay

        init {
            view.setOnClickListener {
                if (::boundDay.isInitialized && boundDay.position == DayPosition.MonthDate) {
                    selectedCalendarDate = boundDay.date
                    binding.homeMonthCalendar.notifyCalendarChanged()
                    updateSelectedLabel()
                    refreshSelectedDayUi()
                }
            }
        }

        fun bind(data: CalendarDay) {
            boundDay = data
            val date = data.date
            textView.text = date.dayOfMonth.toString()
            when (data.position) {
                DayPosition.MonthDate -> {
                    textView.alpha = 1f
                    val selected = date == selectedCalendarDate
                    if (selected) {
                        textView.setBackgroundResource(R.drawable.bg_calendar_day_selected)
                        textView.setPadding(6, 2, 6, 2)
                    } else {
                        textView.background = null
                        textView.setPadding(0, 0, 0, 0)
                    }
                    dotView.visibility =
                        if (datesWithEvents.contains(date)) View.VISIBLE else View.GONE
                }
                else -> {
                    textView.alpha = 0.35f
                    textView.background = null
                    textView.setPadding(0, 0, 0, 0)
                    dotView.visibility = View.GONE
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            findNavController().navigate(R.id.nav_login)
            return
        }
        loadHomeData()
    }

    private fun loadHomeData() {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        binding.homeTodayDateLabel.text = today.format(selectedLabelFmt)

        FirebaseRepository.getCurrentProfile { profile ->
            if (profile == null) return@getCurrentProfile

            val loadNext: (List<ClassSession>) -> Unit = { sessions ->
                val todayDow = today.dayOfWeek
                val todaySessions = sessions
                    .filter { dayOfWeekFromClassSchedule(it.dayOfWeek) == todayDow }
                    .sortedWith(compareBy { it.startTime })
                if (todaySessions.isEmpty()) {
                    nextClassSessionId = null
                    binding.homeNextClassTime.text = "—"
                    binding.homeNextClassCourse.text = "No class today"
                    binding.homeNextClassProfessor.text =
                        if (profile.role == "student") {
                            "Check your schedule above"
                        } else {
                            "Tap + on Courses to add a session"
                        }
                } else {
                    val next = todaySessions.first()
                    nextClassSessionId = next.id
                    binding.homeNextClassTime.text = "${next.startTime}–${next.endTime}"
                    binding.homeNextClassCourse.text = next.courseName
                    binding.homeNextClassProfessor.text = next.professorName
                }
            }
            if (profile.role == "teacher") {
                FirebaseRepository.loadClassSessionsForTeacher(profile.uid, loadNext)
            } else {
                FirebaseRepository.loadClassSessionsForStudent(profile.uid, loadNext)
            }

            val slotLoader: (List<OfficeHourSlot>) -> Unit = { slots ->
                val sorted = slots.sortedWith(
                    compareBy<OfficeHourSlot> { it.effectiveDate() }.thenBy { it.startTime }
                )
                var pool = sorted.filter { it.effectiveDate().trim() == todayIso }
                if (profile.role == "teacher") {
                    pool = pool.filter { it.teacherId == profile.uid }
                }
                val inPerson = pool.firstOrNull { it.mode == "in_person" }
                val virtual = pool.firstOrNull { it.mode == "virtual" }
                renderOfficeSlot(
                    isInPerson = true,
                    slot = inPerson,
                    studentName = profile.name,
                    uid = profile.uid,
                    role = profile.role
                )
                renderOfficeSlot(
                    isInPerson = false,
                    slot = virtual,
                    studentName = profile.name,
                    uid = profile.uid,
                    role = profile.role
                )
            }
            if (profile.role == "student") {
                FirebaseRepository.loadAvailableSlotsForStudent(profile.uid, slotLoader)
            } else {
                FirebaseRepository.loadAvailableSlots(slotLoader)
            }

            loadAgendaAndNotifications(profile)
        }
    }

    private fun loadAgendaAndNotifications(profile: UserProfile) {
        val today = LocalDate.now()
        val uid = profile.uid
        val rangeStart = today.with(TemporalAdjusters.firstDayOfMonth()).minusMonths(1)
        val rangeEnd = today.with(TemporalAdjusters.lastDayOfMonth()).plusMonths(3)

        val onSessions: (List<ClassSession>) -> Unit = { sessions ->
            val onBookings: (List<BookingRequest>) -> Unit = { bookings ->
                agendaEventsCache = buildAgendaEventsForDateRange(sessions, bookings, rangeStart, rangeEnd)
                binding.homeMonthCalendar.notifyCalendarChanged()

                val upcoming = buildUpcomingAgendaEvents(sessions, bookings, today, 60).take(40)
                binding.homeWeekUpcomingList.removeAllViews()
                if (upcoming.isEmpty()) {
                    binding.homeWeekUpcomingList.addView(
                        TextView(requireContext()).apply {
                            text = "No upcoming classes or bookings in the next 60 days."
                            setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                            textSize = 13f
                        }
                    )
                } else {
                    upcoming.forEach { e -> binding.homeWeekUpcomingList.addView(weekEventRow(e)) }
                }

                updateSelectedLabel()
                refreshSelectedDayUi()
                if (scheduleViewMode == ScheduleViewMode.WEEK) {
                    populateWeekCalendarHost()
                }
            }
            if (profile.role == "teacher") {
                FirebaseRepository.loadBookingsForTeacher(uid, onBookings)
            } else {
                FirebaseRepository.loadBookingsForStudent(uid, onBookings)
            }
        }
        if (profile.role == "teacher") {
            FirebaseRepository.loadClassSessionsForTeacher(uid, onSessions)
        } else {
            FirebaseRepository.loadClassSessionsForStudent(uid, onSessions)
        }
    }

    private fun updateSelectedLabel() {
        binding.homeCalendarSelectedLabel.text =
            "Selected: ${selectedCalendarDate.format(selectedLabelFmt)}"
    }

    private fun refreshSelectedDayUi() {
        if (scheduleViewMode == ScheduleViewMode.DAY) {
            updateDayNavLabel()
        }
        binding.homeCalendarDayEvents.removeAllViews()
        val dayEvents = agendaEventsCache.filter { it.eventDate == selectedCalendarDate }
            .sortedBy { it.sortKey }
        if (dayEvents.isEmpty()) {
            binding.homeCalendarDayEvents.addView(
                TextView(requireContext()).apply {
                    text = "No classes or office hour bookings on this day."
                    setTextColor(ContextCompat.getColor(context, R.color.gray_700))
                    textSize = 13f
                }
            )
        } else {
            dayEvents.forEach { e ->
                binding.homeCalendarDayEvents.addView(weekEventRow(e))
            }
        }
    }

    private fun populateWeekCalendarHost() {
        val weekStart =
            selectedCalendarDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val inWeek = agendaEventsCache.filter { d ->
            !d.eventDate.isBefore(weekStart) && !d.eventDate.isAfter(weekStart.plusDays(6))
        }
        binding.homeCalendarWeekHost.removeAllViews()
        binding.homeCalendarWeekHost.addView(
            buildWeekCalendarGrid(inWeek, weekStart),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun buildWeekCalendarGrid(events: List<AgendaEvent>, weekStart: LocalDate): View {
        val ctx = requireContext()
        val dm = ctx.resources.displayMetrics
        fun dp(v: Int): Int = (v * dm.density).roundToInt()

        val gridPx = dp(360)
        val timeColW = dp(48)
        val dayColW = dp(72)
        val calStartMin = 7 * 60
        val calEndMin = 23 * 60
        val rangeMin = calEndMin - calStartMin

        val dayLabelFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                gridPx
            )
        }

        val timeAxis = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(timeColW, gridPx)
        }
        val timeLabelRows = 8
        for (i in 0 until timeLabelRows) {
            val minuteMark = calStartMin + (rangeMin * i / timeLabelRows)
            val hh = minuteMark / 60
            timeAxis.addView(
                TextView(ctx).apply {
                    text = "%02d:00".format(hh)
                    textSize = 10f
                    setTextColor(ContextCompat.getColor(ctx, R.color.gray_500))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                }
            )
        }
        root.addView(timeAxis)

        val scroll = HorizontalScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, gridPx, 1f)
            isHorizontalScrollBarEnabled = false
        }
        val daysRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                gridPx
            )
        }

        for (i in 0..6) {
            val day = weekStart.plusDays(i.toLong())
            val col = FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dayColW, gridPx)
            }
            col.addView(
                View(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        dp(1),
                        Gravity.TOP
                    )
                    setBackgroundColor(ContextCompat.getColor(ctx, R.color.gray_200))
                }
            )
            col.addView(
                TextView(ctx).apply {
                    text = day.format(dayLabelFmt)
                    textSize = 11f
                    setTextColor(ContextCompat.getColor(ctx, R.color.navy_900))
                    gravity = Gravity.CENTER_HORIZONTAL
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP
                    ).apply { topMargin = dp(2) }
                }
            )

            val dayEvents = events.filter { it.eventDate == day }
                .sortedWith(
                    compareByDescending<AgendaEvent> {
                        it.endMinutesFromMidnight - it.startMinutesFromMidnight
                    }.thenBy { it.startMinutesFromMidnight }
                )

            for (e in dayEvents) {
                var visStart = e.startMinutesFromMidnight
                var visEnd = e.endMinutesFromMidnight
                if (visEnd <= visStart) visEnd = visStart + 40
                if (visEnd <= calStartMin || visStart >= calEndMin) continue
                visStart = visStart.coerceIn(calStartMin, calEndMin - 1)
                visEnd = visEnd.coerceIn(visStart + 1, calEndMin)
                if (visEnd <= visStart) visEnd = (visStart + 40).coerceAtMost(calEndMin)
                val topPx = ((visStart - calStartMin).toFloat() / rangeMin * gridPx)
                    .roundToInt()
                    .coerceIn(0, gridPx - 1)
                val heightPx = ((visEnd - visStart).toFloat() / rangeMin * gridPx)
                    .roundToInt()
                    .coerceIn(dp(24), (gridPx - topPx).coerceAtLeast(dp(24)))

                val block = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    background = ContextCompat.getDrawable(
                        ctx,
                        if (e.bookingId != null) R.drawable.bg_office_hours_slot
                        else R.drawable.bg_class_block_blue
                    )
                    isClickable = true
                    setOnClickListener { navigateFromAgendaEvent(e) }
                }
                val titleColor = if (e.bookingId != null) {
                    ContextCompat.getColor(ctx, R.color.navy_900)
                } else {
                    ContextCompat.getColor(ctx, android.R.color.white)
                }
                val subColor = if (e.bookingId != null) {
                    ContextCompat.getColor(ctx, R.color.gray_700)
                } else {
                    ContextCompat.getColor(ctx, R.color.gold_300)
                }
                block.addView(
                    TextView(ctx).apply {
                        text = e.title
                        textSize = 9f
                        setTextColor(titleColor)
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                )
                block.addView(
                    TextView(ctx).apply {
                        text = e.subtitle.lines().firstOrNull().orEmpty()
                        textSize = 8f
                        setTextColor(subColor)
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                )

                val lp = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    heightPx,
                    Gravity.TOP
                ).apply {
                    topMargin = topPx
                    marginStart = dp(3)
                    marginEnd = dp(3)
                }
                col.addView(block, lp)
            }
            daysRow.addView(col)
        }
        scroll.addView(daysRow)
        root.addView(scroll)
        return root
    }

    private fun navigateFromAgendaEvent(e: AgendaEvent) {
        val cid = e.classSessionId?.trim()?.takeIf { it.isNotEmpty() }
        if (cid != null) {
            findNavController().navigate(
                R.id.nav_class_details,
                bundleOf("classSessionId" to cid)
            )
            return
        }
        if (!e.bookingId.isNullOrBlank()) {
            findNavController().navigate(R.id.nav_office_hours)
        }
    }

    private fun weekEventRow(e: AgendaEvent): View {
        val card = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            background = ContextCompat.getDrawable(context, R.drawable.bg_office_hours_slot)
            isClickable = true
            setOnClickListener { navigateFromAgendaEvent(e) }
        }
        card.addView(
            TextView(requireContext()).apply {
                text = e.dateLabel
                textSize = 11f
                setTextColor(ContextCompat.getColor(context, R.color.gold_500))
            }
        )
        card.addView(
            TextView(requireContext()).apply {
                text = e.title
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.navy_900))
            }
        )
        card.addView(
            TextView(requireContext()).apply {
                text = e.subtitle
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.gray_700))
            }
        )
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 8 }
        card.layoutParams = lp
        return card
    }

    private fun renderOfficeSlot(
        isInPerson: Boolean,
        slot: OfficeHourSlot?,
        studentName: String,
        uid: String,
        role: String
    ) {
        val timeView = if (isInPerson) binding.homeOfficeInpersonTime else binding.homeOfficeVirtualTime
        val bookView = if (isInPerson) binding.homeBookInperson else binding.homeBookVirtual

        if (slot == null) {
            timeView.text = "No slots"
            bookView.visibility = View.GONE
            bookView.setOnClickListener(null)
            return
        }

        timeView.text = "${slot.effectiveDate()} • ${slot.startTime}–${slot.endTime}"
        bookView.visibility = View.VISIBLE

        if (role == "student") {
            bookView.text = "Book"
            bookView.isClickable = true
            bookView.setOnClickListener {
                FirebaseRepository.requestBooking(
                    slot = slot,
                    studentId = uid,
                    studentName = studentName
                ) { ok, err ->
                    requireActivity().runOnUiThread {
                        if (ok) {
                            Toast.makeText(requireContext(), "Booking requested", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(requireContext(), err ?: "Booking failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        } else {
            bookView.text = "Manage"
            bookView.setOnClickListener {
                findNavController().navigate(R.id.nav_office_hours)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
