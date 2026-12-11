package com.institution.idscanner.cloud.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.AttendanceRecord
import com.institution.idscanner.cloud.data.CloudRepository
import com.institution.idscanner.cloud.util.AttendanceCsv
import com.institution.idscanner.cloud.util.AttendancePdf
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

private val DHAKA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")
private val DAY_NAMES = listOf(
    "শনিবার", "রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার"
)
private val DAY_NAMES_SHORT = listOf(
    "শনি", "রবি", "সোম", "মঙ্গল", "বুধ", "বৃহ", "শুক্র"
)

private data class WeekDay(
    val dayName: String,
    val dateMillis: Long,
    val dateString: String,
    val dayOfMonth: Int
)

private data class MonthDay(
    val shortDay: String,
    val dayName: String,
    val dateMillis: Long,
    val dateString: String,
    val dayOfMonth: Int
)

private enum class DayMark { PRESENT, ABSENT, PENDING }

/** One tick-table cell: weekday label, date number, and the day's mark. */
private data class MarkCell(
    val shortDay: String,
    val dayNumber: String,
    val mark: DayMark
)

/**
 * Day status, exactly as [AttendanceCsv.statusFor] defines it (and as
 * this screen always showed it): a record means উপস্থিত; a past date
 * with no record, or today at/after 20:00 with no record, means
 * অনুপস্থিত; anything else is still pending.
 */
private fun markFor(
    record: AttendanceRecord?,
    date: String,
    todayString: String,
    nowHour: Int
): DayMark {
    return when (AttendanceCsv.statusFor(record, date, todayString, nowHour).first) {
        "উপস্থিত" -> DayMark.PRESENT
        "অনুপস্থিত" -> DayMark.ABSENT
        else -> DayMark.PENDING
    }
}

private fun statusWord(mark: DayMark): String = when (mark) {
    DayMark.PRESENT -> "উপস্থিত"
    DayMark.ABSENT -> "অনুপস্থিত"
    DayMark.PENDING -> "এখনো বাকি"
}

@Composable
fun WeeklyAttendanceScreen(vm: AppViewModel, studentId: String) {
    val students by vm.students.collectAsState()
    val records by vm.attendanceFor(studentId).collectAsState(initial = emptyList())
    val institutionName by vm.institutionName.collectAsState()
    val student = students.firstOrNull { it.studentId == studentId }
    var tab by remember { mutableStateOf(0) } // 0 = সাপ্তাহিক, 1 = মাসিক
    var weekOffset by remember { mutableStateOf(0) }
    var monthOffset by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pdfMessage by remember { mutableStateOf("") }
    var pendingPdf by remember { mutableStateOf<ByteArray?>(null) }

    val now = Calendar.getInstance(DHAKA_TZ)
    val todayString = CloudRepository.dateString(now.timeInMillis)
    val nowHour = now.get(Calendar.HOUR_OF_DAY)

    // Saturday is the first day of the week. weekOffset 0 = current week.
    val weekDays = remember(weekOffset) {
        val start = Calendar.getInstance(DHAKA_TZ)
        val back = (start.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
        start.add(Calendar.DAY_OF_YEAR, -back + weekOffset * 7)
        (0..6).map { i ->
            val day = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            WeekDay(
                dayName = DAY_NAMES[i],
                dateMillis = day.timeInMillis,
                dateString = CloudRepository.dateString(day.timeInMillis),
                dayOfMonth = day.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
    // All dates of the shown month. monthOffset 0 = current month.
    val monthData = remember(monthOffset) {
        val cal = Calendar.getInstance(DHAKA_TZ)
        cal.add(Calendar.MONTH, monthOffset)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val days = (1..maxDay).map { d ->
            val day = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, d) }
            val dowIndex = (day.get(Calendar.DAY_OF_WEEK) - Calendar.SATURDAY + 7) % 7
            MonthDay(
                shortDay = DAY_NAMES_SHORT[dowIndex],
                dayName = DAY_NAMES[dowIndex],
                dateMillis = day.timeInMillis,
                dateString = CloudRepository.dateString(day.timeInMillis),
                dayOfMonth = d
            )
        }
        Triple(year, month, days)
    }
    val monthYear = monthData.first
    val monthZeroBased = monthData.second
    val monthDays = monthData.third

    val byDate = remember(records) { records.associateBy { it.date } }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply { timeZone = DHAKA_TZ } }
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()).apply { timeZone = DHAKA_TZ } }
    val weekLabel = if (weekDays.isNotEmpty()) {
        "${dateFmt.format(Date(weekDays.first().dateMillis))} — ${dateFmt.format(Date(weekDays.last().dateMillis))}"
    } else ""

    val weekMarks = remember(weekDays, byDate, todayString, nowHour) {
        weekDays.map { markFor(byDate[it.dateString], it.dateString, todayString, nowHour) }
    }
    val monthMarks = remember(monthDays, byDate, todayString, nowHour) {
        monthDays.map { markFor(byDate[it.dateString], it.dateString, todayString, nowHour) }
    }
    val weekPresent = weekMarks.count { it == DayMark.PRESENT }
    val weekAbsent = weekMarks.count { it == DayMark.ABSENT }
    val monthPresent = monthMarks.count { it == DayMark.PRESENT }
    val monthAbsent = monthMarks.count { it == DayMark.ABSENT }

    // PDF bytes are built when the button is tapped and written when
    // the user picks a file — the same CreateDocument pattern the
    // CSV exports use, so no storage permission is needed.
    val weekPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                val bytes = pendingPdf
                if (bytes != null) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    pdfMessage = "সাপ্তাহিক রিপোর্ট PDF ডাউনলোড সম্পন্ন হয়েছে।"
                } else {
                    pdfMessage = "PDF তৈরি ব্যর্থ: আবার চেষ্টা করুন।"
                }
            }.onFailure { pdfMessage = "PDF তৈরি ব্যর্থ: ${it.message}" }
        }
    }
    val monthPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                val bytes = pendingPdf
                if (bytes != null) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    pdfMessage = "মাসিক রিপোর্ট PDF ডাউনলোড সম্পন্ন হয়েছে।"
                } else {
                    pdfMessage = "PDF তৈরি ব্যর্থ: আবার চেষ্টা করুন।"
                }
            }.onFailure { pdfMessage = "PDF তৈরি ব্যর্থ: ${it.message}" }
        }
    }

    fun buildWeekPdf(): ByteArray? {
        val s = student ?: return null
        val days = weekDays.mapIndexed { i, day ->
            AttendancePdf.Day(
                dateLabel = AttendancePdf.formatDate(day.dateString),
                dayName = day.dayName,
                status = statusWord(weekMarks[i])
            )
        }
        return AttendancePdf.build(
            institutionName = institutionName,
            student = s,
            periodLabel = AttendancePdf.weekPeriodLabel(
                weekDays.first().dateString, weekDays.last().dateString
            ),
            days = days,
            presentCount = weekPresent,
            absentCount = weekAbsent
        )
    }

    fun buildMonthPdf(): ByteArray? {
        val s = student ?: return null
        val days = monthDays.mapIndexed { i, day ->
            AttendancePdf.Day(
                dateLabel = AttendancePdf.formatDate(day.dateString),
                dayName = day.dayName,
                status = statusWord(monthMarks[i])
            )
        }
        return AttendancePdf.build(
            institutionName = institutionName,
            student = s,
            periodLabel = AttendancePdf.monthPeriodLabel(monthYear, monthZeroBased),
            days = days,
            presentCount = monthPresent,
            absentCount = monthAbsent
        )
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("হাজিরা রিপোর্ট", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        if (student == null) {
            Text("Student পাওয়া যায়নি।")
            return
        }
        Text(student.name, style = MaterialTheme.typography.titleLarge)
        Text("শ্রেণি: ${student.className}", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = tab == 0,
                onClick = { tab = 0 },
                label = { Text("সাপ্তাহিক") }
            )
            FilterChip(
                selected = tab == 1,
                onClick = { tab = 1 },
                label = { Text("মাসিক") }
            )
        }
        Spacer(Modifier.height(12.dp))
        if (tab == 0) {
            Row(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { weekOffset -= 1 },
                    modifier = Modifier.weight(1f)
                ) { Text("← আগের সপ্তাহ") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { weekOffset += 1 },
                    modifier = Modifier.weight(1f)
                ) { Text("পরের সপ্তাহ →") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(weekLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { weekOffset = 0 }, enabled = weekOffset != 0) { Text("এই সপ্তাহ") }
            }
            Spacer(Modifier.height(8.dp))
            AttendanceMarkTable(
                weekDays.mapIndexed { i, day ->
                    MarkCell(
                        shortDay = DAY_NAMES_SHORT[i],
                        dayNumber = day.dayOfMonth.toString(),
                        mark = weekMarks[i]
                    )
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "উপস্থিত: $weekPresent দিন  •  অনুপস্থিত: $weekAbsent দিন",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Row(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { monthOffset -= 1 },
                    modifier = Modifier.weight(1f)
                ) { Text("← আগের মাস") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { monthOffset += 1 },
                    modifier = Modifier.weight(1f)
                ) { Text("পরের মাস →") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AttendancePdf.monthPeriodLabel(monthYear, monthZeroBased),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { monthOffset = 0 }, enabled = monthOffset != 0) { Text("এই মাস") }
            }
            Spacer(Modifier.height(8.dp))
            AttendanceMarkTable(
                monthDays.mapIndexed { i, day ->
                    MarkCell(
                        shortDay = day.shortDay,
                        dayNumber = day.dayOfMonth.toString(),
                        mark = monthMarks[i]
                    )
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "উপস্থিত: $monthPresent দিন  •  অনুপস্থিত: $monthAbsent দিন",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "মাসের সব তারিখ দেখতে টেবিলটি ডানে স্ক্রল করুন।",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val bytes = runCatching { buildWeekPdf() }.getOrNull()
                    if (bytes != null) {
                        pendingPdf = bytes
                        weekPdfLauncher.launch("hazira-week-${weekDays.first().dateString}.pdf")
                    } else {
                        pdfMessage = "PDF তৈরি ব্যর্থ: আবার চেষ্টা করুন।"
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("সাপ্তাহিক রিপোর্ট PDF") }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val bytes = runCatching { buildMonthPdf() }.getOrNull()
                    if (bytes != null) {
                        pendingPdf = bytes
                        val monthKey = "%04d-%02d".format(monthYear, monthZeroBased + 1)
                        monthPdfLauncher.launch("hazira-month-$monthKey.pdf")
                    } else {
                        pdfMessage = "PDF তৈরি ব্যর্থ: আবার চেষ্টা করুন।"
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("মাসিক রিপোর্ট PDF") }
        }
        if (pdfMessage.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(pdfMessage, style = MaterialTheme.typography.bodyMedium)
        }
        if (tab == 0) {
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(weekDays) { day ->
                    val record = byDate[day.dateString]
                    val (statusText, statusColor) = when {
                        record != null -> {
                            val hourCal = Calendar.getInstance(DHAKA_TZ).apply { timeInMillis = record.scannedAt }
                            val session = if (hourCal.get(Calendar.HOUR_OF_DAY) < 12) "সকাল" else "বিকেল"
                            "উপস্থিত • ${timeFmt.format(Date(record.scannedAt))} ($session)" to Color(0xFF2E7D32)
                        }
                        day.dateString < todayString -> "অনুপস্থিত" to Color(0xFFC62828)
                        day.dateString == todayString && nowHour >= 20 -> "অনুপস্থিত" to Color(0xFFC62828)
                        else -> "এখনো বাকি" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(day.dayName, style = MaterialTheme.typography.titleMedium)
                                Text(dateFmt.format(Date(day.dateMillis)), style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(statusText, color = statusColor, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "প্রতিদিন রাত ৮টার মধ্যে QR স্ক্যান করলে উপস্থিত হবে; স্ক্যান না হলে অনুপস্থিত দেখাবে।",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** Tick grid: one header row (weekday + date number) and one mark row. */
@Composable
private fun AttendanceMarkTable(cells: List<MarkCell>) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Column(Modifier.padding(8.dp)) {
                Row {
                    cells.forEach { cell ->
                        Column(
                            Modifier.width(46.dp).padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(cell.shortDay, style = MaterialTheme.typography.bodySmall)
                            Text(cell.dayNumber, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row {
                    cells.forEach { cell ->
                        val (symbol, color) = when (cell.mark) {
                            DayMark.PRESENT -> "✓" to Color(0xFF2E7D32)
                            DayMark.ABSENT -> "✗" to Color(0xFFC62828)
                            DayMark.PENDING -> "–" to MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Box(
                            Modifier.width(46.dp).padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(symbol, color = color, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}
