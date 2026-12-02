package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.DEFAULT_MONTHLY_FEE
import com.institution.idscanner.cloud.data.FEE_KIND_EXAM
import com.institution.idscanner.cloud.data.FEE_KIND_MONTHLY
import com.institution.idscanner.cloud.data.FeeRecord
import com.institution.idscanner.cloud.data.Student
import java.util.Calendar
import java.util.TimeZone

// PIN-gated: this screen is only reachable from AdminScreen, after the
// Admin PIN has been entered (see AppNav "fees" route, via the
// AdminContentMenuScreen), like the other Admin content screens.
// Record-keeping only: no payment is collected in the app. The data
// written here (users/{uid}/fees/...) is read by the guardian app —
// see firestore.rules. Do not link this screen from the home screen.

private val BENGALI_MONTHS: List<String> = listOf(
    "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
    "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
)

private enum class FeeFilter { ALL, PAID, DUE }

private sealed interface FeeListItem {
    data class Header(val label: String, val count: Int) : FeeListItem
    data class StudentRow(val student: Student) : FeeListItem
}

@Composable
fun FeesScreen(vm: AppViewModel) {
    val students by vm.students.collectAsState()
    val fees by vm.fees.collectAsState()
    val now = remember { Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")) }
    var year by remember { mutableStateOf(now.get(Calendar.YEAR)) }
    var month by remember { mutableStateOf(now.get(Calendar.MONTH) + 1) }
    var filter by remember { mutableStateOf(FeeFilter.ALL) }
    var message by remember { mutableStateOf("") }

    val monthKey = "%04d-%02d".format(year, month)

    // Records for the selected month, keyed "studentId_kind".
    val feeByKey = remember(fees, monthKey) {
        fees.filter { it.monthKey == monthKey }
            .associateBy { "${it.studentId}_${it.kind}" }
    }

    fun monthlyRecord(studentId: String): FeeRecord? = feeByKey["${studentId}_$FEE_KIND_MONTHLY"]
    fun examRecord(studentId: String): FeeRecord? = feeByKey["${studentId}_$FEE_KIND_EXAM"]

    /** Amount still due for one student this month (0 when settled). */
    fun dueAmount(studentId: String): Long {
        val monthly = monthlyRecord(studentId)
        val monthlyDue = if (monthly == null) DEFAULT_MONTHLY_FEE
        else if (monthly.paid) 0L else monthly.amount
        val exam = examRecord(studentId)
        val examDue = if (exam == null || exam.paid) 0L else exam.amount
        return monthlyDue + examDue
    }

    fun isSettled(studentId: String): Boolean = dueAmount(studentId) == 0L &&
        monthlyRecord(studentId)?.paid == true

    // Summary for the selected month. A student with no saved monthly
    // record still owes the default monthly fee (500), so the due
    // total counts that default; an exam fee with no record owes 0.
    val collected = remember(feeByKey) {
        feeByKey.values.filter { it.paid }.sumOf { it.amount }
    }
    val totalDue = remember(students, feeByKey) {
        students.sumOf { dueAmount(it.studentId) }
    }
    val paidCount = remember(students, feeByKey) { students.count { isSettled(it.studentId) } }
    val dueCount = students.size - paidCount

    // All students, class-ordered (ClassOrder is reused, never modified),
    // filtered, then flattened into headers + rows for the LazyColumn.
    val listItems = remember(students, feeByKey, filter) {
        val filtered = students.filter { student ->
            when (filter) {
                FeeFilter.ALL -> true
                FeeFilter.PAID -> isSettled(student.studentId)
                FeeFilter.DUE -> !isSettled(student.studentId)
            }
        }
        val groups = filtered.groupBy { it.className.trim() }
            .entries
            .sortedWith(compareBy({ ClassOrder.rank(it.key) }, { it.key }))
        val items = mutableListOf<FeeListItem>()
        groups.forEach { (className, members) ->
            val sorted = members.sortedWith(
                compareBy(
                    { it.roll.trim().toIntOrNull() ?: Int.MAX_VALUE },
                    { it.name }
                )
            )
            val label = className.ifBlank { "শ্রেণি উল্লেখ নেই" }
            items += FeeListItem.Header(label, sorted.size)
            sorted.forEach { items += FeeListItem.StudentRow(it) }
        }
        items
    }

    fun saveFee(studentId: String, kind: String, amount: Long, paid: Boolean) {
        vm.saveFee(
            FeeRecord(
                studentId = studentId, kind = kind,
                monthKey = monthKey, amount = amount, paid = paid
            )
        )
        message = "সেভ হয়েছে।"
    }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("বেতন ও ফি", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "নির্বাচিত মাসের মাসিক বেতন ও পরীক্ষা ফি লিখুন। মাসিক বেতন সবার জন্য ৫০০ টাকা; পরীক্ষা ফি যত লিখবেন ততই বকেয়া। টাকা দেওয়া হলে সুইচ চালু করুন — পরিশোধ দেখাবে।",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(12.dp))
            MonthSelector(
                year = year, month = month,
                onPrevious = {
                    if (month == 1) { month = 12; year -= 1 } else month -= 1
                },
                onNext = {
                    if (month == 12) { month = 1; year += 1 } else month += 1
                },
                onMonth = { month = it },
                onYear = { year = it }
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (filter == FeeFilter.ALL) {
                    Button(onClick = {}) { Text("সবাই") }
                } else {
                    OutlinedButton(onClick = { filter = FeeFilter.ALL }) { Text("সবাই") }
                }
                Spacer(Modifier.width(8.dp))
                if (filter == FeeFilter.PAID) {
                    Button(onClick = {}) { Text("দিয়েছে") }
                } else {
                    OutlinedButton(onClick = { filter = FeeFilter.PAID }) { Text("দিয়েছে") }
                }
                Spacer(Modifier.width(8.dp))
                if (filter == FeeFilter.DUE) {
                    Button(onClick = {}) { Text("বকেয়া") }
                } else {
                    OutlinedButton(onClick = { filter = FeeFilter.DUE }) { Text("বকেয়া") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "মোট আদায়: ৳$collected",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "মোট বকেয়া: ৳$totalDue",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "দিয়েছে: $paidCount জন  •  বকেয়া: $dueCount জন",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            if (students.isEmpty()) {
                Text("এখনো কোনো শিক্ষার্থী নেই।", style = MaterialTheme.typography.bodyMedium)
            } else if (listItems.isEmpty()) {
                Text("এই ফিল্টারে কোনো শিক্ষার্থী নেই।", style = MaterialTheme.typography.bodyMedium)
            }
        }
        items(listItems, key = { item ->
            when (item) {
                is FeeListItem.Header -> "header_${item.label}"
                is FeeListItem.StudentRow -> "student_${item.student.studentId}"
            }
        }) { item ->
            when (item) {
                is FeeListItem.Header -> {
                    Text(
                        "${item.label} (${item.count} জন)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                is FeeListItem.StudentRow -> {
                    FeeStudentRow(
                        student = item.student,
                        monthlyRecord = monthlyRecord(item.student.studentId),
                        examRecord = examRecord(item.student.studentId),
                        monthKey = monthKey,
                        onSaveFee = { kind, amount, paid ->
                            saveFee(item.student.studentId, kind, amount, paid)
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun MonthSelector(
    year: Int,
    month: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMonth: (Int) -> Unit,
    onYear: (Int) -> Unit
) {
    var monthExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onPrevious) { Text("‹") }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            OutlinedButton(
                onClick = { monthExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) { Text(BENGALI_MONTHS[month - 1]) }
            DropdownMenu(
                expanded = monthExpanded,
                onDismissRequest = { monthExpanded = false }
            ) {
                BENGALI_MONTHS.forEachIndexed { index, name ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = { onMonth(index + 1); monthExpanded = false }
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column {
            OutlinedButton(onClick = { yearExpanded = true }) {
                Text(toBengaliDigits(year.toString()))
            }
            DropdownMenu(
                expanded = yearExpanded,
                onDismissRequest = { yearExpanded = false }
            ) {
                (2023..2031).forEach { y ->
                    DropdownMenuItem(
                        text = { Text(toBengaliDigits(y.toString())) },
                        onClick = { onYear(y); yearExpanded = false }
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onNext) { Text("›") }
    }
}

@Composable
private fun FeeStudentRow(
    student: Student,
    monthlyRecord: FeeRecord?,
    examRecord: FeeRecord?,
    monthKey: String,
    onSaveFee: (kind: String, amount: Long, paid: Boolean) -> Unit
) {
    // Keyed on the saved records, so the fields start from the saved
    // values once they load, and stay put while the admin types.
    val recordKey = "${monthlyRecord?.amount}/${monthlyRecord?.paid}/" +
        "${examRecord?.amount}/${examRecord?.paid}"
    var monthlyAmountText by remember(student.studentId, monthKey, recordKey) {
        mutableStateOf(monthlyRecord?.amount?.toString() ?: DEFAULT_MONTHLY_FEE.toString())
    }
    var examAmountText by remember(student.studentId, monthKey, recordKey) {
        mutableStateOf(examRecord?.amount?.toString() ?: "")
    }
    var monthlyPaid by remember(student.studentId, monthKey, recordKey) {
        mutableStateOf(monthlyRecord?.paid ?: false)
    }
    var examPaid by remember(student.studentId, monthKey, recordKey) {
        mutableStateOf(examRecord?.paid ?: false)
    }
    var error by remember { mutableStateOf("") }

    fun saveKind(kind: String, amountText: String, paid: Boolean): Boolean {
        val default = if (kind == FEE_KIND_MONTHLY) DEFAULT_MONTHLY_FEE else 0L
        val amount = parseAmount(amountText, default) ?: run {
            error = "সঠিক টাকা লিখুন।"
            return false
        }
        error = ""
        onSaveFee(kind, amount, paid)
        return true
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(student.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "ID: ${student.studentId}  •  শ্রেণি: ${student.className.ifBlank { "উল্লেখ নেই" }}  •  রোল: ${student.roll.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            FeeKindRow(
                label = "মাসিক বেতন",
                amountText = monthlyAmountText,
                onAmountChange = { monthlyAmountText = it },
                paid = monthlyPaid,
                onPaidChange = { paid ->
                    if (saveKind(FEE_KIND_MONTHLY, monthlyAmountText, paid)) monthlyPaid = paid
                }
            )
            Text(
                if (monthlyPaid) "পরিশোধ" else "বকেয়া",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            FeeKindRow(
                label = "পরীক্ষা ফি",
                amountText = examAmountText,
                onAmountChange = { examAmountText = it },
                paid = examPaid,
                onPaidChange = { paid ->
                    if (saveKind(FEE_KIND_EXAM, examAmountText, paid)) examPaid = paid
                }
            )
            Text(
                if (examPaid) "পরিশোধ" else "বকেয়া",
                style = MaterialTheme.typography.bodyMedium
            )
            if (error.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val monthlyOk = saveKind(FEE_KIND_MONTHLY, monthlyAmountText, monthlyPaid)
                    val examOk = saveKind(FEE_KIND_EXAM, examAmountText, examPaid)
                    if (monthlyOk && examOk) error = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("সেভ করুন") }
        }
    }
}

@Composable
private fun FeeKindRow(
    label: String,
    amountText: String,
    onAmountChange: (String) -> Unit,
    paid: Boolean,
    onPaidChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        OutlinedTextField(
            value = amountText,
            onValueChange = onAmountChange,
            label = { Text("টাকা (৳)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = paid, onCheckedChange = onPaidChange)
    }
}

/** Parses an amount the admin typed. Bengali digits, commas, spaces
 *  and ৳ are accepted; a blank field means [default] (monthly 500,
 *  exam 0). Returns null for text that is not a whole number. */
private fun parseAmount(text: String, default: Long): Long? {
    val cleaned = text.trim()
        .map { ch ->
            val idx = "০১২৩৪৫৬৭৮৯".indexOf(ch)
            if (idx >= 0) ('0' + idx) else ch
        }
        .joinToString("")
        .replace(",", "")
        .replace("৳", "")
        .replace(" ", "")
    if (cleaned.isBlank()) return default
    val value = cleaned.toLongOrNull() ?: return null
    if (value < 0) return null
    return value
}

private fun toBengaliDigits(text: String): String {
    val digits = "০১২৩৪৫৬৭৮৯"
    return text.map { ch ->
        if (ch in '0'..'9') digits[ch - '0'] else ch
    }.joinToString("")
}
