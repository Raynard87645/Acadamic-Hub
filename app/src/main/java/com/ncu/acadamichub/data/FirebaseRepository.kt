package com.ncu.acadamichub.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "student",
    val avatarUrl: String = "",
    val notificationsMuted: Boolean = false,
    val idNumber: String
)

data class ClassSession(
    val id: String = "",
    val courseName: String = "",
    val professorName: String = "",
    val dayOfWeek: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val location: String = "",
    val teacherId: String = ""
)

data class OfficeHourSlot(
    val id: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    /** Calendar date for one-off templates; empty for weekly templates in Firestore. */
    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val mode: String = "in_person",
    val locationOrLink: String = "",
    val status: String = "available",
    val scheduleType: String = "one_off",
    val dayOfWeek: String = "",
    /** Concrete day this row is bookable (YYYY-MM-DD); equals [date] for one-off. */
    val occurrenceDate: String = ""
) {
    fun effectiveDate(): String = occurrenceDate.ifBlank { date }
}

data class BookingRequest(
    val id: String = "",
    val slotId: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val status: String = "requested",
    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val mode: String = "",
    val locationOrLink: String = "",
    val occurrenceDate: String = "",
    val slotOccurrenceKey: String = ""
) {
    fun displayDate(): String = occurrenceDate.ifBlank { date }
}

data class AppNotification(
    val id: String = "",
    val audience: String = "all",
    val title: String = "",
    val message: String = "",
    val classSessionId: String = "",
    val createdAt: Long = 0L,
    val createdBy: String = ""
)

data class ClassStudent(
    val studentId: String = "",
    val studentName: String = "",
    val idNumber: String = ""
)

object FirebaseRepository {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()

    fun currentUserId(): String? = auth.currentUser?.uid

    fun signUp(
        name: String,
        email: String,
        password: String,
        role: String,
        idNumber: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val idKey = idNumber.trim()
        if (idKey.isBlank()) {
            onResult(false, "ID number is required")
            return
        }
        db.collection("users")
            .whereEqualTo("idNumber", idKey)
            .limit(1)
            .get()
            .addOnSuccessListener { taken ->
                if (!taken.isEmpty) {
                    onResult(false, "This ID number is already registered")
                    return@addOnSuccessListener
                }
                auth.createUserWithEmailAndPassword(email, password)
                    .addOnSuccessListener { result ->
                        val uid = result.user?.uid ?: run {
                            onResult(false, "Missing user id")
                            return@addOnSuccessListener
                        }
                        val profile = hashMapOf(
                            "uid" to uid,
                            "name" to name,
                            "email" to email,
                            "role" to role,
                            "idNumber" to idKey,
                            "avatarUrl" to "",
                            "notificationsMuted" to false
                        )
                        db.collection("users").document(uid).set(profile)
                            .addOnSuccessListener { onResult(true, null) }
                            .addOnFailureListener { onResult(false, it.message) }
                    }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun signIn(email: String, password: String, onResult: (Boolean, String?) -> Unit) {
        auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun signOut() = auth.signOut()

    fun getCurrentProfile(onResult: (UserProfile?) -> Unit) {
        val uid = currentUserId() ?: run {
            onResult(null)
            return
        }
        db.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                val p = mapUserProfile(doc, uid)
                onResult(
                    p.copy(
                        email = p.email.ifBlank { auth.currentUser?.email.orEmpty() },
                    )
                )
            }
            .addOnFailureListener { onResult(null) }
    }

    fun findStudentsByIdNumberPrefix(idPrefix: String, onResult: (List<UserProfile>) -> Unit) {
        val key = idPrefix.trim()
        if (key.isBlank()) {
            onResult(emptyList())
            return
        }
        db.collection("users")
            .whereGreaterThanOrEqualTo("idNumber", key)
            .whereLessThanOrEqualTo("idNumber", key + "\uf8ff")
            .limit(10)
            .get()
            .addOnSuccessListener { snap ->
                val list = snap.documents
                    .map { mapUserProfile(it, it.id) }
                    .filter { it.role == "student" && it.idNumber.startsWith(key) }
                    .take(10)
                onResult(list)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun findUserByIdNumber(idNumber: String, onResult: (UserProfile?) -> Unit) {
        findStudentsByIdNumberPrefix(idNumber) { onResult(it.firstOrNull()) }
    }

    fun updateProfile(
        name: String,
        avatarUrl: String,
        notificationsMuted: Boolean,
        idNumber: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val uid = currentUserId() ?: run {
            onResult(false, "Not signed in")
            return
        }
        val idKey = idNumber.trim()
        if (idKey.isBlank()) {
            onResult(false, "ID number cannot be empty")
            return
        }
        db.collection("users")
            .whereEqualTo("idNumber", idKey)
            .limit(1)
            .get()
            .addOnSuccessListener { snap ->
                val other = snap.documents.firstOrNull()
                if (other != null && other.id != uid) {
                    onResult(false, "This ID number is already in use")
                    return@addOnSuccessListener
                }
                val data: Map<String, Any> = hashMapOf(
                    "name" to name,
                    "avatarUrl" to avatarUrl,
                    "notificationsMuted" to notificationsMuted,
                    "idNumber" to idKey
                )
                db.collection("users").document(uid)
                    .update(data)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun createClassSession(
        courseName: String,
        professorName: String,
        dayOfWeek: String,
        startTime: String,
        endTime: String,
        location: String,
        teacherId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val data = hashMapOf(
            "courseName" to courseName,
            "professorName" to professorName,
            "dayOfWeek" to dayOfWeek,
            "startTime" to startTime,
            "endTime" to endTime,
            "location" to location,
            "teacherId" to teacherId
        )
        db.collection("class_sessions").add(data)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun updateClassSession(
        classSessionId: String,
        teacherId: String,
        courseName: String,
        professorName: String,
        dayOfWeek: String,
        startTime: String,
        endTime: String,
        location: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val ref = db.collection("class_sessions").document(classSessionId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Class not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("teacherId") != teacherId) {
                    onResult(false, "You can only edit your own classes")
                    return@addOnSuccessListener
                }
                val data: Map<String, Any> = hashMapOf(
                    "courseName" to courseName,
                    "professorName" to professorName,
                    "dayOfWeek" to dayOfWeek,
                    "startTime" to startTime,
                    "endTime" to endTime,
                    "location" to location
                )
                ref.update(data)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun deleteClassSession(classSessionId: String, teacherId: String, onResult: (Boolean, String?) -> Unit) {
        val ref = db.collection("class_sessions").document(classSessionId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Class not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("teacherId") != teacherId) {
                    onResult(false, "You can only delete your own classes")
                    return@addOnSuccessListener
                }
                db.collection("class_students")
                    .whereEqualTo("classSessionId", classSessionId)
                    .get()
                    .addOnSuccessListener { stSnap ->
                        val batch = db.batch()
                        stSnap.documents.forEach { batch.delete(it.reference) }
                        batch.delete(ref)
                        batch.commit()
                            .addOnSuccessListener { onResult(true, null) }
                            .addOnFailureListener { onResult(false, it.message) }
                    }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun removeStudentFromClass(
        classSessionId: String,
        studentId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        db.collection("class_students").document("${classSessionId}_$studentId")
            .delete()
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun updateStudentInClass(
        classSessionId: String,
        studentId: String,
        studentName: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        db.collection("class_students").document("${classSessionId}_$studentId")
            .update("studentName", studentName.trim())
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun loadClassSessions(onResult: (List<ClassSession>) -> Unit) {
        db.collection("class_sessions")
            .orderBy("dayOfWeek", Query.Direction.ASCENDING)
            .get()
            .addOnSuccessListener { snapshot ->
                val items = snapshot.documents.map { d -> mapClassSession(d) }
                onResult(items)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun loadClassSessionsForTeacher(teacherId: String, onResult: (List<ClassSession>) -> Unit) {
        db.collection("class_sessions")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { snapshot ->
                val items = snapshot.documents.map { d -> mapClassSession(d) }
                    .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
                onResult(items)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun loadClassSessionsForStudent(studentId: String, onResult: (List<ClassSession>) -> Unit) {
        db.collection("class_students")
            .whereEqualTo("studentId", studentId)
            .get()
            .addOnSuccessListener { snap ->
                val ids = snap.documents.mapNotNull { it.getString("classSessionId") }.distinct()
                if (ids.isEmpty()) {
                    onResult(emptyList())
                    return@addOnSuccessListener
                }
                fetchClassSessionsByIds(ids, onResult)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    private fun fetchClassSessionsByIds(
        ids: List<String>,
        onResult: (List<ClassSession>) -> Unit
    ) {
        val unique = ids.distinct()
        val results = mutableListOf<ClassSession>()
        val chunks = unique.chunked(10)
        fun loadChunk(i: Int) {
            if (i >= chunks.size) {
                onResult(results.sortedWith(compareBy({ it.dayOfWeek }, { it.startTime })))
                return
            }
            db.collection("class_sessions")
                .whereIn(FieldPath.documentId(), chunks[i])
                .get()
                .addOnSuccessListener { s ->
                    results.addAll(s.documents.map { d -> mapClassSession(d) })
                    loadChunk(i + 1)
                }
                .addOnFailureListener { onResult(results) }
        }
        loadChunk(0)
    }

    private fun mapUserProfile(doc: DocumentSnapshot, uidFallback: String): UserProfile =
        UserProfile(
            uid = doc.getString("uid") ?: uidFallback,
            name = doc.getString("name") ?: "",
            email = doc.getString("email") ?: "",
            role = doc.getString("role") ?: "student",
            avatarUrl = doc.getString("avatarUrl") ?: "",
            notificationsMuted = doc.getBoolean("notificationsMuted") ?: false,
            idNumber = doc.getString("idNumber") ?: ""
        )

    private fun mapClassSession(d: DocumentSnapshot): ClassSession =
        ClassSession(
            id = d.id,
            courseName = d.getString("courseName") ?: "",
            professorName = d.getString("professorName") ?: "",
            dayOfWeek = d.getString("dayOfWeek") ?: "",
            startTime = d.getString("startTime") ?: "",
            endTime = d.getString("endTime") ?: "",
            location = d.getString("location") ?: "",
            teacherId = d.getString("teacherId") ?: ""
        )

    private fun mapOfficeHourSlotFromDocument(d: DocumentSnapshot): OfficeHourSlot =
        OfficeHourSlot(
            id = d.id,
            teacherId = d.getString("teacherId") ?: "",
            teacherName = d.getString("teacherName") ?: "",
            date = d.getString("date") ?: "",
            startTime = d.getString("startTime") ?: "",
            endTime = d.getString("endTime") ?: "",
            mode = d.getString("mode") ?: "in_person",
            locationOrLink = d.getString("locationOrLink") ?: "",
            status = d.getString("status") ?: "available",
            scheduleType = d.getString("scheduleType") ?: "one_off",
            dayOfWeek = d.getString("dayOfWeek") ?: ""
        )

    fun getOfficeHourSlot(slotId: String, onResult: (OfficeHourSlot?) -> Unit) {
        db.collection("office_hour_slots").document(slotId).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(null)
                    return@addOnSuccessListener
                }
                onResult(mapOfficeHourSlotFromDocument(doc))
            }
            .addOnFailureListener { onResult(null) }
    }

    fun loadOfficeHourSlotTemplatesForTeacher(
        teacherId: String,
        onResult: (List<OfficeHourSlot>) -> Unit
    ) {
        db.collection("office_hour_slots")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { snap ->
                val list = snap.documents.map { mapOfficeHourSlotFromDocument(it) }
                    .sortedWith(
                        compareBy<OfficeHourSlot> { it.scheduleType }
                            .thenBy { it.dayOfWeek }
                            .thenBy { it.date }
                            .thenBy { it.startTime }
                    )
                onResult(list)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun createOfficeHourSlot(
        teacherId: String,
        teacherName: String,
        scheduleType: String,
        date: String,
        dayOfWeek: String,
        startTime: String,
        endTime: String,
        mode: String,
        locationOrLink: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val normalizedType = if (scheduleType == "weekly") "weekly" else "one_off"
        val data = hashMapOf<String, Any>(
            "teacherId" to teacherId,
            "teacherName" to teacherName,
            "startTime" to startTime,
            "endTime" to endTime,
            "mode" to mode,
            "locationOrLink" to locationOrLink,
            "status" to "available",
            "scheduleType" to normalizedType
        )
        if (normalizedType == "weekly") {
            data["dayOfWeek"] = dayOfWeek.trim()
            data["date"] = ""
        } else {
            data["date"] = date.trim()
            data["dayOfWeek"] = ""
        }
        db.collection("office_hour_slots").add(data)
            .addOnSuccessListener {
                val summary = if (normalizedType == "weekly") {
                    "every $dayOfWeek ($startTime-$endTime)"
                } else {
                    "on $date ($startTime-$endTime)"
                }
                createNotification(
                    audience = "student",
                    title = "New office hour available",
                    message = "$teacherName added office hours $summary."
                )
                onResult(true, null)
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun updateOfficeHourSlot(
        slotId: String,
        teacherId: String,
        teacherName: String,
        scheduleType: String,
        date: String,
        dayOfWeek: String,
        startTime: String,
        endTime: String,
        mode: String,
        locationOrLink: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val ref = db.collection("office_hour_slots").document(slotId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Slot not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("teacherId") != teacherId) {
                    onResult(false, "You can only edit your own office hours")
                    return@addOnSuccessListener
                }
                val normalizedType = if (scheduleType == "weekly") "weekly" else "one_off"
                val data = hashMapOf<String, Any>(
                    "teacherName" to teacherName,
                    "startTime" to startTime,
                    "endTime" to endTime,
                    "mode" to mode,
                    "locationOrLink" to locationOrLink,
                    "scheduleType" to normalizedType
                )
                if (normalizedType == "weekly") {
                    data["dayOfWeek"] = dayOfWeek.trim()
                    data["date"] = ""
                } else {
                    data["date"] = date.trim()
                    data["dayOfWeek"] = ""
                }
                ref.update(data)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun deleteOfficeHourSlot(slotId: String, teacherId: String, onResult: (Boolean, String?) -> Unit) {
        val ref = db.collection("office_hour_slots").document(slotId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Slot not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("teacherId") != teacherId) {
                    onResult(false, "You can only delete your own office hours")
                    return@addOnSuccessListener
                }
                db.collection("bookings")
                    .whereEqualTo("slotId", slotId)
                    .get()
                    .addOnSuccessListener { books ->
                        val batch = db.batch()
                        books.documents.forEach { batch.delete(it.reference) }
                        batch.delete(ref)
                        batch.commit()
                            .addOnSuccessListener { onResult(true, null) }
                            .addOnFailureListener { onResult(false, it.message) }
                    }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun loadAvailableSlots(onResult: (List<OfficeHourSlot>) -> Unit) {
        db.collection("office_hour_slots").get()
            .addOnSuccessListener { slotsSnap ->
                db.collection("bookings").get()
                    .addOnSuccessListener { bookSnap ->
                        val blockedKeys = mutableSetOf<String>()
                        for (d in bookSnap.documents) {
                            val st = d.getString("status") ?: ""
                            if (st != "requested" && st != "approved") continue
                            val key = bookingOccurrenceKey(d) ?: continue
                            blockedKeys.add(key)
                        }
                        val today = LocalDate.now()
                        val expanded = mutableListOf<OfficeHourSlot>()
                        for (d in slotsSnap.documents) {
                            val base = mapOfficeHourSlotFromDocument(d)
                            val scheduleType = base.scheduleType
                            val status = base.status
                            if (scheduleType == "weekly") {
                                val dow = parseDayOfWeek(base.dayOfWeek) ?: continue
                                val dates = nextWeeklyOccurrences(dow, today, weeksAhead)
                                for (occ in dates) {
                                    if (occ.isBefore(today)) continue
                                    val occStr = occ.format(ISO_DATE)
                                    val key = slotOccurrenceKey(base.id, occStr)
                                    if (key in blockedKeys) continue
                                    expanded.add(
                                        base.copy(
                                            occurrenceDate = occStr,
                                            date = occStr
                                        )
                                    )
                                }
                            } else {
                                if (status == "reserved") continue
                                val occStr = base.date.trim()
                                if (occStr.isBlank()) continue
                                val occDate = parseLocalDateOrNull(occStr) ?: continue
                                if (occDate.isBefore(today)) continue
                                val key = slotOccurrenceKey(base.id, occStr)
                                if (key in blockedKeys) continue
                                expanded.add(
                                    base.copy(
                                        occurrenceDate = occStr,
                                        scheduleType = "one_off"
                                    )
                                )
                            }
                        }
                        expanded.sortWith(
                            compareBy<OfficeHourSlot> { it.effectiveDate() }
                                .thenBy { it.startTime }
                        )
                        onResult(expanded)
                    }
                    .addOnFailureListener { onResult(emptyList()) }
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun loadAvailableSlotsForStudent(studentId: String, onResult: (List<OfficeHourSlot>) -> Unit) {
        loadClassSessionsForStudent(studentId) { sessions ->
            val teacherIds = sessions.map { it.teacherId }.filter { it.isNotBlank() }.toSet()
            if (teacherIds.isEmpty()) {
                onResult(emptyList())
                return@loadClassSessionsForStudent
            }
            loadAvailableSlots { slots ->
                onResult(slots.filter { it.teacherId in teacherIds })
            }
        }
    }

    fun requestBooking(
        slot: OfficeHourSlot,
        studentId: String,
        studentName: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val occurrenceDate = slot.occurrenceDate.ifBlank { slot.date }.trim()
        if (occurrenceDate.isBlank()) {
            onResult(false, "Invalid office hour date")
            return
        }
        val key = slotOccurrenceKey(slot.id, occurrenceDate)
        db.collection("bookings")
            .whereEqualTo("slotId", slot.id)
            .get()
            .addOnSuccessListener { snap ->
                val active = snap.documents.filter {
                    val st = it.getString("status") ?: ""
                    if (st != "requested" && st != "approved") return@filter false
                    val docKey = bookingOccurrenceKey(it)
                    docKey == key
                }
                if (active.any { it.getString("studentId") == studentId }) {
                    onResult(false, "You already have a booking for this time slot")
                    return@addOnSuccessListener
                }
                if (active.isNotEmpty()) {
                    onResult(false, "This time slot is already booked")
                    return@addOnSuccessListener
                }
                val booking = hashMapOf(
                    "slotId" to slot.id,
                    "teacherId" to slot.teacherId,
                    "teacherName" to slot.teacherName,
                    "studentId" to studentId,
                    "studentName" to studentName,
                    "status" to "requested",
                    "date" to occurrenceDate,
                    "occurrenceDate" to occurrenceDate,
                    "slotOccurrenceKey" to key,
                    "scheduleType" to slot.scheduleType,
                    "startTime" to slot.startTime,
                    "endTime" to slot.endTime,
                    "mode" to slot.mode,
                    "locationOrLink" to slot.locationOrLink
                )
                db.collection("bookings").add(booking)
                    .addOnSuccessListener {
                        createNotification(
                            audience = "teacher",
                            title = "New booking request",
                            message = "$studentName requested office hours with ${slot.teacherName} on $occurrenceDate."
                        )
                        onResult(true, null)
                    }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun loadBookingsForTeacher(teacherId: String, onResult: (List<BookingRequest>) -> Unit) {
        db.collection("bookings")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.map { d -> mapBookingDocument(d) }
                onResult(list)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun loadBookingsForStudent(studentId: String, onResult: (List<BookingRequest>) -> Unit) {
        db.collection("bookings")
            .whereEqualTo("studentId", studentId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.map { d -> mapBookingDocument(d) }
                onResult(list)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun updateBookingStatus(
        booking: BookingRequest,
        status: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        db.collection("bookings").document(booking.id)
            .update("status", status)
            .addOnSuccessListener {
                createNotification(
                    audience = booking.studentId,
                    title = "Booking ${status.uppercase()}",
                    message = "${booking.teacherName} ${status} your booking for ${booking.displayDate()} ${booking.startTime}-${booking.endTime}."
                )
                onResult(true, null)
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun getClassSession(classSessionId: String, onResult: (ClassSession?) -> Unit) {
        db.collection("class_sessions").document(classSessionId).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(null)
                    return@addOnSuccessListener
                }
                onResult(mapClassSession(doc))
            }
            .addOnFailureListener { onResult(null) }
    }

    fun loadStudentsForClass(classSessionId: String, onResult: (List<ClassStudent>) -> Unit) {
        db.collection("class_students")
            .whereEqualTo("classSessionId", classSessionId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.map { d ->
                    ClassStudent(
                        studentId = d.getString("studentId") ?: "",
                        studentName = d.getString("studentName") ?: "",
                        idNumber = d.getString("idNumber") ?: ""
                    )
                }
                onResult(list)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    fun addStudentToClass(
        classSessionId: String,
        studentId: String,
        studentName: String,
        idNumber: String?,
        onResult: (Boolean, String?) -> Unit
    ) {
        val docId = "${classSessionId}_${studentId}"
        val data: Map<String, Any> = hashMapOf(
            "classSessionId" to classSessionId,
            "studentId" to studentId,
            "studentName" to studentName,
            "idNumber" to (idNumber ?: "")
        )
        db.collection("class_students").document(docId).set(data)
            .addOnSuccessListener { onResult(true, null) }
            .addOnFailureListener { onResult(false, it.message) }
    }

    /**
     * Notifications for one class. Only the class teacher and enrolled students may receive results.
     * (Avoids Firestore composite index on classSessionId + createdAt by sorting client-side.)
     */
    fun loadClassNotifications(
        classSessionId: String,
        viewerRole: String,
        viewerUid: String,
        classTeacherId: String,
        enrolledStudentIds: Set<String>,
        onResult: (List<AppNotification>) -> Unit
    ) {
        val isClassTeacher =
            viewerRole == "teacher" && classTeacherId.isNotBlank() && viewerUid == classTeacherId
        val isEnrolledStudent = viewerRole == "student" && viewerUid in enrolledStudentIds
        if (!isClassTeacher && !isEnrolledStudent) {
            onResult(emptyList())
            return
        }

        db.collection("notifications")
            .whereEqualTo("classSessionId", classSessionId)
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.map { d ->
                    AppNotification(
                        id = d.id,
                        audience = d.getString("audience") ?: "all",
                        title = d.getString("title") ?: "",
                        message = d.getString("message") ?: "",
                        classSessionId = d.getString("classSessionId") ?: "",
                        createdAt = d.getLong("createdAt") ?: 0L,
                        createdBy = d.getString("createdBy") ?: ""
                    )
                }.sortedByDescending { it.createdAt }
                val filtered = list.filter { n ->
                    classNotificationVisibleToClassMember(
                        n,
                        viewerUid = viewerUid,
                        isClassTeacher = isClassTeacher,
                        isEnrolledStudent = isEnrolledStudent
                    )
                }
                onResult(filtered)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    private fun classNotificationVisibleToClassMember(
        n: AppNotification,
        viewerUid: String,
        isClassTeacher: Boolean,
        isEnrolledStudent: Boolean
    ): Boolean {
        return when (n.audience) {
            "all" -> isClassTeacher || isEnrolledStudent
            "student" -> isClassTeacher || isEnrolledStudent
            "teacher" -> isClassTeacher
            else -> n.audience == viewerUid && (isClassTeacher || isEnrolledStudent)
        }
    }

    fun createNotification(
        audience: String,
        title: String,
        message: String,
        classSessionId: String? = null,
        onResult: ((Boolean, String?) -> Unit)? = null
    ) {
        val uid = currentUserId().orEmpty()
        val data: Map<String, Any> = hashMapOf(
            "audience" to audience,
            "title" to title,
            "message" to message,
            "createdAt" to System.currentTimeMillis(),
            "createdBy" to uid,
            "classSessionId" to (classSessionId ?: "")
        )
        db.collection("notifications").add(data)
            .addOnSuccessListener { onResult?.invoke(true, null) }
            .addOnFailureListener { onResult?.invoke(false, it.message) }
    }

    fun getNotification(notificationId: String, onResult: (AppNotification?) -> Unit) {
        db.collection("notifications").document(notificationId).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(null)
                    return@addOnSuccessListener
                }
                onResult(
                    AppNotification(
                        id = doc.id,
                        audience = doc.getString("audience") ?: "all",
                        title = doc.getString("title") ?: "",
                        message = doc.getString("message") ?: "",
                        classSessionId = doc.getString("classSessionId") ?: "",
                        createdAt = doc.getLong("createdAt") ?: 0L,
                        createdBy = doc.getString("createdBy") ?: ""
                    )
                )
            }
            .addOnFailureListener { onResult(null) }
    }

    fun updateNotification(
        notificationId: String,
        currentUserId: String,
        title: String,
        message: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val ref = db.collection("notifications").document(notificationId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("createdBy") != currentUserId) {
                    onResult(false, "You can only edit your own notifications")
                    return@addOnSuccessListener
                }
                val data: Map<String, Any> = hashMapOf(
                    "title" to title,
                    "message" to message
                )
                ref.update(data)
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun deleteNotification(
        notificationId: String,
        currentUserId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val ref = db.collection("notifications").document(notificationId)
        ref.get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    onResult(false, "Not found")
                    return@addOnSuccessListener
                }
                if (doc.getString("createdBy") != currentUserId) {
                    onResult(false, "You can only delete your own notifications")
                    return@addOnSuccessListener
                }
                ref.delete()
                    .addOnSuccessListener { onResult(true, null) }
                    .addOnFailureListener { onResult(false, it.message) }
            }
            .addOnFailureListener { onResult(false, it.message) }
    }

    fun notificationVisibleToViewer(
        n: AppNotification,
        role: String,
        uid: String,
        enrolledClassSessionIds: Set<String>?
    ): Boolean {
        val audienceOk = n.audience == "all" ||
            n.audience == role ||
            n.audience == uid ||
            (role == "teacher" && n.createdBy == uid)
        if (!audienceOk) return false
        if (enrolledClassSessionIds == null) return true
        val cid = n.classSessionId.trim()
        if (cid.isEmpty()) return true
        return cid in enrolledClassSessionIds
    }

    fun loadNotifications(
        role: String,
        uid: String,
        enrolledClassSessionIds: Set<String>? = null,
        onResult: (List<AppNotification>) -> Unit
    ) {
        db.collection("notifications").orderBy("createdAt", Query.Direction.DESCENDING).get()
            .addOnSuccessListener { snapshot ->
                val all = snapshot.documents.map { d ->
                    AppNotification(
                        id = d.id,
                        audience = d.getString("audience") ?: "all",
                        title = d.getString("title") ?: "",
                        message = d.getString("message") ?: "",
                        classSessionId = d.getString("classSessionId") ?: "",
                        createdAt = d.getLong("createdAt") ?: 0L,
                        createdBy = d.getString("createdBy") ?: ""
                    )
                }
                val filtered = all.filter {
                    notificationVisibleToViewer(it, role, uid, enrolledClassSessionIds)
                }
                onResult(filtered)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    /**
     * Visible notification count for the signed-in user (respects mute and student enrollment filter).
     */
    fun loadNotificationBadgeCount(onResult: (count: Int, muted: Boolean) -> Unit) {
        getCurrentProfile { profile ->
            if (profile == null) {
                onResult(0, false)
                return@getCurrentProfile
            }
            if (profile.notificationsMuted) {
                onResult(0, true)
                return@getCurrentProfile
            }
            val apply: (List<AppNotification>) -> Unit = { list ->
                onResult(list.size, false)
            }
            if (profile.role == "student") {
                loadClassSessionsForStudent(profile.uid) { sessions ->
                    val enrolled = sessions.map { it.id }.toSet()
                    loadNotifications(profile.role, profile.uid, enrolled, apply)
                }
            } else {
                loadNotifications(profile.role, profile.uid, null, apply)
            }
        }
    }

    private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val weeksAhead: Int = 8

    private fun slotOccurrenceKey(slotId: String, occurrenceDate: String): String =
        "${slotId}_$occurrenceDate"

    private fun bookingOccurrenceKey(d: DocumentSnapshot): String? {
        val existing = d.getString("slotOccurrenceKey")?.trim()
        if (!existing.isNullOrBlank()) return existing
        val sid = d.getString("slotId")?.trim().orEmpty()
        val occ = (d.getString("occurrenceDate") ?: d.getString("date"))?.trim().orEmpty()
        if (sid.isBlank() || occ.isBlank()) return null
        return slotOccurrenceKey(sid, occ)
    }

    private fun mapBookingDocument(d: DocumentSnapshot): BookingRequest {
        val occ = (d.getString("occurrenceDate") ?: d.getString("date")).orEmpty()
        val sid = d.getString("slotId") ?: ""
        val keyStored = d.getString("slotOccurrenceKey")?.trim().orEmpty()
        val key = keyStored.ifBlank {
            if (sid.isNotBlank() && occ.isNotBlank()) slotOccurrenceKey(sid, occ) else ""
        }
        return BookingRequest(
            id = d.id,
            slotId = sid,
            teacherId = d.getString("teacherId") ?: "",
            teacherName = d.getString("teacherName") ?: "",
            studentId = d.getString("studentId") ?: "",
            studentName = d.getString("studentName") ?: "",
            status = d.getString("status") ?: "requested",
            date = d.getString("date") ?: "",
            startTime = d.getString("startTime") ?: "",
            endTime = d.getString("endTime") ?: "",
            mode = d.getString("mode") ?: "",
            locationOrLink = d.getString("locationOrLink") ?: "",
            occurrenceDate = occ,
            slotOccurrenceKey = key
        )
    }

    private fun parseDayOfWeek(raw: String): DayOfWeek? {
        val t = raw.trim().lowercase()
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

    private fun nextWeeklyOccurrences(day: DayOfWeek, from: LocalDate, count: Int): List<LocalDate> {
        var cursor = from.with(TemporalAdjusters.nextOrSame(day))
        val out = ArrayList<LocalDate>(count)
        repeat(count) {
            out.add(cursor)
            cursor = cursor.plusWeeks(1)
        }
        return out
    }

    private fun parseLocalDateOrNull(value: String): LocalDate? =
        try {
            LocalDate.parse(value.trim(), ISO_DATE)
        } catch (_: Exception) {
            null
        }
}

