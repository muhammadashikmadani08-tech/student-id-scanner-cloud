package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.Student
import com.institution.idscanner.cloud.ui.theme.Green700
import com.institution.idscanner.cloud.ui.theme.Green900

// Sentinel for the "no class specified" group: a blank class name would make
// the route "class/" which matches no destination and crashes navigation.
private const val NO_CLASS_ARG = "__no_class__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "home"

    Scaffold(
        topBar = {
            if (route != "home") {
                TopAppBar(
                    title = { Text("Student id card") },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        },
        bottomBar = {
            // Bottom navigation only on the home screen; every other
            // screen keeps today's top-bar-only layout.
            if (route == "home") {
                HomeBottomBar(nav = nav, currentRoute = route)
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm) { nav.navigate(it) } }
            // Plain "scanner" kept for backward compatibility (defaults to attendance mode).
            composable("scanner") {
                ScannerScreen(vm, SCAN_MODE_ATTENDANCE) { id -> if (id.isNotBlank()) nav.navigate("profile/$id") else nav.navigate("search") }
            }
            composable(
                "scanner/{mode}",
                arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = SCAN_MODE_ATTENDANCE })
            ) { entry ->
                val scanMode = entry.arguments?.getString("mode") ?: SCAN_MODE_ATTENDANCE
                ScannerScreen(vm, scanMode) { id -> if (id.isNotBlank()) nav.navigate("profile/$id") else nav.navigate("search") }
            }
            composable("search") { SearchScreen(vm) { nav.navigate("profile/$it") } }
            composable("students") {
                StudentsScreen(
                    vm,
                    onProfile = { nav.navigate("profile/$it") },
                    onAdd = { nav.navigate("form") },
                    isAdmin = true,
                    onClass = {
                        val arg = if (it.isBlank()) NO_CLASS_ARG else android.net.Uri.encode(it)
                        nav.navigate("class/$arg")
                    }
                )
            }
            composable(
                "class/{className}",
                arguments = listOf(navArgument("className") { type = NavType.StringType })
            ) { entry ->
                val rawClassName = android.net.Uri.decode(entry.arguments?.getString("className").orEmpty())
                val className = if (rawClassName == NO_CLASS_ARG) "" else rawClassName
                ClassStudentsScreen(
                    vm, className,
                    onProfile = { nav.navigate("profile/$it") },
                    onAdd = { nav.navigate("form") },
                    isAdmin = true
                )
            }
            // Attendance report flow (v1.17): pick a class, then a student,
            // then the weekly/monthly tick report. The class argument uses
            // the same Uri-encode + blank sentinel pattern as "class/".
            composable("report") {
                ReportClassPickerScreen(vm) {
                    val arg = if (it.isBlank()) NO_CLASS_ARG else android.net.Uri.encode(it)
                    nav.navigate("report-students/$arg")
                }
            }
            composable(
                "report-students/{className}",
                arguments = listOf(navArgument("className") { type = NavType.StringType })
            ) { entry ->
                val rawClassName = android.net.Uri.decode(entry.arguments?.getString("className").orEmpty())
                val className = if (rawClassName == NO_CLASS_ARG) "" else rawClassName
                ReportStudentListScreen(vm, className) { nav.navigate("attendance/$it") }
            }
            composable(
                "attendance/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                WeeklyAttendanceScreen(vm, id)
            }
            composable("history") { HistoryScreen(vm) { nav.navigate("profile/$it") } }
            composable(
                "stats/{mode}",
                arguments = listOf(navArgument("mode") { type = NavType.StringType; defaultValue = STATS_MODE_ALL })
            ) { entry ->
                val mode = entry.arguments?.getString("mode") ?: STATS_MODE_ALL
                AttendanceStatsScreen(vm, mode) { nav.navigate("profile/$it") }
            }
            composable("admin") {
                AdminScreen(vm, onStudents = { nav.navigate("students") }, onAdd = { nav.navigate("form") }, onSettings = { nav.navigate("settings") }, onContent = { nav.navigate("admin-content") })
            }
            composable("settings") { SettingsScreen(vm) { nav.popBackStack() } }
            // PIN-gated content screens: only reachable from
            // AdminScreen, after the Admin PIN has been entered
            // (see AdminScreen "onContent"), like "settings" above.
            composable("admin-content") {
                AdminContentMenuScreen(
                    onExamRoutines = { nav.navigate("exam-routines") },
                    onNotices = { nav.navigate("notices") },
                    onHomework = { nav.navigate("homework") },
                    onClassRoutines = { nav.navigate("class-routines") },
                    onFees = { nav.navigate("fees") }
                )
            }
            composable("exam-routines") { ExamRoutinesScreen(vm) }
            composable("notices") { NoticesScreen(vm) }
            composable("homework") { HomeworkScreen(vm) }
            composable("class-routines") { ClassRoutinesScreen(vm) }
            composable("fees") { FeesScreen(vm) }
            composable("form") {
                StudentFormScreen(vm, existing = null) { nav.popBackStack() }
            }
            composable(
                "profile/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                ProfileScreen(
                    vm, id,
                    onEdit = { nav.navigate("edit/$id") },
                    onDelete = { nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                    onAttendance = { nav.navigate("attendance/$id") }
                )
            }
            composable(
                "edit/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                // Resolve the student from the current list snapshot via a lookup screen state:
                // simpler: pass through StudentsScreen state by reading vm.students in a wrapper.
                EditWrapper(vm, id) { nav.popBackStack() }
            }
        }
    }
}

@Composable
private fun HomeBottomBar(nav: NavHostController, currentRoute: String) {
    val items = listOf(
        Triple("হোম", Icons.Filled.Home, "home"),
        Triple("শিক্ষার্থী", Icons.Filled.People, "students"),
        Triple("হিস্ট্রি", Icons.Filled.History, "history"),
        Triple("সেটিংস", Icons.Filled.Settings, "settings")
    )
    NavigationBar(containerColor = Green900, contentColor = Color.White) {
        items.forEach { (label, icon, dest) ->
            NavigationBarItem(
                selected = currentRoute == dest,
                onClick = {
                    nav.navigate(dest) {
                        launchSingleTop = true
                        popUpTo("home") { saveState = true }
                        restoreState = true
                    }
                },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Color.White,
                    unselectedIconColor = Color.White.copy(alpha = 0.75f),
                    unselectedTextColor = Color.White.copy(alpha = 0.75f),
                    indicatorColor = Green700
                )
            )
        }
    }
}

@Composable
private fun EditWrapper(vm: AppViewModel, id: String, onDone: () -> Unit) {
    val students by vm.students.collectAsState()
    val existing: Student? = students.firstOrNull { it.studentId == id }
    StudentFormScreen(vm, existing = existing) { onDone() }
}
