package com.ncu.acadamichub.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AgendaEvent(
    val sortKey: String,
    val dateLabel: String,
    val title: String,
    val subtitle: String,
    val classSessionId: String? = null,
    val eventDate: LocalDate,
    val startMinutesFromMidnight: Int,
    val endMinutesFromMidnight: Int,
    val bookingId: String? = null
)

private val displayDateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

fun dayOfWeekFromClassSchedule(dayText: String): DayOfWeek? {
    val t = dayText.trim().lowercase(Locale.US)
    return when {
        t.startsWith("mon") -> DayOfWeek.MONDAY
        t.startsWith("tue") -> DayOfWeek.TUESDAY
        t.startsWith("wed") -> DayOfWeek.WEDNESDAY
        t.startsWith("thu") -> DayOfWeek.THURSDAY
        t.startsWith("fri") -> DayOfWeek.FRIDAY
        t.startsWith("sat") -> DayOfWeek.SATURDAY
        t.startsWith("sun") -> DayOfWeek.SUNDAY
        else -> null
    }
}

private fun timeToSortKey(startTime: String): String {
    val p = startTime.trim().split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: 0
    val m = p.getOrNull(1)?.toIntOrNull() ?: 0
    return "%02d%02d".format(h.coerceIn(0, 23), m.coerceIn(0, 59))
}

fun parseTimeToMinutesFromMidnight(time: String): Int {
    val p = time.trim().split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: 0
    val m = p.getOrNull(1)?.toIntOrNull() ?: 0
    return h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59)
}

fun parseFlexibleLocalDate(raw: String): LocalDate? {
    val t = raw.trim()
    if (t.isEmpty()) return null
    val patterns = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("M/d/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-M-d", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    )
    for (p in patterns) {
        try {
            return LocalDate.parse(t, p)
        } catch (_: Exception) {
        }
    }
    return null
}

/**
 * All classes and bookings with [eventDate] in [[rangeStart], [rangeEnd]] (inclusive).
 * Use this for week grids that must include days before "today" in the same calendar week.
 */
fun buildAgendaEventsForDateRange(
    sessions: List<ClassSession>,
    bookings: List<BookingRequest>,
    rangeStart: LocalDate,
    rangeEnd: LocalDate
): List<AgendaEvent> {
    val items = mutableListOf<AgendaEvent>()
    var d = rangeStart
    while (!d.isAfter(rangeEnd)) {
        val dow = d.dayOfWeek
        for (session in sessions) {
            val sessionDow = dayOfWeekFromClassSchedule(session.dayOfWeek) ?: continue
            if (sessionDow != dow) continue
            val tKey = timeToSortKey(session.startTime)
            val sortKey = "${d}_${tKey}_class_${session.id}"
            val sm = parseTimeToMinutesFromMidnight(session.startTime)
            var em = parseTimeToMinutesFromMidnight(session.endTime)
            if (em <= sm) em = sm + 50
            items.add(
                AgendaEvent(
                    sortKey = sortKey,
                    dateLabel = d.format(displayDateFmt),
                    title = session.courseName,
                    subtitle = "${session.startTime}–${session.endTime} • ${session.professorName}" +
                        session.location.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty(),
                    classSessionId = session.id,
                    eventDate = d,
                    startMinutesFromMidnight = sm,
                    endMinutesFromMidnight = em,
                    bookingId = null
                )
            )
        }
        d = d.plusDays(1)
    }

    val activeStatuses = setOf("requested", "approved")
    for (b in bookings) {
        if (b.status !in activeStatuses) continue
        val raw = b.displayDate().trim()
        if (raw.isBlank()) continue
        val bDate = parseFlexibleLocalDate(raw) ?: continue
        if (bDate.isBefore(rangeStart) || bDate.isAfter(rangeEnd)) continue
        val tKey = timeToSortKey(b.startTime)
        val sortKey = "${bDate}_${tKey}_book_${b.id}"
        val bsm = parseTimeToMinutesFromMidnight(b.startTime)
        var bem = parseTimeToMinutesFromMidnight(b.endTime)
        if (bem <= bsm) bem = bsm + 50
        items.add(
            AgendaEvent(
                sortKey = sortKey,
                dateLabel = bDate.format(displayDateFmt),
                title = "Office hours • ${b.teacherName}",
                subtitle = "${b.startTime}–${b.endTime} • ${b.status.replaceFirstChar { it.uppercase() }}",
                classSessionId = null,
                eventDate = bDate,
                startMinutesFromMidnight = bsm,
                endMinutesFromMidnight = bem,
                bookingId = b.id
            )
        )
    }

    return items.sortedWith(compareBy({ it.sortKey }))
}

fun buildUpcomingAgendaEvents(
    sessions: List<ClassSession>,
    bookings: List<BookingRequest>,
    today: LocalDate,
    daysAhead: Int = 21
): List<AgendaEvent> {
    val end = today.plusDays(daysAhead.toLong())
    return buildAgendaEventsForDateRange(sessions, bookings, today, end)
}
