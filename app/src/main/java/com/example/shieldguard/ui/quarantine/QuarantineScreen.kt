package com.example.shieldguard.ui.quarantine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun QuarantineScreen(container: AppContainer, onBack: () -> Unit) {
    val items by container.quarantine.items.collectAsState()
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader("Quarantine", "Locked files nothing else can open", onBack = onBack) }
        note?.let { item { Text(it, color = Palette.Warning, style = MaterialTheme.typography.bodySmall) } }

        if (items.isEmpty()) {
            item { GlassCard { Text("Quarantine is empty.", color = Palette.Safe) } }
        }
        items(items, key = { it.id }) { entry ->
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(Icons.Filled.Lock, Palette.Critical)
                    Column(Modifier.weight(1f)) {
                        Text(entry.fileName, color = Palette.Text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.threat, color = Palette.Critical, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "From ${entry.originalPath.substringBeforeLast('/')} · " +
                                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entry.quarantinedAt)),
                            color = Palette.Muted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                GhostButton(
                    "Delete permanently",
                    icon = Icons.Filled.DeleteForever,
                    tint = Palette.Critical,
                    onClick = { scope.launch { withContext(Dispatchers.IO) { container.quarantine.delete(entry) } } },
                )
                GhostButton(
                    "Restore (only if it's a false alarm)",
                    icon = Icons.Filled.Restore,
                    tint = Palette.Muted,
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { container.quarantine.restore(entry) }
                            note = if (ok) "Restored ${entry.fileName}." else "Couldn't restore. A file with that name may already exist."
                        }
                    },
                )
            }
        }
    }
}
