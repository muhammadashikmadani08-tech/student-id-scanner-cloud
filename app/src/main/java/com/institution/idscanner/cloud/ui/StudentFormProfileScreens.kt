package com.institution.idscanner.cloud.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.GuardianVerifyClient
import com.institution.idscanner.cloud.data.Student
import kotlinx.coroutines.launch

@Composable
fun StudentFormScreen(vm: AppViewModel, existing: Student?, onDone: () -> Unit) {
    var id by remember { mutableStateOf(existing?.studentId ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var father by remember { mutableStateOf(existing?.fatherName ?: "") }
    var mother by remember { mutableStateOf(existing?.motherName ?: "") }
    var className by remember { mutableStateOf(existing?.className ?: "") }
    var roll by remember { mutableStateOf(existing?.roll ?: "") }
    var session by remember { mutableStateOf(existing?.session ?: "") }
    var section by remember { mutableStateOf(existing?.section ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var guardianEmail by remember { mutableStateOf(existing?.guardianEmail ?: "") }
    var photoUrl by remember { mutableStateOf(existing?.photoUrl ?: "") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf("") }
    // Guardian-email verification (v1.18): after a save that writes
    // a pending (verified=false) link, the code dialog opens.
    var showVerifyDialog by remember { mutableStateOf(false) }
    var pendingEmail by remember { mutableStateOf("") }
    var pendingStudentId by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // A picked photo is kept as its picker Uri and saved when the form
    // is saved: uploaded to Firebase Storage if available, otherwise
    // copied into internal storage on this phone only (it will not
    // sync to other phones in this build).
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            pickedPhotoUri = uri
            photoUrl = uri.toString()
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(if (existing == null) "Add Student" else "Edit Student", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        @Composable
        fun Field(v: String, onV: (String) -> Unit, label: String, enabled: Boolean = true) {
            OutlinedTextField(value = v, onValueChange = onV, label = { Text(label) }, enabled = enabled, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
        Field(id, { id = it }, "Student ID *", enabled = existing == null)
        Field(name, { name = it }, "নাম *")
        Field(father, { father = it }, "পিতার নাম")
        Field(mother, { mother = it }, "মাতার নাম")
        Field(className, { className = it }, "শ্রেণি")
        Field(roll, { roll = it }, "রোল")
        Field(session, { session = it }, "সেশন")
        Field(section, { section = it }, "বিভাগ/শাখা")
        OutlinedTextField(
            value = phone, onValueChange = { phone = it },
            label = { Text("গার্ডিয়ানের মোবাইল নাম্বার") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "গার্ডিয়ান অ্যাপে OTP লগইনের জন্য এই নম্বরটি ব্যবহার হবে (মা অথবা বাবা — একটি নম্বর দিন)।",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = guardianEmail, onValueChange = { guardianEmail = it },
            label = { Text("গার্ডিয়ানের ইমেইল (লগইনের জন্য)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "মাদ্রাসা থেকে গার্ডিয়ানকে এই ইমেইল ও পাসওয়ার্ড দেওয়া হবে; গার্ডিয়ান অ্যাপে এই ইমেইল দিয়ে লগইন করবেন। খালি রাখা যাবে। নতুন বা বদলানো ইমেইলে কোড দিয়ে যাচাই করতে হবে।",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { photoPicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Text(if (photoUrl.isBlank()) "ছবি বেছে নিন (ঐচ্ছিক)" else "ছবি পরিবর্তন করুন")
        }
        if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(error, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                if (id.isBlank() || name.isBlank()) { error = "Student ID ও নাম অবশ্যই দিতে হবে।"; return@Button }
                // Guardian email is optional; when given it must be a
                // plausible address: trimmed + lowercased, with "@" and
                // a "." after the "@". An invalid value blocks the save
                // so no broken email-keyed guardian link is created.
                val normalisedEmail = guardianEmail.trim().lowercase()
                val atIndex = normalisedEmail.indexOf("@")
                val emailValid = normalisedEmail.isEmpty() ||
                    (atIndex > 0 && normalisedEmail.indexOf(".", atIndex) > atIndex + 1)
                if (!emailValid) { error = "সঠিক ইমেইল দিন (যেমন: example@gmail.com) অথবা খালি রাখুন।"; return@Button }
                // Keep the existing cloud URL when no new photo was picked;
                // a just-picked photo is uploaded by the ViewModel and its
                // URL replaces the temporary picker Uri in the saved record.
                val student = Student(
                    studentId = id.trim(),
                    name = name.trim(),
                    fatherName = father.trim(),
                    motherName = mother.trim(),
                    className = className.trim(),
                    roll = roll.trim(),
                    session = session.trim(),
                    section = section.trim(),
                    phone = phone.trim(),
                    photoUrl = existing?.photoUrl ?: "",
                    guardianEmail = normalisedEmail
                )
                // Wait for the save to finish before checking the
                // link state: the dialog must only open for a link
                // this save actually wrote as pending.
                scope.launch {
                    try {
                        vm.saveStudentAndWait(student, pickedPhotoUri)
                    } catch (e: Exception) {
                        error = "সেভ হয়নি। ইন্টারনেট দেখে আবার চেষ্টা করুন।"
                        return@launch
                    }
                    if (normalisedEmail.isNotEmpty() &&
                        vm.isGuardianEmailPending(normalisedEmail)
                    ) {
                        pendingEmail = normalisedEmail
                        pendingStudentId = student.studentId
                        showVerifyDialog = true
                    } else {
                        onDone()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save করুন") }
    }
    if (showVerifyDialog) {
        GuardianVerifyDialog(
            email = pendingEmail,
            studentId = pendingStudentId,
            vm = vm,
            onVerified = { showVerifyDialog = false; onDone() },
            onDismiss = { showVerifyDialog = false; onDone() }
        )
    }
}

@Composable
fun ProfileScreen(
    vm: AppViewModel,
    studentId: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onAttendance: () -> Unit = {}
) {
    val students by vm.students.collectAsState()
    val institutionName by vm.institutionName.collectAsState()
    val student = students.firstOrNull { it.studentId == studentId }
    // Re-open verification later (v1.18): a pending email link can
    // be verified from here, e.g. after a CSV import or when the
    // code dialog was dismissed with "পরে করবো".
    var emailPending by remember { mutableStateOf(false) }
    var showVerify by remember { mutableStateOf(false) }
    LaunchedEffect(student?.studentId, student?.guardianEmail) {
        val email = student?.guardianEmail.orEmpty()
        emailPending = email.isNotEmpty() && vm.isGuardianEmailPending(email)
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (student == null) {
            Text("Student পাওয়া যায়নি।", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("ফিরে যান") }
        } else {
            Text("Student Profile", style = MaterialTheme.typography.headlineMedium)
            StudentDetailCard(student, institutionName)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onAttendance, modifier = Modifier.fillMaxWidth()) { Text("সাপ্তাহিক হাজিরা দেখুন") }
            Spacer(Modifier.height(8.dp))
            if (emailPending) {
                Text(
                    "গার্ডিয়ানের ইমেইল এখনো যাচাই হয়নি — কোড দিয়ে যাচাই করলে গার্ডিয়ান অ্যাপে ছাত্র দেখা যাবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showVerify = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("ইমেইল যাচাই করুন") }
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text("Edit করুন (Admin)") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { vm.deleteStudent(student); onDelete() },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Delete করুন (Admin)") }
        }
    }
    if (showVerify && student != null) {
        GuardianVerifyDialog(
            email = student.guardianEmail,
            studentId = student.studentId,
            vm = vm,
            onVerified = { showVerify = false; emailPending = false },
            onDismiss = { showVerify = false }
        )
    }
}

/**
 * Code-entry dialog for guardian-email verification (v1.18).
 * Sends a code once when shown, lets the admin type the 6-digit
 * code the guardian read from their Gmail, and — only when the
 * server accepts it — marks the link doc verified=true via the
 * ViewModel. Dismissing ("পরে করবো") leaves the link pending;
 * it can be verified later from the profile screen.
 */
@Composable
fun GuardianVerifyDialog(
    email: String,
    studentId: String,
    vm: AppViewModel,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var codeSent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun sendCode() {
        scope.launch {
            busy = true
            error = ""
            when (val result = GuardianVerifyClient.sendCode(email, studentId)) {
                is GuardianVerifyClient.Result.Success -> {
                    codeSent = true
                    error = ""
                }
                is GuardianVerifyClient.Result.Failure -> error = result.message
            }
            busy = false
        }
    }

    LaunchedEffect(email, studentId) { sendCode() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ইমেইল যাচাই করুন") },
        text = {
            Column {
                Text("অভিভাবকের জিমেইলে ($email) ৬ সংখ্যার কোড পাঠানো হয়েছে। অভিভাবক কোডটি জানালে নিচে বসান। কোড মিললে লিংকটি একটিভ হবে।")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("৬ সংখ্যার কোড") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (codeSent) {
                    Spacer(Modifier.height(8.dp))
                    Text("কোড পাঠানো হয়েছে। না পেলে স্প্যাম ফোল্ডার দেখতে বলুন।", style = MaterialTheme.typography.bodySmall)
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { sendCode() }, enabled = !busy) { Text("আবার পাঠান") }
                Button(
                    onClick = {
                        if (code.length != 6) {
                            error = "৬ সংখ্যার কোড বসান।"
                            return@Button
                        }
                        scope.launch {
                            busy = true
                            error = ""
                            when (val result = GuardianVerifyClient.verifyCode(email, studentId, code)) {
                                is GuardianVerifyClient.Result.Success -> {
                                    if (vm.markGuardianEmailVerified(email)) {
                                        onVerified()
                                    } else {
                                        error = "কোড মিলেছে, কিন্তু লিংক আপডেট হয়নি। আবার চেষ্টা করুন।"
                                    }
                                }
                                is GuardianVerifyClient.Result.Failure -> error = result.message
                            }
                            busy = false
                        }
                    },
                    enabled = !busy
                ) { Text("যাচাই করুন") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("পরে করবো") }
        }
    )
}
