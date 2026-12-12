package com.institution.idscanner.cloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.institution.idscanner.cloud.auth.AuthManager
import com.institution.idscanner.cloud.data.AttendanceRecord
import com.institution.idscanner.cloud.data.CloudRepository
import com.institution.idscanner.cloud.data.CloudSettings
import com.institution.idscanner.cloud.data.ClassRoutine
import com.institution.idscanner.cloud.data.DismissalRecord
import com.institution.idscanner.cloud.data.ExamRoutine
import com.institution.idscanner.cloud.data.FeeRecord
import com.institution.idscanner.cloud.data.Holiday
import com.institution.idscanner.cloud.data.Homework
import com.institution.idscanner.cloud.data.Notice
import com.institution.idscanner.cloud.data.PushNotifier
import com.institution.idscanner.cloud.data.ScanHistory
import com.institution.idscanner.cloud.data.Student
import com.institution.idscanner.cloud.util.LogoStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(
    private val repo: CloudRepository,
    private val settings: CloudSettings,
    private val auth: AuthManager,
    private val context: Context
) : ViewModel() {
    val students: StateFlow<List<Student>> = repo.allStudents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<ScanHistory>> = repo.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Live attendance records for all students (home stats row, v1.14). */
    val allAttendance: StateFlow<List<AttendanceRecord>> = repo.allAttendance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Live list of holidays (users/{uid}/holidays), oldest date first. */
    val holidays: StateFlow<List<Holiday>> = repo.holidays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Live lists for the PIN-gated Admin content screens (v1.9). */
    val examRoutines: StateFlow<List<ExamRoutine>> = repo.examRoutines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notices: StateFlow<List<Notice>> = repo.notices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val homework: StateFlow<List<Homework>> = repo.homework
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val classRoutines: StateFlow<List<ClassRoutine>> = repo.classRoutines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Live list of fee records for the PIN-gated "বেতন ও ফি" screen (v1.11). */
    val fees: StateFlow<List<FeeRecord>> = repo.fees
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val institutionName = settings.institutionName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val adminPin = settings.adminPin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "1234")

    /** The signed-in Google account's email (read-only; it is the account). */
    val currentUserEmail: StateFlow<String> = auth.currentUser
        .map { it?.email.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), auth.email.orEmpty())

    /** Firebase UID of the signed-in account (the per-account logo key). */
    val accountUid: String get() = auth.uid.orEmpty()

    /** Absolute path of this account's saved logo (LogoStore), or null. */
    private val _logoPath = MutableStateFlow<String?>(null)
    val logoPath: StateFlow<String?> = _logoPath

    init {
        refreshLogo()
    }

    private fun refreshLogo() {
        _logoPath.value = LogoStore.logoPath(context, accountUid)
    }

    /** Copies a picked image into internal storage as this account's logo. */
    fun saveLogo(uri: Uri) = viewModelScope.launch {
        val saved = LogoStore.saveLogo(context, accountUid, uri)
        if (saved != null) _logoPath.value = saved
    }

    /** Removes this account's logo (default icon is used afterwards). */
    fun clearLogo() = viewModelScope.launch {
        LogoStore.clearLogo(context, accountUid)
        _logoPath.value = null
    }

    /** Attendance records for one student, oldest first. */
    fun attendanceFor(studentId: String): Flow<List<AttendanceRecord>> =
        repo.attendanceFor(studentId)

    /** Dismissal ("ছুটির হাজিরা") records for one student, oldest first. */
    fun dismissalFor(studentId: String): Flow<List<DismissalRecord>> =
        repo.dismissalFor(studentId)

    /** Every attendance record, for CSV export (one-shot read). */
    suspend fun getAllAttendance(): List<AttendanceRecord> = repo.getAllAttendance()

    suspend fun markAttendance(studentId: String) {
        repo.markAttendance(studentId)
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query
    val searchResults: StateFlow<List<Student>> = MutableStateFlow(emptyList())

    fun setQuery(q: String) {
        _query.value = q
        viewModelScope.launch {
            (searchResults as MutableStateFlow).value = repo.search(q).first()
        }
    }

    /** Returns the student (or null). On a hit, records both the scan
     *  history entry and today's attendance — unless [record] is false
     *  (info-only scan mode), in which case NOTHING is written. After
     *  a successful attendance write, the push endpoint is told
     *  (fire-and-forget, never blocks this call) so guardians get an
     *  instant FCM notification. */
    suspend fun lookupScanned(raw: String, record: Boolean = true): Student? {
        val student = repo.findByScanned(raw)
        if (student != null && record) {
            repo.recordScan(student.studentId)
            repo.markAttendance(student.studentId)
            PushNotifier.notifyAsync(viewModelScope, student.studentId, PushNotifier.EVENT_ATTENDANCE)
        }
        return student
    }

    /** Returns the student (or null). On a hit, records ONLY today's
     *  dismissal ("ছুটির হাজিরা") — it never calls markAttendance
     *  and never writes a scan-history entry. After a successful
     *  dismissal write, the push endpoint is told (fire-and-forget)
     *  so guardians get an instant dismissal notification. */
    suspend fun lookupDismissal(raw: String): Student? {
        val student = repo.findByScanned(raw)
        if (student != null) {
            repo.markDismissal(student.studentId)
            PushNotifier.notifyAsync(viewModelScope, student.studentId, PushNotifier.EVENT_DISMISSAL)
        }
        return student
    }

    suspend fun getStudent(id: String) = repo.findByScanned(id)

    /**
     * Saves a student. Pass [newPhotoUri] when the user just picked a photo:
     * it is uploaded to Firebase Storage if available, otherwise saved
     * locally on this phone (see CloudRepository.upsert).
     */
    fun saveStudent(student: Student, newPhotoUri: Uri? = null) = viewModelScope.launch {
        repo.upsert(student, newPhotoUri, context)
    }

    /** Suspends until the save finishes, so the caller can check the
     *  verification state of the link the save just wrote before
     *  showing the code dialog (v1.18). */
    suspend fun saveStudentAndWait(student: Student, newPhotoUri: Uri? = null) {
        repo.upsert(student, newPhotoUri, context)
    }

    /** True only when the email link doc exists with verified=false. */
    suspend fun isGuardianEmailPending(email: String): Boolean =
        repo.isGuardianEmailPending(email)

    /** Marks the email link verified after the server accepts the
     *  code. Returns false when the link doc does not exist. */
    suspend fun markGuardianEmailVerified(email: String): Boolean =
        repo.markGuardianEmailVerified(email)

    fun deleteStudent(student: Student) = viewModelScope.launch {
        repo.delete(student, context)
    }

    fun importStudents(list: List<Student>) = viewModelScope.launch { repo.upsertAll(list) }
    fun deleteHistory(id: String) = viewModelScope.launch { repo.deleteHistory(id) }
    fun clearHistory() = viewModelScope.launch { repo.clearHistory() }
    /** Adds/overwrites one holiday (date "yyyy-MM-dd", validated by the UI). */
    fun addHoliday(holiday: Holiday) = viewModelScope.launch { repo.addHoliday(holiday) }
    fun deleteHoliday(date: String) = viewModelScope.launch { repo.deleteHoliday(date) }
    /** Exam routines, notices, homework and class routines (v1.9, Admin-only entry). */
    fun addExamRoutine(routine: ExamRoutine) = viewModelScope.launch { repo.addExamRoutine(routine) }
    fun updateExamRoutine(routine: ExamRoutine) = viewModelScope.launch { repo.updateExamRoutine(routine) }
    fun deleteExamRoutine(id: String) = viewModelScope.launch { repo.deleteExamRoutine(id) }
    fun addNotice(notice: Notice) = viewModelScope.launch { repo.addNotice(notice) }
    fun updateNotice(notice: Notice) = viewModelScope.launch { repo.updateNotice(notice) }
    fun deleteNotice(id: String) = viewModelScope.launch { repo.deleteNotice(id) }
    fun addHomework(item: Homework) = viewModelScope.launch { repo.addHomework(item) }
    fun updateHomework(item: Homework) = viewModelScope.launch { repo.updateHomework(item) }
    fun deleteHomework(id: String) = viewModelScope.launch { repo.deleteHomework(id) }
    fun addClassRoutine(routine: ClassRoutine) = viewModelScope.launch { repo.addClassRoutine(routine) }
    fun updateClassRoutine(routine: ClassRoutine) = viewModelScope.launch { repo.updateClassRoutine(routine) }
    fun deleteClassRoutine(id: String) = viewModelScope.launch { repo.deleteClassRoutine(id) }
    /** Fees (v1.11, Admin-only entry): creates/overwrites one record. */
    fun saveFee(record: FeeRecord) = viewModelScope.launch { repo.saveFeeRecord(record) }
    fun setInstitutionName(name: String) = viewModelScope.launch { settings.setInstitutionName(name) }
    fun setAdminPin(pin: String) = viewModelScope.launch { settings.setAdminPin(pin) }

    /** Intent to launch for Google re-authentication (forgot-PIN flow), or null if not configured. */
    fun pinResetSignInIntent(): Intent? = auth.signInIntent()

    /**
     * Re-authenticates the signed-in user with a fresh Google sign-in.
     * Returns an error message, or null on success.
     */
    suspend fun reauthenticateWithGoogle(data: Intent?): String? = auth.reauthenticateWithGoogle(data)

    /**
     * Writes a new Admin PIN for the signed-in account (forgot-PIN flow,
     * only called after Google re-authentication). Returns an error
     * message, or null on success.
     */
    suspend fun resetAdminPin(pin: String): String? {
        return try {
            settings.setAdminPin(pin)
            null
        } catch (e: Exception) {
            "PIN সেভ হয়নি: ${e.message ?: "অজানা ত্রুটি"}"
        }
    }

    fun signOut() = viewModelScope.launch { auth.signOut() }
}
