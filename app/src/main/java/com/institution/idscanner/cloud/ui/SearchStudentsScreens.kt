package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import java.text.Normalizer

@Composable
fun SearchScreen(vm: AppViewModel, onProfile: (String) -> Unit) {
    val query by vm.query.collectAsState()
    val results by vm.searchResults.collectAsState()
    val institutionName by vm.institutionName.collectAsState()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Search Student", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query, onValueChange = { vm.setQuery(it) },
            label = { Text("ID, নাম, শ্রেণি বা রোল লিখুন") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        if (query.isBlank()) {
            Text("উপরে লিখে খুঁজুন। খালি থাকলে সব শিক্ষার্থী Students তালিকায় দেখুন।")
        } else if (results.isEmpty()) {
            Text("কোনো শিক্ষার্থী পাওয়া যায়নি।")
        } else {
            LazyColumn {
                items(results) { student ->
                    StudentCard(student, institutionName) { onProfile(student.studentId) }
                }
            }
        }
    }
}

@Composable
fun StudentsScreen(
    vm: AppViewModel,
    onProfile: (String) -> Unit,
    onAdd: () -> Unit,
    isAdmin: Boolean,
    onClass: (String) -> Unit
) {
    val students by vm.students.collectAsState()
    // Group by trimmed class name; order classes by the known rank, then
    // alphabetically for any other class names.
    val groups = remember(students) {
        students.groupBy { it.className.trim() }
            .entries
            .sortedWith(
                compareBy({ ClassOrder.rank(it.key) }, { it.key })
            )
    }
    Scaffold(
        floatingActionButton = {
            if (isAdmin) FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "Add student")
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            Text("শ্রেণি অনুযায়ী Students (${students.size})", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            if (students.isEmpty()) {
                Text("এখনো কোনো শিক্ষার্থী নেই। Admin থেকে Add করুন বা CSV import করুন।")
            } else {
                LazyColumn {
                    items(groups) { (className, members) ->
                        val label = className.ifBlank { "শ্রেণি উল্লেখ নেই" }
                        androidx.compose.material3.Card(
                            onClick = { onClass(className) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        ) {
                            androidx.compose.foundation.layout.Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text("${members.size} জন", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Display order of classes. Matching is normalization-robust: stored class
 * names can differ from these literals in Unicode composition (e.g. decomposed
 * vowel signs) or carry suffixes such as "শ্রেণী", so each name is NFC
 * normalized, stripped of zero-width characters and suffixes, then matched
 * exactly, by containment, and finally by Bengali/Arabic numeral forms
 * ("৩য়" / "3rd" = তৃতীয়). Blank class names sort last; unknown names sort
 * after the known classes, alphabetically via the secondary name sort. */
internal object ClassOrder {
    private val ranks = listOf(
        "শিশু", "প্রথম", "দ্বিতীয়", "তৃতীয়", "চতুর্থ", "পঞ্চম",
        "ষষ্ঠ", "সপ্তম", "অষ্টম", "নবম", "দশম", "একাদশ", "দ্বাদশ"
    )

    // Numeral spellings that mean the same class, e.g. "৩য়" / "3rd" = তৃতীয়.
    private val numeralRanks = mapOf(
        "১ম" to 0, "1st" to 0, "১" to 0,
        "২য়" to 1, "2nd" to 1, "২" to 1,
        "৩য়" to 2, "3rd" to 2, "৩" to 2,
        "৪র্থ" to 3, "4th" to 3, "৪" to 3,
        "৫ম" to 4, "5th" to 4, "৫" to 4,
        "৬ষ্ঠ" to 5, "6th" to 5, "৬" to 5,
        "৭ম" to 6, "7th" to 6, "৭" to 6,
        "৮ম" to 7, "8th" to 7, "৮" to 7,
        "৯ম" to 8, "9th" to 8, "৯" to 8,
        "১০ম" to 9, "10th" to 9, "১০" to 9,
        "১১শ" to 10, "১১তম" to 10, "11th" to 10, "১১" to 10,
        "১২শ" to 11, "১২তম" to 11, "12th" to 11, "১২" to 11
    )

    private val suffixes = listOf(
        "শ্রেণী", "শ্রেণি", "শ্রেণীঃ", "শ্রেনী", "শ্রেনি", "class", "cls"
    )

    /** NFC-normalize, drop zero-width characters, trim, collapse whitespace. */
    private fun normalize(raw: String): String {
        var s = Normalizer.normalize(raw, Normalizer.Form.NFC)
        s = s.replace(Regex("[\u200B\u200C\u200D\uFEFF]"), "")
        return s.trim().replace(Regex("\\s+"), " ")
    }

    /** Remove a trailing class suffix ("শ্রেণী", "class", ...) and punctuation. */
    private fun stripSuffix(name: String): String {
        var s = name
        var changed: Boolean
        do {
            changed = false
            s = s.trim().trimEnd('.', ',', ':', 'ঃ', ';', ')', ']', '}')
            for (suffix in suffixes) {
                if (s.length > suffix.length && s.endsWith(suffix, ignoreCase = true)) {
                    s = s.substring(0, s.length - suffix.length).trim()
                    changed = true
                    break
                }
            }
        } while (changed)
        return s.trim()
    }

    fun rank(className: String): Int {
        val name = stripSuffix(normalize(className))
        if (name.isBlank()) return Int.MAX_VALUE
        val normRanks = ranks.map { normalize(it) }
        // (a) exact match (suffix already stripped above).
        val exact = normRanks.indexOf(name)
        if (exact >= 0) return exact
        // (b) contains a rank word.
        val contained = normRanks.indexOfFirst { name.contains(it) }
        if (contained >= 0) return contained
        // (c) numeral forms, e.g. "৩য়" / "3rd".
        val numeral = numeralRanks[name.lowercase()]
        if (numeral != null) return numeral
        return ranks.size
    }
}

@Composable
fun ClassStudentsScreen(
    vm: AppViewModel,
    className: String,
    onProfile: (String) -> Unit,
    onAdd: () -> Unit,
    isAdmin: Boolean
) {
    val students by vm.students.collectAsState()
    val institutionName by vm.institutionName.collectAsState()
    // Numeric rolls first, ascending; non-numeric rolls last; then name.
    val members = remember(students, className) {
        students.filter { it.className.trim() == className.trim() }
            .sortedWith(
                compareBy(
                    { it.roll.trim().toIntOrNull() ?: Int.MAX_VALUE },
                    { it.name }
                )
            )
    }
    val label = className.ifBlank { "শ্রেণি উল্লেখ নেই" }
    Scaffold(
        floatingActionButton = {
            if (isAdmin) FloatingActionButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "Add student")
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp)) {
            Text("$label (${members.size})", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            if (members.isEmpty()) {
                Text("এই শ্রেণিতে কোনো শিক্ষার্থী নেই।")
            } else {
                LazyColumn {
                    items(members) { student ->
                        StudentCard(student, institutionName) { onProfile(student.studentId) }
                    }
                }
            }
        }
    }
}
