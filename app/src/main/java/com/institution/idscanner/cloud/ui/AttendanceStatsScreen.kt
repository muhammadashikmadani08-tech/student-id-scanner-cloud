package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.institution.idscanner.cloud.data.CloudRepository

/** Home stats-row list modes, used as the "stats/{mode}" route argument. */
const val STATS_MODE_ALL = "all"
const val STATS_MODE_PRESENT = "present"
const val STATS_MODE_ABSENT = "absent"

/**
 * List opened by tapping a home stats card: who the counted students are,
 * filterable by class. Present/absent are decided by today's attendance
 * documents (Asia/Dhaka) — one document per student per day, exactly like
 * the home stats row counts them. Tapping a student opens their profile.
 */
@Composable
fun AttendanceStatsScreen(vm: AppViewModel, mode: String, onProfile: (String) -> Unit) {
    val students by vm.students.collectAsState()
    val allAttendance by vm.allAttendance.collectAsState()
    val institutionName by vm.institutionName.collectAsState()

    val today = CloudRepository.dateString()
    val presentIds = remember(allAttendance, today) {
        allAttendance.filter { it.date == today }.map { it.studentId }.toSet()
    }
    val listed = remember(students, presentIds, mode) {
        when (mode) {
            STATS_MODE_PRESENT -> students.filter { it.studentId in presentIds }
            STATS_MODE_ABSENT -> students.filter { it.studentId !in presentIds }
            else -> students
        }
    }
    val title = when (mode) {
        STATS_MODE_PRESENT -> "আজকের উপস্থিতি"
        STATS_MODE_ABSENT -> "অনুপস্থিত"
        else -> "সব শিক্ষার্থী"
    }

    // Class filter chips, ordered like the Students screen (ClassOrder).
    // Null selection means "all classes"; selection resets when the mode changes.
    val classes = remember(listed) {
        listed.map { it.className.trim() }.distinct()
            .sortedWith(compareBy({ ClassOrder.rank(it) }, { it }))
    }
    var selectedClass by remember(mode) { mutableStateOf<String?>(null) }
    val shown = remember(listed, selectedClass) {
        val filtered = if (selectedClass == null) listed
            else listed.filter { it.className.trim() == selectedClass }
        // Numeric rolls first, ascending; non-numeric rolls last; then name —
        // same order as the class students screen.
        filtered.sortedWith(
            compareBy(
                { it.roll.trim().toIntOrNull() ?: Int.MAX_VALUE },
                { it.name }
            )
        )
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("$title (${listed.size})", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedClass == null,
                onClick = { selectedClass = null },
                label = { Text("সব ক্লাস (${listed.size})") }
            )
            classes.forEach { className ->
                val count = listed.count { it.className.trim() == className }
                FilterChip(
                    selected = selectedClass == className,
                    onClick = { selectedClass = className },
                    label = { Text("${className.ifBlank { "শ্রেণি উল্লেখ নেই" }} ($count)") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) {
            Text(
                if (listed.isEmpty()) {
                    when (mode) {
                        STATS_MODE_PRESENT -> "আজ এখনো কেউ হাজিরা দেয়নি।"
                        STATS_MODE_ABSENT -> "আজ সবাই উপস্থিত — কেউ অনুপস্থিত নেই।"
                        else -> "এখনো কোনো শিক্ষার্থী নেই।"
                    }
                } else {
                    when (mode) {
                        STATS_MODE_PRESENT -> "এই শ্রেণি থেকে আজ এখনো কেউ হাজিরা দেয়নি।"
                        STATS_MODE_ABSENT -> "এই শ্রেণিতে কেউ অনুপস্থিত নেই।"
                        else -> "এই শ্রেণিতে কোনো শিক্ষার্থী নেই।"
                    }
                }
            )
        } else {
            LazyColumn {
                items(shown, key = { it.studentId }) { student ->
                    StudentCard(student, institutionName) { onProfile(student.studentId) }
                }
            }
        }
    }
}
