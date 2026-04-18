package com.ncu.acadamichub.util

import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object OfficeHoursTimeSplit {

    private val OUT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Parses "H:mm" or "HH:mm" and splits [startStr]–[endStr] into [slotCount] contiguous
     * intervals of nearly equal length (remainder minutes go to the first slots).
     */
    fun splitEvenHHmm(
        startStr: String,
        endStr: String,
        slotCount: Int
    ): List<Pair<String, String>>? {
        if (slotCount < 1) return null
        val start = parseTime(startStr) ?: return null
        val end = parseTime(endStr) ?: return null
        if (!end.isAfter(start)) return null
        val totalMins = Duration.between(start, end).toMinutes().toInt()
        if (totalMins < slotCount) return null
        val base = totalMins / slotCount
        val rem = totalMins % slotCount
        val out = ArrayList<Pair<String, String>>(slotCount)
        var cursor = start
        for (i in 0 until slotCount) {
            val len = base + if (i < rem) 1 else 0
            val next = cursor.plusMinutes(len.toLong())
            out.add(cursor.format(OUT) to next.format(OUT))
            cursor = next
        }
        return out
    }

    private fun parseTime(s: String): LocalTime? {
        val t = s.trim()
        val parts = t.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return LocalTime.of(h, m)
    }
}
