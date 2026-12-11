package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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

/**
 * Attendance report flow (v1.17): class picker, then the class's
 * students in ID-serial order, then the per-student weekly/monthly
 * tick report ([WeeklyAttendanceScreen] via the "attendance/{id}"
 * route). Classes are ordered exactly like the stats list
 * ([ClassOrder]); students are ordered by the numeric part of
 * their ID, so "1", "24", "434" and "STD- 1001" sort numerically
 * instead of as plain strings.
 */

/** Numeric part of a student ID, Bengali digits normalized to ASCII. */
private fun idNumber(id: String): Long {
    val ascii = id.map { c ->
        if (c in '০'..'৯') '0' + (c - '০') else c
    }.joinToString("")
    return ascii.filter { it.isDigit() }.toLongOrNull() ?: Long.MAX_VALUE
}

/** ID-serial order: numeric part ascending, then the raw ID as tiebreak. */

@Composable
fun ReportClassPickerScreen(vm: AppViewModel, onClass: (String) -> Unit) {
    val students by vm.students.collectAsState()

    // Distinct classes, ordered like the stats list (ClassOrder).
    val classes = remember(students) {
        students.map { it.className.trim() }.distinct()
            .sortedWith(compareBy({ ClassOrder.rank(it) }, { it }))
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("ক্লাস নির্ধারণ করুন", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        if (students.isEmpty()) {
            Text("এখনো কোনো শিক্ষার্থী নেই।")
        } else {
            LazyColumn {
                items(classes, key = { it.ifBlank { "__blank__" } }) { className ->
                    val count = students.count { it.className.trim() == className }
                    Card(
                        onClick = { onClass(className) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(
                                className.ifBlank { "শ্রেণি উল্লেখ নেই" },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "$count জন শিক্ষার্থী",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportStudentListScreen(vm: AppViewModel, className: String, onStudent: (String) -> Unit) {
    val students by vm.students.collectAsState()
    // Search text resets when the class changes.
    var query by remember(className) { mutableStateOf("") }

    val listed = remember(students, className) {
        students.filter { it.className.trim() == className.trim() }
            .sortedWith(compareBy({ idNumber(it.studentId) }, { it.studentId }))
    }
    val shown = remember(listed, query) {
        val q = query.trim()
        if (q.isBlank()) listed
        else listed.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.studentId.contains(q, ignoreCase = true)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "শ্রেণি: ${className.ifBlank { "শ্রেণি উল্লেখ নেই" }}",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("নাম বা ID দিয়ে খুঁজুন") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) {
            Text(
                if (query.isBlank()) "এই শ্রেণিতে কোনো শিক্ষার্থী নেই।"
                else "খুঁজে কিছু পাওয়া যায়নি।"
            )
        } else {
            LazyColumn {
                items(shown, key = { it.studentId }) { student ->
                    Card(
                        onClick = { onStudent(student.studentId) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(student.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "ID: ${student.studentId}  •  শ্রেণি: ${student.className.ifBlank { "শ্রেণি উল্লেখ নেই" }}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
