package com.institution.idscanner.cloud.data

import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

/**
 * Plain Firestore models. Every field has a default value so Firestore's
 * `toObject()` can always construct them. Field names in Firestore match
 * the property names below. No local-database annotations: Firestore is the only
 * source of truth in the cloud variant.
 *
 * Layout in Firestore (per signed-in user, keyed by Firebase UID):
 *   users/{uid}/students/{studentId}
 *   users/{uid}/attendance/{studentId_yyyy-MM-dd}
 *   users/{uid}/dismissal/{studentId_yyyy-MM-dd}
 *   users/{uid}/history/{autoId}
 *   users/{uid}/settings/profile
 *   users/{uid}/holidays/{yyyy-MM-dd}
 *   users/{uid}/guardianLinks/{E.164 phone}
 *   users/{uid}/examRoutines/{autoId}
 *   users/{uid}/notices/{autoId}
 *   users/{uid}/homework/{autoId}
 *   users/{uid}/classRoutines/{autoId}
 *   users/{uid}/fees/{studentId}_{yyyy-MM}_{monthly|exam}
 *   users/{uid}/guardianLinks/{guardian email, lowercased}
 */
data class Student(
    var studentId: String = "",
    var name: String = "",
    var fatherName: String = "",
    var motherName: String = "",
    var className: String = "",
    var roll: String = "",
    var session: String = "",
    var section: String = "",
    var phone: String = "",
    /** Photo location: a Firebase Storage download URL, or (in this
     *  build, where Storage is not enabled) an absolute local file path
     *  on this phone only — or empty. */
    var photoUrl: String = "",
    /**
     * Guardian's email for email-based guardian-app login. Stored in
     * Firestore under the field name `guardianEmail`, always trimmed
     * and lowercased when entered (see the student form / CSV import).
     * Empty means no email login for this student. Kept last so every
     * existing positional Student(...) construction keeps working.
     * CloudRepository mirrors a non-empty value into an email-keyed
     * guardianLinks doc (see GuardianLink.email); pre-existing
     * students gain that link only when next saved/edited/imported.
     */
    var guardianEmail: String = ""
)

data class ScanHistory(
    /** Firestore document id — not stored as a field. */
    @get:Exclude
    var id: String = "",
    var studentId: String = "",
    var scannedAt: Long = System.currentTimeMillis()
)

/**
 * One attendance record per student per day. [date] is "yyyy-MM-dd" in the
 * Asia/Dhaka timezone. The document id is "$studentId_$date", so repeat
 * scans on the same day overwrite the same document and never duplicate.
 */
data class AttendanceRecord(
    @get:Exclude
    var id: String = "",
    var studentId: String = "",
    var date: String = "",
    var scannedAt: Long = System.currentTimeMillis()
)

/**
 * One dismissal ("ছুটির হাজিরা") record per student per day. [date]
 * is "yyyy-MM-dd" in the Asia/Dhaka timezone. The document id is
 * "$studentId_$date", so repeat scans on the same day overwrite the
 * same document and never duplicate — exactly like
 * [AttendanceRecord]. Stored in a SEPARATE collection
 * (users/{uid}/dismissal/...) so a dismissal scan never touches
 * morning attendance or scan history; the guardian app reads it
 * (see firestore.rules) and shows the dismissal time live.
 */
data class DismissalRecord(
    @get:Exclude
    var id: String = "",
    var studentId: String = "",
    var date: String = "",
    var scannedAt: Long = System.currentTimeMillis()
)

/** Per-user profile document: users/{uid}/settings/profile. */
data class UserProfile(
    var institutionName: String = "আপনার প্রতিষ্ঠানের নাম",
    var adminPin: String = "1234",
    /** True once the first-login demo students have been seeded. */
    var seeded: Boolean = false,
    var email: String = ""
)

/**
 * One holiday. Stored at users/{uid}/holidays/{date}, where [date] is
 * "yyyy-MM-dd" (Asia/Dhaka) and is also the document id. [title] is the
 * holiday's name/reason, e.g. "ঈদুল ফিতর".
 */
data class Holiday(
    var date: String = "",
    var title: String = ""
)

/**
 * Display/grouping order for class routines: Saturday first, Friday
 * last. [ClassRoutine.dayOfWeek] is always one of these full Bengali
 * day names, so the guardian app can group by day in this order.
 */
val CLASS_ROUTINE_DAY_ORDER: List<String> = listOf(
    "শনিবার", "রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার"
)

/**
 * One exam-routine entry. Stored at users/{uid}/examRoutines/{autoId};
 * the document id is mirrored onto the @Exclude [id] field when read,
 * like ScanHistory. [year] is the academic year, e.g. "২০২৬-২০২৭";
 * [date] is "yyyy-MM-dd" (Asia/Dhaka). Written only from the
 * PIN-gated Admin section; read by the guardian app.
 */
data class ExamRoutine(
    @get:Exclude
    var id: String = "",
    var year: String = "",
    var examName: String = "",
    var subject: String = "",
    var date: String = "",
    var time: String = ""
)

/**
 * One notice. Stored at users/{uid}/notices/{autoId}. [createdAt] is
 * the Firestore server timestamp set when the notice is created
 * (see CloudRepository.addNotice); it is never overwritten by edits.
 * Written only from the PIN-gated Admin section; read by the
 * guardian app.
 */
data class Notice(
    @get:Exclude
    var id: String = "",
    var title: String = "",
    var body: String = "",
    @ServerTimestamp
    var createdAt: Date? = null
)

/**
 * One homework entry. Stored at users/{uid}/homework/{autoId};
 * [date] is "yyyy-MM-dd" (Asia/Dhaka) and [className] is the class
 * the homework is for. Written only from the PIN-gated Admin
 * section; read by the guardian app (filtered to the linked
 * student's class on the client).
 */
data class Homework(
    @get:Exclude
    var id: String = "",
    var className: String = "",
    var subject: String = "",
    var details: String = "",
    var date: String = ""
)

/**
 * One class-routine entry. Stored at users/{uid}/classRoutines/{autoId}.
 * [dayOfWeek] is always one of the full Bengali day names in
 * [CLASS_ROUTINE_DAY_ORDER] (e.g. "শনিবার"), never an abbreviation.
 * Written only from the PIN-gated Admin section; read by the
 * guardian app, grouped by day in CLASS_ROUTINE_DAY_ORDER order
 * and filtered to the linked student's class on the client.
 */
data class ClassRoutine(
    @get:Exclude
    var id: String = "",
    var className: String = "",
    var dayOfWeek: String = "",
    var subject: String = "",
    var time: String = ""
)

/**
 * One fee record for one student, one month, one kind. Stored at
 * users/{uid}/fees/{studentId}_{monthKey}_{kind}, where [monthKey]
 * is "yyyy-MM" (Asia/Dhaka) and [kind] is "monthly" (মাসিক বেতন)
 * or "exam" (পরীক্ষা ফি). The document id is the key, so saving the
 * same student/month/kind again overwrites the SAME document and
 * never creates a duplicate. [amount] is whole taka (BDT); the
 * monthly default is 500, the exam amount is whatever the admin
 * writes (0 until written). [paid] false means বকেয়া (due);
 * [paidAt] is set (server timestamp) only when a record first
 * becomes paid, and cleared when it becomes unpaid again.
 * [updatedAt] is the Firestore server timestamp of the last write.
 * Written only from the PIN-gated Admin "বেতন ও ফি" screen; read
 * by the guardian app (see firestore.rules). Record-keeping only:
 * no payment is collected in the app.
 */
data class FeeRecord(
    @get:Exclude
    var id: String = "",
    var studentId: String = "",
    var kind: String = FEE_KIND_MONTHLY,
    var monthKey: String = "",
    var amount: Long = 0L,
    var paid: Boolean = false,
    var paidAt: Date? = null,
    @ServerTimestamp
    var updatedAt: Date? = null
)

/** Fee kinds stored in [FeeRecord.kind]. */
const val FEE_KIND_MONTHLY: String = "monthly"
const val FEE_KIND_EXAM: String = "exam"

/** Default monthly fee (BDT) shown for a student with no saved record. */
const val DEFAULT_MONTHLY_FEE: Long = 500L

/**
 * Guardian-to-students link for the guardian app's OTP login. Stored at
 * users/{uid}/guardianLinks/{phone}, where [phone] is the guardian's
 * mobile number normalised to E.164 (see
 * CloudRepository.normalizeGuardianPhone). [studentIds] lists every
 * student whose guardian phone equals [phone]; the doc is deleted when
 * the list becomes empty. The student documents themselves are
 * unchanged — the phone still lives only on [Student.phone].
 *
 * The same collection also holds email-keyed links for email-based
 * guardian login: doc id = the guardian's lowercased, trimmed email,
 * with [email] set to that value, [phone] holding the guardian phone
 * when one is known, and [studentIds] listing every student whose
 * [Student.guardianEmail] equals [email]. Phone-keyed docs have an
 * empty [email]; email-keyed docs are written in addition to (never
 * instead of) the phone-keyed doc.
 */
data class GuardianLink(
    var phone: String = "",
    var studentIds: List<String> = emptyList(),
    /** Guardian email (lowercased, trimmed) for email-keyed docs; empty on phone-keyed docs. */
    var email: String = ""
)
