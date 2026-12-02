package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.CLASS_ROUTINE_DAY_ORDER
import com.institution.idscanner.cloud.data.ClassRoutine
import com.institution.idscanner.cloud.data.ExamRoutine
import com.institution.idscanner.cloud.data.Homework
import com.institution.idscanner.cloud.data.Notice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// PIN-gated: these screens are only reachable from AdminScreen, after
// the Admin PIN has been entered (see AppNav "admin-content" routes),
// like SettingsScreen. The data written here (exam routines, notices,
// homework, class routines, and — via the "বেতন ও ফি" screen in
// FeesScreen.kt — fee records) is read by the guardian app — see
// firestore.rules. Do not link these screens from the home screen.

@Composable
fun AdminContentMenuScreen(
    onExamRoutines: () -> Unit,
    onNotices: () -> Unit,
    onHomework: () -> Unit,
    onClassRoutines: () -> Unit,
    onFees: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("রুটিন, নোটিশ ও বাড়ির কাজ", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            "এই পাতাগুলো Admin PIN দিয়ে খোলা হয়েছে। এখানে যোগ করা তথ্য অভিভাবক অ্যাপে দেখা যাবে।",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onExamRoutines, modifier = Modifier.fillMaxWidth()) { Text("পরীক্ষার রুটিন") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onNotices, modifier = Modifier.fillMaxWidth()) { Text("নোটিশ") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onHomework, modifier = Modifier.fillMaxWidth()) { Text("বাড়ির কাজ") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClassRoutines, modifier = Modifier.fillMaxWidth()) { Text("ক্লাস রুটিন") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onFees, modifier = Modifier.fillMaxWidth()) { Text("বেতন ও ফি") }
    }
}

@Composable
fun ExamRoutinesScreen(vm: AppViewModel) {
    val routines by vm.examRoutines.collectAsState()
    var editingId by remember { mutableStateOf<String?>(null) }
    var year by remember { mutableStateOf("") }
    var examName by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun clearForm() {
        editingId = null
        year = ""
        examName = ""
        subject = ""
        date = ""
        time = ""
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("পরীক্ষার রুটিন", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            if (editingId == null) "নতুন পরীক্ষার রুটিন যোগ করুন।" else "রুটিন এডিট করুন।",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = year, onValueChange = { year = it },
            label = { Text("শিক্ষাবর্ষ (যেমন: ২০২৬-২০২৭)") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = examName, onValueChange = { examName = it },
            label = { Text("পরীক্ষার নাম") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = subject, onValueChange = { subject = it },
            label = { Text("বিষয়") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = date, onValueChange = { date = it },
            label = { Text("তারিখ (yyyy-MM-dd)") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text("যেমন: 2026-12-25", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = time, onValueChange = { time = it },
            label = { Text("সময় (যেমন: সকাল ১০:০০)") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val y = year.trim()
                val e = examName.trim()
                val s = subject.trim()
                val d = date.trim()
                val t = time.trim()
                when {
                    y.isBlank() || e.isBlank() || s.isBlank() || t.isBlank() -> message = "সব ঘর পূরণ করুন।"
                    !isValidYyyyMmDd(d) -> message = "সঠিক তারিখ দিন (yyyy-MM-dd, যেমন: 2026-12-25)।"
                    else -> {
                        val routine = ExamRoutine(
                            id = editingId.orEmpty(), year = y, examName = e,
                            subject = s, date = d, time = t
                        )
                        if (editingId == null) vm.addExamRoutine(routine) else vm.updateExamRoutine(routine)
                        clearForm()
                        message = "রুটিন সেভ হয়েছে।"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (editingId == null) "রুটিন যোগ করুন" else "রুটিন আপডেট করুন") }
        if (editingId != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { clearForm(); message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("এডিট বাতিল করুন") }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("সংরক্ষিত রুটিন", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (routines.isEmpty()) {
            Text("কোনো পরীক্ষার রুটিন যোগ করা হয়নি।", style = MaterialTheme.typography.bodyMedium)
        } else {
            routines.forEach { routine ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "${routine.examName} — ${routine.subject}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "শিক্ষাবর্ষ: ${routine.year}  •  তারিখ: ${routine.date}  •  সময়: ${routine.time}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Row {
                        OutlinedButton(
                            onClick = {
                                editingId = routine.id
                                year = routine.year
                                examName = routine.examName
                                subject = routine.subject
                                date = routine.date
                                time = routine.time
                                message = ""
                            }
                        ) { Text("এডিট") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.deleteExamRoutine(routine.id)
                                if (editingId == routine.id) clearForm()
                                message = "রুটিন মুছে ফেলা হয়েছে।"
                            }
                        ) { Text("মুছুন") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun NoticesScreen(vm: AppViewModel) {
    val notices by vm.notices.collectAsState()
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun clearForm() {
        editingId = null
        title = ""
        body = ""
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("নোটিশ", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            if (editingId == null) "নতুন নোটিশ যোগ করুন।" else "নোটিশ এডিট করুন।",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = title, onValueChange = { title = it },
            label = { Text("নোটিশের শিরোনাম") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = body, onValueChange = { body = it },
            label = { Text("নোটিশের বিবরণ") },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val t = title.trim()
                val b = body.trim()
                when {
                    t.isBlank() || b.isBlank() -> message = "শিরোনাম ও বিবরণ দুটোই দিতে হবে।"
                    else -> {
                        val notice = Notice(id = editingId.orEmpty(), title = t, body = b)
                        if (editingId == null) vm.addNotice(notice) else vm.updateNotice(notice)
                        clearForm()
                        message = "নোটিশ সেভ হয়েছে।"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (editingId == null) "নোটিশ যোগ করুন" else "নোটিশ আপডেট করুন") }
        if (editingId != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { clearForm(); message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("এডিট বাতিল করুন") }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("সংরক্ষিত নোটিশ", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (notices.isEmpty()) {
            Text("কোনো নোটিশ যোগ করা হয়নি।", style = MaterialTheme.typography.bodyMedium)
        } else {
            notices.forEach { notice ->
                Column(Modifier.fillMaxWidth()) {
                    Text(notice.title, style = MaterialTheme.typography.titleMedium)
                    Text(notice.body, style = MaterialTheme.typography.bodyMedium)
                    val created = notice.createdAt
                    if (created != null) {
                        Text(
                            "যোগ করা হয়েছে: ${formatNoticeDate(created.time)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row {
                        OutlinedButton(
                            onClick = {
                                editingId = notice.id
                                title = notice.title
                                body = notice.body
                                message = ""
                            }
                        ) { Text("এডিট") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.deleteNotice(notice.id)
                                if (editingId == notice.id) clearForm()
                                message = "নোটিশ মুছে ফেলা হয়েছে।"
                            }
                        ) { Text("মুছুন") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun HomeworkScreen(vm: AppViewModel) {
    val homeworkList by vm.homework.collectAsState()
    var editingId by remember { mutableStateOf<String?>(null) }
    var className by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun clearForm() {
        editingId = null
        className = ""
        subject = ""
        details = ""
        date = ""
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("বাড়ির কাজ", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            if (editingId == null) "নতুন বাড়ির কাজ যোগ করুন।" else "বাড়ির কাজ এডিট করুন।",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = className, onValueChange = { className = it },
            label = { Text("শ্রেণি") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = subject, onValueChange = { subject = it },
            label = { Text("বিষয়") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = details, onValueChange = { details = it },
            label = { Text("বাড়ির কাজের বিবরণ") },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = date, onValueChange = { date = it },
            label = { Text("তারিখ (yyyy-MM-dd)") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text("যেমন: 2026-12-25", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val c = className.trim()
                val s = subject.trim()
                val d = details.trim()
                val dt = date.trim()
                when {
                    c.isBlank() || s.isBlank() || d.isBlank() -> message = "সব ঘর পূরণ করুন।"
                    !isValidYyyyMmDd(dt) -> message = "সঠিক তারিখ দিন (yyyy-MM-dd, যেমন: 2026-12-25)।"
                    else -> {
                        val item = Homework(
                            id = editingId.orEmpty(), className = c,
                            subject = s, details = d, date = dt
                        )
                        if (editingId == null) vm.addHomework(item) else vm.updateHomework(item)
                        clearForm()
                        message = "বাড়ির কাজ সেভ হয়েছে।"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (editingId == null) "বাড়ির কাজ যোগ করুন" else "বাড়ির কাজ আপডেট করুন") }
        if (editingId != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { clearForm(); message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("এডিট বাতিল করুন") }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("সংরক্ষিত বাড়ির কাজ", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (homeworkList.isEmpty()) {
            Text("কোনো বাড়ির কাজ যোগ করা হয়নি।", style = MaterialTheme.typography.bodyMedium)
        } else {
            homeworkList.forEach { item ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "শ্রেণি: ${item.className}  •  বিষয়: ${item.subject}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(item.details, style = MaterialTheme.typography.bodyMedium)
                    Text("তারিখ: ${item.date}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Row {
                        OutlinedButton(
                            onClick = {
                                editingId = item.id
                                className = item.className
                                subject = item.subject
                                details = item.details
                                date = item.date
                                message = ""
                            }
                        ) { Text("এডিট") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.deleteHomework(item.id)
                                if (editingId == item.id) clearForm()
                                message = "বাড়ির কাজ মুছে ফেলা হয়েছে।"
                            }
                        ) { Text("মুছুন") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun ClassRoutinesScreen(vm: AppViewModel) {
    val routines by vm.classRoutines.collectAsState()
    var editingId by remember { mutableStateOf<String?>(null) }
    var className by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableStateOf("") }
    var dayExpanded by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    fun clearForm() {
        editingId = null
        className = ""
        dayOfWeek = ""
        subject = ""
        time = ""
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("ক্লাস রুটিন", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(
            if (editingId == null) "নতুন ক্লাস রুটিন যোগ করুন।" else "ক্লাস রুটিন এডিট করুন।",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = className, onValueChange = { className = it },
            label = { Text("শ্রেণি") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Text("বার", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { dayExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (dayOfWeek.isBlank()) "বার বেছে নিন" else dayOfWeek) }
            DropdownMenu(
                expanded = dayExpanded,
                onDismissRequest = { dayExpanded = false }
            ) {
                CLASS_ROUTINE_DAY_ORDER.forEach { day ->
                    DropdownMenuItem(
                        text = { Text(day) },
                        onClick = { dayOfWeek = day; dayExpanded = false }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = subject, onValueChange = { subject = it },
            label = { Text("বিষয়") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = time, onValueChange = { time = it },
            label = { Text("সময় (যেমন: সকাল ৯:০০)") }, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val c = className.trim()
                val day = dayOfWeek.trim()
                val s = subject.trim()
                val t = time.trim()
                when {
                    c.isBlank() || s.isBlank() || t.isBlank() -> message = "সব ঘর পূরণ করুন।"
                    day !in CLASS_ROUTINE_DAY_ORDER -> message = "তালিকা থেকে সঠিক বার বেছে নিন।"
                    else -> {
                        val routine = ClassRoutine(
                            id = editingId.orEmpty(), className = c,
                            dayOfWeek = day, subject = s, time = t
                        )
                        if (editingId == null) vm.addClassRoutine(routine) else vm.updateClassRoutine(routine)
                        clearForm()
                        message = "ক্লাস রুটিন সেভ হয়েছে।"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (editingId == null) "ক্লাস রুটিন যোগ করুন" else "ক্লাস রুটিন আপডেট করুন") }
        if (editingId != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { clearForm(); message = "" },
                modifier = Modifier.fillMaxWidth()
            ) { Text("এডিট বাতিল করুন") }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))
        Text("সংরক্ষিত ক্লাস রুটিন", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (routines.isEmpty()) {
            Text("কোনো ক্লাস রুটিন যোগ করা হয়নি।", style = MaterialTheme.typography.bodyMedium)
        } else {
            routines.forEach { routine ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        "${routine.dayOfWeek} — শ্রেণি: ${routine.className}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "বিষয়: ${routine.subject}  •  সময়: ${routine.time}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Row {
                        OutlinedButton(
                            onClick = {
                                editingId = routine.id
                                className = routine.className
                                dayOfWeek = routine.dayOfWeek
                                subject = routine.subject
                                time = routine.time
                                message = ""
                            }
                        ) { Text("এডিট") }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.deleteClassRoutine(routine.id)
                                if (editingId == routine.id) clearForm()
                                message = "ক্লাস রুটিন মুছে ফেলা হয়েছে।"
                            }
                        ) { Text("মুছুন") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** True only for a real calendar date written as yyyy-MM-dd. */
private fun isValidYyyyMmDd(value: String): Boolean {
    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)) return false
    return try {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(value) != null
    } catch (_: Exception) {
        false
    }
}

/** Formats a notice's server-timestamp instant (Asia/Dhaka) for display. */
private fun formatNoticeDate(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("Asia/Dhaka")
    return fmt.format(Date(millis))
}
