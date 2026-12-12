package com.institution.idscanner.cloud.data

import android.content.Context
import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed repository. All data lives under users/{uid}/, so one
 * Gmail (Firebase UID) can never see another user's students, attendance
 * or history. Snapshot listeners keep every screen live: a change made on
 * one phone appears on another phone signed in with the same account as
 * soon as it syncs. Firestore's offline persistence (enabled in
 * MainActivity) serves the last synced data when there is no internet.
 */
class CloudRepository(val uid: String) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()

    private fun userDoc() = db.collection("users").document(uid)
    private fun studentsRef() = userDoc().collection("students")
    private fun attendanceRef() = userDoc().collection("attendance")
    private fun dismissalRef() = userDoc().collection("dismissal")
    private fun historyRef() = userDoc().collection("history")
    private fun holidaysRef() = userDoc().collection("holidays")
    private fun guardianLinksRef() = userDoc().collection("guardianLinks")
    private fun examRoutinesRef() = userDoc().collection("examRoutines")
    private fun noticesRef() = userDoc().collection("notices")
    private fun homeworkRef() = userDoc().collection("homework")
    private fun classRoutinesRef() = userDoc().collection("classRoutines")
    private fun feesRef() = userDoc().collection("fees")
    private fun profileRef() = userDoc().collection("settings").document("profile")

    val allStudents: Flow<List<Student>> = callbackFlow {
        val reg = studentsRef().orderBy("name").addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(Student::class.java)?.also {
                    if (it.studentId.isBlank()) it.studentId = doc.id
                }
            }.orEmpty()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    val history: Flow<List<ScanHistory>> = callbackFlow {
        val reg = historyRef().orderBy("scannedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ScanHistory::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Firestore has no LIKE search: filter the live list in memory. */
    fun search(query: String): Flow<List<Student>> {
        val q = query.trim()
        return allStudents.map { list ->
            if (q.isBlank()) list
            else list.filter {
                it.studentId.contains(q, ignoreCase = true) ||
                    it.name.contains(q, ignoreCase = true) ||
                    it.className.contains(q, ignoreCase = true) ||
                    it.roll.contains(q, ignoreCase = true)
            }
        }
    }

    fun attendanceFor(studentId: String): Flow<List<AttendanceRecord>> = callbackFlow {
        val reg = attendanceRef().whereEqualTo("studentId", studentId)
            .orderBy("date").addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(AttendanceRecord::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Live dismissal records for one student, oldest first — mirrors
     *  [attendanceFor]. Snapshot listener keeps the guardian app's
     *  dismissal banner live. */
    fun dismissalFor(studentId: String): Flow<List<DismissalRecord>> = callbackFlow {
        val reg = dismissalRef().whereEqualTo("studentId", studentId)
            .orderBy("date").addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(DismissalRecord::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Live attendance records for ALL students, newest date first —
     *  mirrors [attendanceFor] without the per-student filter. Used by
     *  the home stats row (v1.14): one document per student per day,
     *  so filtering by today's date counts distinct present students. */
    val allAttendance: Flow<List<AttendanceRecord>> = callbackFlow {
        val reg = attendanceRef()
            .orderBy("date", Query.Direction.DESCENDING).addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(AttendanceRecord::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** One-shot read of every attendance record (used by CSV export). */
    suspend fun getAllAttendance(): List<AttendanceRecord> {
        return attendanceRef().get().await().documents.mapNotNull { doc ->
            doc.toObject(AttendanceRecord::class.java)?.also { it.id = doc.id }
        }
    }

    /** Normalises a scanned value (trims spaces, upper-cases) before lookup. */
    suspend fun findByScanned(raw: String): Student? {
        val id = raw.trim().uppercase()
        return getStudent(id) ?: getStudent(raw.trim())
    }

    suspend fun getStudent(id: String): Student? {
        val doc = studentsRef().document(id).get().await()
        if (!doc.exists()) return null
        return doc.toObject(Student::class.java)?.also {
            if (it.studentId.isBlank()) it.studentId = doc.id
        }
    }

    suspend fun recordScan(studentId: String) {
        historyRef().add(ScanHistory(studentId = studentId)).await()
    }

    /** Records today's attendance (Asia/Dhaka). The composite document id
     *  makes repeat scans on the same day idempotent. */
    suspend fun markAttendance(studentId: String, nowMillis: Long = System.currentTimeMillis()) {
        val date = dateString(nowMillis)
        val docId = "${studentId}_$date"
        attendanceRef().document(docId)
            .set(AttendanceRecord(studentId = studentId, date = date, scannedAt = nowMillis))
            .await()
    }

    /** Records today's dismissal ("ছুটির হাজিরা", Asia/Dhaka) in the
     *  SEPARATE dismissal collection. The composite document id makes
     *  repeat scans on the same day idempotent (latest time wins),
     *  exactly like [markAttendance]. Writes NOTHING to attendance
     *  or scan history — the dismissal scan path calls only this. */
    suspend fun markDismissal(studentId: String, nowMillis: Long = System.currentTimeMillis()) {
        val date = dateString(nowMillis)
        val docId = "${studentId}_$date"
        dismissalRef().document(docId)
            .set(DismissalRecord(studentId = studentId, date = date, scannedAt = nowMillis))
            .await()
    }

    /**
     * Saves a student. When [newPhotoUri] is given, the picked photo is
     * uploaded to Firebase Storage first and its download URL is stored as
     * [Student.photoUrl]. Storage is NOT provisioned on the free Spark
     * plan, so when the upload returns null (Storage unavailable/offline)
     * the photo is instead copied into the app's internal storage and
     * that absolute file path is stored — the photo then works on this
     * phone only and does not sync to other phones. When it is null,
     * any existing photoUrl is kept.
     */
    suspend fun upsert(student: Student, newPhotoUri: Uri? = null, context: Context? = null): Student {
        var toSave = student
        if (newPhotoUri != null && context != null) {
            val url = uploadPhoto(student.studentId, newPhotoUri, context)
                ?: savePhotoLocally(student.studentId, newPhotoUri, context)
            if (url != null) toSave = student.copy(photoUrl = url)
        }
        // Capture the previously stored phone AND guardian email BEFORE
        // overwriting, so a phone/email change can move the guardian
        // links (see below). A failed read must not block the save:
        // fall back to "no previous phone/email" and still add the new
        // links.
        val previous = runCatching { getStudent(toSave.studentId) }.getOrNull()
        studentsRef().document(toSave.studentId).set(toSave).await()
        syncGuardianLinkOnSave(toSave, previous?.phone, previous?.guardianEmail)
        return toSave
    }

    suspend fun upsertAll(students: List<Student>) {
        // Capture each student's previously stored phone AND guardian
        // email BEFORE the batch overwrites, so phone/email changes
        // move the guardian links. A failed read must not block the
        // import: that student is then treated as new (its new links
        // are still added).
        val withPrevious = students.map { student ->
            student to runCatching { getStudent(student.studentId) }.getOrNull()
        }
        // WriteBatch caps at 500 writes; chunk larger imports.
        withPrevious.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { (student, _) -> batch.set(studentsRef().document(student.studentId), student) }
            batch.commit().await()
        }
        withPrevious.forEach { (student, previous) ->
            syncGuardianLinkOnSave(student, previous?.phone, previous?.guardianEmail)
        }
    }

    suspend fun delete(student: Student, context: Context? = null) {
        // Use the stored phone/email (authoritative) when they can be
        // read, so the guardian links are cleaned up even if the
        // passed-in copy is stale; fall back to the passed-in values.
        val stored = runCatching { getStudent(student.studentId) }.getOrNull()
        studentsRef().document(student.studentId).delete().await()
        removeFromGuardianLink(normalizeGuardianPhone(stored?.phone ?: student.phone), student.studentId)
        removeFromGuardianEmailLink(normalizeGuardianEmail(stored?.guardianEmail ?: student.guardianEmail), student.studentId)
        deletePhoto(student, context)
    }

    /** Deletes the student's Storage photo, if the stored URL points there,
     *  and the local fallback photo file, if one was saved on this phone. */
    suspend fun deletePhoto(student: Student, context: Context? = null) {
        if (context != null) {
            try {
                localPhotoFile(student.studentId, context).delete()
            } catch (_: Exception) {
                // A missing photo file must not block the delete.
            }
        }
        val url = student.photoUrl
        if (url.isBlank()) return
        if (url.startsWith("/")) {
            // Local fallback path: delete the file itself, no Storage call.
            try {
                java.io.File(url).delete()
            } catch (_: Exception) {
            }
            return
        }
        try {
            if (url.contains("/photos/") || url.contains("firebasestorage")) {
                storage.getReferenceFromUrl(url).delete().await()
            }
        } catch (_: Exception) {
            // A missing or already-deleted photo must not block the delete.
        }
    }

    suspend fun deleteHistory(id: String) {
        historyRef().document(id).delete().await()
    }

    suspend fun clearHistory() {
        val docs = historyRef().get().await().documents
        docs.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    /** Uploads a picked photo to users/{uid}/photos/{studentId}.jpg. */
    suspend fun uploadPhoto(studentId: String, uri: Uri, context: Context): String? {
        return try {
            val ref = storage.reference
                .child("users/$uid/photos/$studentId.jpg")
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            stream.use { ref.putStream(it).await() }
            ref.downloadUrl.await().toString()
        } catch (_: Exception) {
            null
        }
    }

    /** Local fallback photo file: filesDir/photos/{studentId}.jpg */
    private fun localPhotoFile(studentId: String, context: Context): java.io.File {
        val dir = java.io.File(context.filesDir, "photos")
        return java.io.File(dir, "$studentId.jpg")
    }

    /**
     * Local photo fallback, used when the Storage upload fails (Storage
     * is not provisioned on the free Spark plan). Copies the picked
     * image into internal storage and returns its absolute path, or null
     * if the copy fails — the caller then keeps the previous photoUrl.
     */
    private fun savePhotoLocally(studentId: String, uri: Uri, context: Context): String? {
        return try {
            val outFile = localPhotoFile(studentId, context)
            outFile.parentFile?.mkdirs()
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { src ->
                outFile.outputStream().use { dst -> src.copyTo(dst) }
            }
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    // ---- Holidays ----

    /** Live list of holidays, oldest date first. Document id = date. */
    val holidays: Flow<List<Holiday>> = callbackFlow {
        val reg = holidaysRef().orderBy("date").addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(Holiday::class.java)?.also {
                    if (it.date.isBlank()) it.date = doc.id
                }
            }.orEmpty()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    /** Adds (or overwrites, for the same date) a holiday. The caller
     *  validates that [holiday.date] is "yyyy-MM-dd" and the title is
     *  non-blank; the date is stored both as document id and field. */
    suspend fun addHoliday(holiday: Holiday) {
        val date = holiday.date.trim()
        holidaysRef().document(date).set(Holiday(date = date, title = holiday.title.trim())).await()
    }

    suspend fun deleteHoliday(date: String) {
        holidaysRef().document(date.trim()).delete().await()
    }

    // ---- Exam routines, notices, homework, class routines (v1.9) ----
    //
    // Admin-only entry screens (inside the PIN-gated Admin section)
    // write these collections; the guardian app reads them (see
    // firestore.rules). Document ids are auto-generated and mirrored
    // onto each model's @Exclude `id` field when read, exactly like
    // ScanHistory/AttendanceRecord above. All fields are trimmed on
    // write, following addHoliday above.

    /** Live list of exam routines, earliest date first. */
    val examRoutines: Flow<List<ExamRoutine>> = callbackFlow {
        val reg = examRoutinesRef().orderBy("date").addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(ExamRoutine::class.java)?.also { it.id = doc.id }
            }.orEmpty()
            trySend(list.sortedWith(compareBy<ExamRoutine>({ it.date }, { it.examName }, { it.subject })))
        }
        awaitClose { reg.remove() }
    }

    suspend fun addExamRoutine(routine: ExamRoutine) {
        examRoutinesRef().add(
            ExamRoutine(
                year = routine.year.trim(), examName = routine.examName.trim(),
                subject = routine.subject.trim(), date = routine.date.trim(),
                time = routine.time.trim()
            )
        ).await()
    }

    suspend fun updateExamRoutine(routine: ExamRoutine) {
        val id = routine.id.trim()
        if (id.isBlank()) return
        examRoutinesRef().document(id).set(
            ExamRoutine(
                year = routine.year.trim(), examName = routine.examName.trim(),
                subject = routine.subject.trim(), date = routine.date.trim(),
                time = routine.time.trim()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteExamRoutine(id: String) {
        val trimmed = id.trim()
        if (trimmed.isBlank()) return
        examRoutinesRef().document(trimmed).delete().await()
    }

    /** Live list of notices, newest first (by server timestamp). */
    val notices: Flow<List<Notice>> = callbackFlow {
        val reg = noticesRef().orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Notice::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Adds a notice. [Notice.createdAt] is always the Firestore server
     * timestamp (FieldValue.serverTimestamp), so the stored value is
     * a real Timestamp in Firestore, never a phone clock value.
     */
    suspend fun addNotice(notice: Notice) {
        noticesRef().add(
            mapOf(
                "title" to notice.title.trim(),
                "body" to notice.body.trim(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /**
     * Updates a notice's title/body only: `createdAt` is never
     * overwritten, so the original creation time is kept.
     */
    suspend fun updateNotice(notice: Notice) {
        val id = notice.id.trim()
        if (id.isBlank()) return
        noticesRef().document(id).set(
            mapOf(
                "title" to notice.title.trim(),
                "body" to notice.body.trim()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteNotice(id: String) {
        val trimmed = id.trim()
        if (trimmed.isBlank()) return
        noticesRef().document(trimmed).delete().await()
    }

    /** Live list of homework, newest date first. */
    val homework: Flow<List<Homework>> = callbackFlow {
        val reg = homeworkRef().orderBy("date", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Homework::class.java)?.also { it.id = doc.id }
                }.orEmpty()
                trySend(
                    list.sortedWith(
                        compareByDescending<Homework> { it.date }
                            .thenBy { it.className }.thenBy { it.subject }
                    )
                )
            }
        awaitClose { reg.remove() }
    }

    suspend fun addHomework(item: Homework) {
        homeworkRef().add(
            Homework(
                className = item.className.trim(), subject = item.subject.trim(),
                details = item.details.trim(), date = item.date.trim()
            )
        ).await()
    }

    suspend fun updateHomework(item: Homework) {
        val id = item.id.trim()
        if (id.isBlank()) return
        homeworkRef().document(id).set(
            Homework(
                className = item.className.trim(), subject = item.subject.trim(),
                details = item.details.trim(), date = item.date.trim()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteHomework(id: String) {
        val trimmed = id.trim()
        if (trimmed.isBlank()) return
        homeworkRef().document(trimmed).delete().await()
    }

    /**
     * Live list of class routines, ordered by day (Saturday first,
     * Friday last — see CLASS_ROUTINE_DAY_ORDER), then class, then
     * time. The day ordering is done on the client so no composite
     * Firestore index is needed.
     */
    val classRoutines: Flow<List<ClassRoutine>> = callbackFlow {
        val reg = classRoutinesRef().addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(ClassRoutine::class.java)?.also { it.id = doc.id }
            }.orEmpty()
            trySend(
                list.sortedWith(
                    compareBy<ClassRoutine>(
                        { CLASS_ROUTINE_DAY_ORDER.indexOf(it.dayOfWeek).takeIf { idx -> idx >= 0 } ?: Int.MAX_VALUE },
                        { it.className },
                        { it.time }
                    )
                )
            )
        }
        awaitClose { reg.remove() }
    }

    suspend fun addClassRoutine(routine: ClassRoutine) {
        classRoutinesRef().add(
            ClassRoutine(
                className = routine.className.trim(), dayOfWeek = routine.dayOfWeek.trim(),
                subject = routine.subject.trim(), time = routine.time.trim()
            )
        ).await()
    }

    suspend fun updateClassRoutine(routine: ClassRoutine) {
        val id = routine.id.trim()
        if (id.isBlank()) return
        classRoutinesRef().document(id).set(
            ClassRoutine(
                className = routine.className.trim(), dayOfWeek = routine.dayOfWeek.trim(),
                subject = routine.subject.trim(), time = routine.time.trim()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteClassRoutine(id: String) {
        val trimmed = id.trim()
        if (trimmed.isBlank()) return
        classRoutinesRef().document(trimmed).delete().await()
    }

    // ---- Fees (v1.11) ----
    //
    // Record-keeping only: the PIN-gated Admin "বেতন ও ফি" screen
    // writes these; the guardian app reads them (see firestore.rules).
    // Document id is "{studentId}_{monthKey}_{kind}", so saving the
    // same student/month/kind always overwrites the SAME document
    // and never duplicates. All fields are trimmed/normalised on
    // write, following the v1.9 collections above.

    /** Live list of all fee records (every month, both kinds). The
     *  UI filters to the selected month and sorts students on the
     *  client, so no composite Firestore index is needed. */
    val fees: Flow<List<FeeRecord>> = callbackFlow {
        val reg = feesRef().addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(FeeRecord::class.java)?.also { it.id = doc.id }
            }.orEmpty()
            trySend(
                list.sortedWith(
                    compareBy<FeeRecord>({ it.monthKey }, { it.studentId }, { it.kind })
                )
            )
        }
        awaitClose { reg.remove() }
    }

    /**
     * Saves (creates or overwrites) one fee record. [record.amount]
     * is clamped to >= 0. [record.paidAt] is managed here, never
     * taken from the caller: it is set to the server timestamp when
     * a record first becomes paid, kept when an already-paid record
     * is re-saved still paid, and deleted when a record becomes
     * unpaid. [record.updatedAt] is always the server timestamp.
     * A blank student id, month key or unknown kind is ignored.
     */
    suspend fun saveFeeRecord(record: FeeRecord) {
        val studentId = record.studentId.trim()
        val monthKey = record.monthKey.trim()
        val kind = record.kind.trim()
        if (studentId.isBlank() || monthKey.isBlank()) return
        if (kind != FEE_KIND_MONTHLY && kind != FEE_KIND_EXAM) return
        val amount = record.amount.coerceAtLeast(0L)
        val docId = "${studentId}_${monthKey}_$kind"
        val ref = feesRef().document(docId)
        val wasPaid = runCatching { ref.get().await().getBoolean("paid") }.getOrNull() ?: false
        val data = mutableMapOf<String, Any>(
            "studentId" to studentId,
            "kind" to kind,
            "monthKey" to monthKey,
            "amount" to amount,
            "paid" to record.paid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        when {
            record.paid && !wasPaid -> data["paidAt"] = FieldValue.serverTimestamp()
            !record.paid -> data["paidAt"] = FieldValue.delete()
            // Already paid and still paid: omit paidAt so the merge
            // keeps the original payment time.
        }
        ref.set(data, SetOptions.merge()).await()
    }

    // ---- Guardian links (users/{uid}/guardianLinks/{E.164 phone or email}) ----
    //
    // Phone-keyed links are kept in sync with Student.phone by every
    // save/delete path in this repository (upsert, upsertAll, delete,
    // and the first-login seed in ensureProfile). No student,
    // attendance or history schema changes: the phone link doc only
    // mirrors {phone, studentIds[]}.
    //
    // Email-keyed links are written IN ADDITION to the phone-keyed
    // doc whenever Student.guardianEmail is non-empty: doc id = the
    // lowercased, trimmed email, mirroring {email, studentIds[],
    // phone}. They are kept in sync by the same save/delete paths.
    // Pre-existing students gain an email link only when next
    // saved/edited/imported — there is no backfill.

    /**
     * Keeps the guardian link(s) correct after a student save.
     * [previousPhone] is the phone stored before this save (null for a
     * new student): when it differs from the new phone, the student id
     * is removed from the old phone's link and added to the new one.
     * A blank new phone only removes the old link.
     *
     * [previousEmail] is the guardian email stored before this save:
     * the same move/add/remove logic runs for the email-keyed link,
     * in addition to the phone link above. Re-adding to the (possibly
     * unchanged) email link on every save also refreshes its stored
     * phone when the phone changes.
     */
    private suspend fun syncGuardianLinkOnSave(student: Student, previousPhone: String?, previousEmail: String? = null) {
        val oldPhone = normalizeGuardianPhone(previousPhone)
        val newPhone = normalizeGuardianPhone(student.phone)
        if (oldPhone != null && oldPhone != newPhone) {
            removeFromGuardianLink(oldPhone, student.studentId)
        }
        if (newPhone != null) {
            addToGuardianLink(newPhone, student.studentId)
        }
        val oldEmail = normalizeGuardianEmail(previousEmail)
        val newEmail = normalizeGuardianEmail(student.guardianEmail)
        if (oldEmail != null && oldEmail != newEmail) {
            removeFromGuardianEmailLink(oldEmail, student.studentId)
        }
        if (newEmail != null) {
            // Guardian-email verification (v1.18): a NEW or CHANGED
            // email is written pending (verified=false) and only
            // becomes active when the admin enters the 6-digit code
            // sent to that email (see GuardianVerifyClient /
            // verify.php). An UNCHANGED email keeps whatever
            // `verified` value its link doc already has: passing
            // null omits the field from the merge, so a verified
            // link is never reset by re-saving, and a link doc
            // with no `verified` field at all (every link written
            // before v1.18) stays grandfathered as verified.
            // A null previous email (a brand-new student) counts
            // as a new email, so it is written pending too.
            val emailChanged = oldEmail != newEmail
            addToGuardianEmailLink(
                newEmail,
                student.studentId,
                newPhone ?: student.phone.trim(),
                verified = if (emailChanged) false else null
            )
        }
    }

    /**
     * Whether the email-keyed link doc for [email] is pending
     * verification: true ONLY when the doc exists and its
     * `verified` field is explicitly false. A missing doc, a
     * missing field (pre-v1.18 links) or `verified=true` all
     * count as verified, so old links keep working.
     * A failed read returns false (verified) rather than blocking
     * the save flow: the dialog simply is not shown, and the
     * pending state can be re-checked from the profile screen.
     */
    suspend fun isGuardianEmailPending(email: String): Boolean {
        val normalised = normalizeGuardianEmail(email) ?: return false
        return runCatching {
            val snap = guardianLinksRef().document(normalised).get().await()
            if (!snap.exists()) false else snap.getBoolean("verified") == false
        }.getOrDefault(false)
    }

    /**
     * Marks the email-keyed link doc for [email] verified, after
     * the verify endpoint has accepted the code. Merge-only, so
     * studentIds / phone / fcmTokens are untouched. A no-op when
     * the doc does not exist (nothing to activate).
     */
    suspend fun markGuardianEmailVerified(email: String): Boolean {
        val normalised = normalizeGuardianEmail(email) ?: return false
        return runCatching {
            val ref = guardianLinksRef().document(normalised)
            if (!ref.get().await().exists()) return false
            ref.set(mapOf("verified" to true), SetOptions.merge()).await()
            true
        }.getOrDefault(false)
    }

    /** Merges [studentId] into the link doc for [phone], creating the
     *  doc ({phone, studentIds[]}) when it does not exist yet.
     *  arrayUnion is idempotent, so re-saving the same student is safe. */
    private suspend fun addToGuardianLink(phone: String, studentId: String) {
        guardianLinksRef().document(phone).set(
            mapOf(
                "phone" to phone,
                "studentIds" to FieldValue.arrayUnion(studentId)
            ),
            SetOptions.merge()
        ).await()
    }

    /** Removes [studentId] from the link doc for [phone], deleting the
     *  doc when its studentIds array becomes empty. A missing doc is
     *  not an error (nothing to remove). */
    private suspend fun removeFromGuardianLink(phone: String?, studentId: String) {
        if (phone.isNullOrBlank()) return
        val ref = guardianLinksRef().document(phone)
        try {
            ref.update("studentIds", FieldValue.arrayRemove(studentId)).await()
        } catch (_: Exception) {
            // No such link doc: nothing to remove.
            return
        }
        val snap = ref.get().await()
        val remaining = snap.get("studentIds") as? List<*>
        if (!snap.exists() || remaining.isNullOrEmpty()) {
            ref.delete().await()
        }
    }

    // ---- Email-keyed guardian links (users/{uid}/guardianLinks/{email}) ----
    //
    // Written IN ADDITION to the phone-keyed doc above, never instead
    // of it. The phone-keyed functions are unchanged.

    /** Merges [studentId] into the link doc for [email], creating the
     *  doc ({email, studentIds[], phone}) when it does not exist yet.
     *  arrayUnion merges with existing ids and never overwrites them,
     *  so re-saving the same student — or another student sharing the
     *  email — is safe. [phone] is the guardian phone when one is
     *  known; it is omitted when blank so a phone-less save cannot
     *  erase a phone stored by another student sharing this email.
     *  [verified] is written only when non-null: false for a new /
     *  changed email (pending verification), null to leave the
     *  existing value untouched (see syncGuardianLinkOnSave). */
    private suspend fun addToGuardianEmailLink(
        email: String,
        studentId: String,
        phone: String,
        verified: Boolean? = null
    ) {
        val data = mutableMapOf<String, Any>(
            "email" to email,
            "studentIds" to FieldValue.arrayUnion(studentId)
        )
        if (phone.isNotBlank()) data["phone"] = phone
        if (verified != null) data["verified"] = verified
        guardianLinksRef().document(email).set(data, SetOptions.merge()).await()
    }

    /** Removes [studentId] from the link doc for [email]. The doc is
     *  deleted only when its studentIds array becomes empty AND no
     *  other student still links that email (checked by querying
     *  students with the same guardianEmail). If that check fails,
     *  the doc is left in place rather than risk deleting a link
     *  another student still needs. A missing doc is not an error. */
    private suspend fun removeFromGuardianEmailLink(email: String?, studentId: String) {
        if (email.isNullOrBlank()) return
        val ref = guardianLinksRef().document(email)
        try {
            ref.update("studentIds", FieldValue.arrayRemove(studentId)).await()
        } catch (_: Exception) {
            // No such link doc: nothing to remove.
            return
        }
        val snap = ref.get().await()
        val remaining = snap.get("studentIds") as? List<*>
        if (snap.exists() && !remaining.isNullOrEmpty()) return
        val otherStudentStillLinks = runCatching {
            studentsRef().whereEqualTo("guardianEmail", email).get().await()
                .documents.any { it.id != studentId }
        }.getOrNull()
        // Delete only on a confirmed "no other student links it".
        // A failed/unknown check (null) leaves the doc in place.
        if (otherStudentStillLinks == false) {
            ref.delete().await()
        }
    }

    // ---- Profile (institution name + admin PIN, per user) ----

    val profile: Flow<UserProfile> = callbackFlow {
        val reg = profileRef().addSnapshotListener { snap, _ ->
            trySend(snap?.toObject(UserProfile::class.java) ?: UserProfile())
        }
        awaitClose { reg.remove() }
    }

    suspend fun setInstitutionName(name: String) {
        profileRef().set(
            mapOf("institutionName" to name),
            com.google.firebase.firestore.SetOptions.merge()
        ).await()
    }

    suspend fun setAdminPin(pin: String) {
        profileRef().set(
            mapOf("adminPin" to pin),
            com.google.firebase.firestore.SetOptions.merge()
        ).await()
    }

    /**
     * First-login setup: creates the profile document (with the signed-in
     * email) and seeds the same 5 demo students as the offline app, once
     * per user. Existing users are untouched.
     */
    suspend fun ensureProfile(email: String) {
        val snap = profileRef().get().await()
        if (snap.exists()) return
        val demo = listOf(
            Student("STD-1001", "আব্দুল্লাহ আল মামুন", "মোঃ আব্দুল করিম", "ফাতেমা বেগম", "দশম", "01", "2025-26", "ক", "01700000001"),
            Student("STD-1002", "ফারজানা আক্তার", "মোঃ ফজলুল হক", "শাহনাজ বেগম", "নবম", "05", "2025-26", "খ", "01700000002"),
            Student("STD-1003", "মোঃ রাকিব হাসান", "মোঃ আনোয়ার হোসেন", "রোকেয়া বেগম", "অষ্টম", "12", "2025-26", "ক", "01700000003"),
            Student("STD-1004", "নুসরাত জাহান", "মোঃ নজরুল ইসলাম", "মরিয়ম বেগম", "সপ্তম", "03", "2025-26", "গ", ""),
            Student("STD-1005", "তানভীর আহমেদ", "মোঃ তাজুল ইসলাম", "আমিনা খাতুন", "ষষ্ঠ", "07", "2025-26", "ক", "01700000005")
        )
        val batch = db.batch()
        batch.set(profileRef(), UserProfile(email = email, seeded = true))
        demo.forEach { batch.set(studentsRef().document(it.studentId), it) }
        // Seed guardian links for the demo students, grouped by phone,
        // so the guardian app sees them from the first login.
        demo.groupBy { normalizeGuardianPhone(it.phone) }.forEach { (phone, students) ->
            if (phone != null) {
                batch.set(
                    guardianLinksRef().document(phone),
                    mapOf(
                        "phone" to phone,
                        "studentIds" to FieldValue.arrayUnion(*students.map { it.studentId }.toTypedArray())
                    ),
                    SetOptions.merge()
                )
            }
        }
        // Seed email-keyed guardian links the same way, in addition to
        // the phone links above. No demo student has a guardianEmail
        // today, so this writes nothing; it stays in sync if demo data
        // ever gains emails.
        demo.groupBy { normalizeGuardianEmail(it.guardianEmail) }.forEach { (email, students) ->
            if (email != null) {
                val seedData = mutableMapOf<String, Any>(
                    "email" to email,
                    "studentIds" to FieldValue.arrayUnion(*students.map { it.studentId }.toTypedArray())
                )
                students.mapNotNull { normalizeGuardianPhone(it.phone) }.firstOrNull()
                    ?.let { seedData["phone"] = it }
                batch.set(guardianLinksRef().document(email), seedData, SetOptions.merge())
            }
        }
        batch.commit().await()
    }

    companion object {
        private val DHAKA: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")

        /** "yyyy-MM-dd" for [millis] in Asia/Dhaka. */
        fun dateString(millis: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = DHAKA
            return fmt.format(Date(millis))
        }

        /**
         * Normalises a guardian phone number to E.164 for use as a
         * guardianLinks document id and in the link's phone field.
         * Returns null for a blank number. Spaces and dashes are
         * stripped; a leading "01..." (Bangladeshi mobile) becomes
         * "+8801..."; "+880..." is kept as-is; any other format is
         * returned trimmed (and space/dash-stripped) as-is.
         */
        fun normalizeGuardianPhone(raw: String?): String? {
            val cleaned = raw?.trim()?.replace(" ", "")?.replace("-", "") ?: return null
            if (cleaned.isBlank()) return null
            if (cleaned.startsWith("01")) return "+880" + cleaned.substring(1)
            return cleaned
        }

        /**
         * Normalises a guardian email for use as a guardianLinks
         * document id and in the link's email field: trimmed and
         * lowercased. Returns null for a blank value or a value that
         * is not a plausible address (no "@", or no "." after the
         * "@"), so an invalid email never creates a link doc. This
         * mirrors the student form's validation.
         */
        fun normalizeGuardianEmail(raw: String?): String? {
            val cleaned = raw?.trim()?.lowercase() ?: return null
            if (cleaned.isBlank()) return null
            val atIndex = cleaned.indexOf("@")
            if (atIndex <= 0) return null
            if (cleaned.indexOf(".", atIndex) <= atIndex + 1) return null
            return cleaned
        }
    }
}
