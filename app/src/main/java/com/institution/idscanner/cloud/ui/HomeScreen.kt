package com.institution.idscanner.cloud.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.institution.idscanner.cloud.AppViewModel
import com.institution.idscanner.cloud.ui.theme.Green700

@Composable
fun HomeScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val institutionName by vm.institutionName.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(Modifier.height(12.dp))
        // Institution logo placeholder: replace the text below / add a logo image in
        // res/drawable and use Image() here to brand the app.
        Text("🎓", style = MaterialTheme.typography.displayMedium)
        Text(
            institutionName, style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Text("Student ID Card Scanner", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = { onNavigate("scanner/$SCAN_MODE_ATTENDANCE") },
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
            Spacer(Modifier.height(0.dp))
            Text("  হাজিরা স্ক্যান", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onNavigate("scanner/$SCAN_MODE_DISMISSAL") },
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
            Spacer(Modifier.height(0.dp))
            Text("  ছুটির হাজিরা স্ক্যান", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onNavigate("admin") },
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null)
            Spacer(Modifier.height(0.dp))
            Text("  Admin panel", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HomeTile(
                label = "তথ্য দেখুন (শুধু তথ্য, হাজিরা হবে না)",
                icon = Icons.Filled.QrCodeScanner,
                onClick = { onNavigate("scanner/$SCAN_MODE_INFO") },
                modifier = Modifier.weight(1f)
            )
            HomeTile(
                label = "Search Student",
                icon = Icons.Filled.Search,
                onClick = { onNavigate("search") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HomeTile(
                label = "Students",
                icon = Icons.Filled.People,
                onClick = { onNavigate("students") },
                modifier = Modifier.weight(1f)
            )
            HomeTile(
                label = "Scan History",
                icon = Icons.Filled.History,
                onClick = { onNavigate("history") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("ডাটা ক্লাউডে জমা থাকে — একই Gmail দিয়ে যেকোনো ফোনে লগইন করলে একই ডাটা পাওয়া যায়।", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HomeTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().aspectRatio(1f),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(48.dp).clip(CircleShape),
                color = Green700.copy(alpha = 0.16f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = Green700,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}
