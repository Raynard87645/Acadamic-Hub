package com.ncu.acadamichub.util

import androidx.fragment.app.Fragment
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

fun Fragment.showMaterialDatePicker(
    current: LocalDate?,
    onPick: (LocalDate) -> Unit
) {
    val initial = current ?: LocalDate.now()
    val millis = initial.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
    val picker = MaterialDatePicker.Builder.datePicker()
        .setSelection(millis)
        .build()
    picker.addOnPositiveButtonClickListener { selection ->
        if (selection == null) return@addOnPositiveButtonClickListener
        val picked = Instant.ofEpochMilli(selection).atZone(ZoneOffset.UTC).toLocalDate()
        onPick(picked)
    }
    picker.show(parentFragmentManager, "material_date_picker")
}

fun Fragment.showMaterialTimePicker(
    current: LocalTime?,
    title: String,
    onPick: (hour: Int, minute: Int) -> Unit
) {
    val t = current ?: LocalTime.of(9, 0)
    val picker = MaterialTimePicker.Builder()
        .setTimeFormat(TimeFormat.CLOCK_24H)
        .setHour(t.hour)
        .setMinute(t.minute)
        .setTitleText(title)
        .build()
    picker.addOnPositiveButtonClickListener {
        onPick(picker.hour, picker.minute)
    }
    picker.show(parentFragmentManager, "material_time_picker")
}

fun parseTimeToLocalTime(text: String): LocalTime? {
    val p = text.trim().split(":")
    if (p.size < 2) return null
    val h = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    return try {
        LocalTime.of(h.coerceIn(0, 23), m.coerceIn(0, 59))
    } catch (_: Exception) {
        null
    }
}

fun formatLocalTime(hour: Int, minute: Int): String =
    "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
