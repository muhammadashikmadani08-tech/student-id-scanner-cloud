package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.data.CloudRepository
import com.institution.idscanner.cloud.ui.theme.BorderSoft
import com.institution.idscanner.cloud.ui.theme.Gold
import com.institution.idscanner.cloud.ui.theme.Green500
import com.institution.idscanner.cloud.ui.theme.Green700
import com.institution.idscanner.cloud.ui.theme.Green900
import com.institution.idscanner.cloud.ui.theme.Grey700
import com.institution.idscanner.cloud.ui.theme.Ink
import com.institution.idscanner.cloud.ui.theme.MintBackground
import com.institution.idscanner.cloud.ui.theme.MintCard
import com.institution.idscanner.cloud.ui.theme.Orange

@Composable
fun HomeScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val institutionName by vm.institutionName.collectAsState()
    val students by vm.students.collectAsState()
    val allAttendance by vm.allAttendance.collectAsState()
    // One attendance document per student per day (Asia/Dhaka), so the
    // distinct student ids with today's date are today's present count.
    val today = CloudRepository.dateString()
    val presentCount = allAttendance.filter { it.date == today }.map { it.studentId }.toSet().size
    val totalCount = students.size
    val absentCount = (totalCount - presentCount).coerceAtLeast(0)
    Box(Modifier.fillMaxSize().background(MintBackground)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TopWaveBand()
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                HeaderRow(institutionName) { onNavigate("settings") }
                Spacer(Modifier.height(18.dp))
                HeroSection()
                Spacer(Modifier.height(16.dp))
                StatsRow(totalCount, presentCount, absentCount) { statMode ->
                    onNavigate("stats/$statMode")
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AttendanceCard(
                        modifier = Modifier.weight(1f)
                    ) { onNavigate("scanner/$SCAN_MODE_ATTENDANCE") }
                    DismissalCard(
                        modifier = Modifier.weight(1f)
                    ) { onNavigate("scanner/$SCAN_MODE_DISMISSAL") }
                }
                Spacer(Modifier.height(20.dp))
                SectionDivider()
                Spacer(Modifier.height(16.dp))
                ServicesGrid(onNavigate)
                Spacer(Modifier.height(16.dp))
                QuoteBar()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Dark-green curved band across the very top edge, drawn with Canvas. */
@Composable
private fun TopWaveBand() {
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h * 0.45f)
            cubicTo(w * 0.72f, h * 1.15f, w * 0.30f, h * 0.05f, 0f, h * 0.78f)
            close()
        }
        drawPath(
            path,
            Brush.linearGradient(
                listOf(Green900, Green700),
                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                end = androidx.compose.ui.geometry.Offset(w, h)
            )
        )
    }
}

@Composable
private fun HeaderRow(institutionName: String, onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.MenuBook,
                    contentDescription = null,
                    tint = Green700,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                institutionName,
                style = MaterialTheme.typography.titleLarge.copy(color = Green900),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Student ID Card Scanner",
                style = MaterialTheme.typography.bodyMedium.copy(color = Grey700)
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 2.dp
        ) {
            IconButton(onClick = onSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = "সেটিংস",
                    tint = Green700
                )
            }
        }
    }
}

@Composable
private fun HeroSection() {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "আসসালামু আলাইকুম",
                style = MaterialTheme.typography.titleMedium.copy(color = Ink)
            )
            Text(
                "স্বাগতম!",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 44.sp,
                    color = Green700,
                    fontWeight = FontWeight.Black
                )
            )
            Box(
                Modifier.width(64.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Gold)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "আপনার শিক্ষার্থীদের উপস্থিতি ব্যবস্থাপনা করুন সহজেই।",
                style = MaterialTheme.typography.bodyMedium.copy(color = Grey700)
            )
        }
        MosqueIllustration(Modifier.width(148.dp).height(136.dp))
    }
}

/** Simplified flat mosque silhouette: basic rects, arcs and circles only. */
@Composable
private fun MosqueIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val dark = Green900.copy(alpha = 0.78f)
        val mid = Green700.copy(alpha = 0.62f)
        val light = Green700.copy(alpha = 0.28f)
        // Soft glow behind the mosque.
        drawCircle(
            color = light,
            radius = w * 0.46f,
            center = androidx.compose.ui.geometry.Offset(w * 0.52f, h * 0.55f)
        )
        // Left minaret.
        drawRect(dark, androidx.compose.ui.geometry.Offset(w * 0.05f, h * 0.30f), androidx.compose.ui.geometry.Size(w * 0.05f, h * 0.56f))
        drawArc(mid, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.025f, h * 0.20f), androidx.compose.ui.geometry.Size(w * 0.10f, h * 0.14f))
        drawLine(dark, androidx.compose.ui.geometry.Offset(w * 0.075f, h * 0.20f), androidx.compose.ui.geometry.Offset(w * 0.075f, h * 0.12f), strokeWidth = 2f)
        drawCircle(dark, 3f, androidx.compose.ui.geometry.Offset(w * 0.075f, h * 0.10f))
        drawRect(mid, androidx.compose.ui.geometry.Offset(w * 0.03f, h * 0.42f), androidx.compose.ui.geometry.Size(w * 0.09f, h * 0.03f))
        // Right minaret (taller).
        drawRect(dark, androidx.compose.ui.geometry.Offset(w * 0.90f, h * 0.18f), androidx.compose.ui.geometry.Size(w * 0.05f, h * 0.68f))
        drawArc(mid, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.875f, h * 0.08f), androidx.compose.ui.geometry.Size(w * 0.10f, h * 0.14f))
        drawLine(dark, androidx.compose.ui.geometry.Offset(w * 0.925f, h * 0.08f), androidx.compose.ui.geometry.Offset(w * 0.925f, h * 0.02f), strokeWidth = 2f)
        drawCircle(dark, 3f, androidx.compose.ui.geometry.Offset(w * 0.925f, h * 0.015f))
        drawRect(mid, androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.34f), androidx.compose.ui.geometry.Size(w * 0.09f, h * 0.03f))
        // Side domes.
        drawArc(mid, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.16f, h * 0.42f), androidx.compose.ui.geometry.Size(w * 0.20f, h * 0.26f))
        drawArc(mid, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.64f, h * 0.42f), androidx.compose.ui.geometry.Size(w * 0.20f, h * 0.26f))
        // Central dome + finial.
        drawArc(dark, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.30f, h * 0.22f), androidx.compose.ui.geometry.Size(w * 0.40f, h * 0.50f))
        drawLine(dark, androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.22f), androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.10f), strokeWidth = 3f)
        drawCircle(dark, 4f, androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.08f))
        // Base building.
        drawRect(dark, androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.60f), androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.26f))
        // Doorway arch and side windows (pale cut-outs).
        drawArc(MintBackground, 180f, 180f, true, androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.66f), androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.16f))
        drawRect(MintBackground, androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.74f), androidx.compose.ui.geometry.Size(w * 0.12f, h * 0.12f))
        drawRect(MintBackground.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.68f), androidx.compose.ui.geometry.Size(w * 0.06f, h * 0.12f))
        drawRect(MintBackground.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(w * 0.70f, h * 0.68f), androidx.compose.ui.geometry.Size(w * 0.06f, h * 0.12f))
        // Round trees.
        drawCircle(mid, w * 0.07f, androidx.compose.ui.geometry.Offset(w * 0.08f, h * 0.78f))
        drawCircle(mid, w * 0.06f, androidx.compose.ui.geometry.Offset(w * 0.93f, h * 0.80f))
        // Ground line.
        drawRect(light, androidx.compose.ui.geometry.Offset(0f, h * 0.86f), androidx.compose.ui.geometry.Size(w, h * 0.02f))
    }
}

/** Live counts row: total students, today's present, today's absent.
 * Tapping a card opens the matching student list ([AttendanceStatsScreen]). */
@Composable
private fun StatsRow(total: Int, present: Int, absent: Int, onStatClick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.People,
            value = total,
            label = "মোট শিক্ষার্থী",
            accent = Green700,
            onClick = { onStatClick(STATS_MODE_ALL) }
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.EventAvailable,
            value = present,
            label = "আজকের উপস্থিতি",
            accent = Green700,
            onClick = { onStatClick(STATS_MODE_PRESENT) }
        )
        StatCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Filled.PersonAdd,
            value = absent,
            label = "অনুপস্থিত",
            accent = Orange,
            onClick = { onStatClick(STATS_MODE_ABSENT) }
        )
    }
}

@Composable
private fun StatCard(
    modifier: Modifier,
    icon: ImageVector,
    value: Int,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(108.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = accent
            ) {
                Box(
                    Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                value.toString(),
                style = MaterialTheme.typography.titleLarge.copy(
                    color = Ink,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp
                )
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall.copy(color = Grey700),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AttendanceCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.height(148.dp)
            .background(
                Brush.linearGradient(listOf(Green700, Green500)),
                RoundedCornerShape(20.dp)
            ),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Filled.QrCodeScanner,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "হাজিরা স্ক্যান",
                style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "QR দিয়ে উপস্থিতি",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.92f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = Color.White
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Green700,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DismissalCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.height(148.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MintCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Filled.DateRange,
                contentDescription = null,
                tint = Green700,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "ছুটির হাজিরা",
                style = MaterialTheme.typography.titleMedium.copy(color = Green900),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "ছুটির তথ্য সংরক্ষণ",
                style = MaterialTheme.typography.bodySmall.copy(color = Grey700),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.size(28.dp),
                shape = CircleShape,
                color = Green700
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).height(1.dp)
                .background(Green700.copy(alpha = 0.35f))
        )
        Text(
            "অন্যান্য সেবা",
            style = MaterialTheme.typography.titleLarge.copy(color = Green900),
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Box(
            Modifier.weight(1f).height(1.dp)
                .background(Green700.copy(alpha = 0.35f))
        )
    }
}

private data class ServiceTile(
    val label: String,
    val icon: ImageVector,
    val route: String
)

@Composable
private fun ServicesGrid(onNavigate: (String) -> Unit) {
    val tiles = listOf(
        ServiceTile("শিক্ষার্থী তালিকা", Icons.Filled.People, "students"),
        ServiceTile("শিক্ষার্থী খুঁজুন", Icons.Filled.Search, "search"),
        ServiceTile("স্ক্যান হিস্ট্রি", Icons.Filled.History, "history"),
        ServiceTile("শিক্ষার্থীর তথ্য", Icons.Filled.Badge, "scanner/$SCAN_MODE_INFO"),
        ServiceTile("অ্যাডমিন প্যানেল", Icons.Filled.Lock, "admin"),
        // No separate report screen exists in the app; the scan/attendance
        // history screen is its report, so this tile opens "history".
        ServiceTile("হাজিরা রিপোর্ট", Icons.Filled.BarChart, "history")
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { tile ->
                    ServiceTileCard(
                        tile = tile,
                        onClick = { onNavigate(tile.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceTileCard(
    tile: ServiceTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                tile.icon,
                contentDescription = null,
                tint = Green700,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                tile.label,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Ink,
                    fontSize = 14.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Surface(
                modifier = Modifier.size(22.dp),
                shape = CircleShape,
                color = Green700.copy(alpha = 0.14f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = Green700,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuoteBar() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MintCard),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.MenuBook,
                contentDescription = null,
                tint = Green700,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(14.dp))
            Box(
                Modifier.width(1.dp).height(28.dp)
                    .background(Green700.copy(alpha = 0.35f))
            )
            Spacer(Modifier.width(14.dp))
            Text(
                "“জ্ঞানই আলো, দ্বীনই জীবন”",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Green900,
                    fontStyle = FontStyle.Italic
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
