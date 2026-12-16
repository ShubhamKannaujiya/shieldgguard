package com.example.shieldguard.ui.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shieldguard.core.model.SensitiveCategory
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.privacy.PrivacyAuditor.AppAccess
import com.example.shieldguard.ui.components.AppIcon
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PrivacyAuditorScreen(container: AppContainer) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<AppAccess>?>(null) }

    LaunchedEffect(Unit) {
        rows = withContext(Dispatchers.IO) {
            runCatching { container.privacyAuditor.audit() }.getOrDefault(emptyList())
        }
    }

    val groups = rows.orEmpty()
        .flatMap { app -> app.categories.map { category -> category to app } }
        .groupBy(keySelector = { it.first }, valueTransform = { it.second })
        .entries
        .sortedBy { it.key.ordinal }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { ScreenHeader("Privacy auditor", "Who can reach your sensitive data. Tap an app to revoke access.") }

        val loaded = rows
        when {
            loaded == null -> item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Palette.Cyan)
                    Text("Auditing apps…", color = Palette.Muted)
                }
            }
            loaded.isEmpty() -> item {
                GlassCard { Text("No apps with sensitive access found.", color = Palette.Safe) }
            }
            else -> groups.forEach { (category, apps) ->
                item(key = "header-${category.name}") {
                    val (icon, tint) = category.visual()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconBadge(icon, tint, size = 36.dp)
                        Text(
                            category.label(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Palette.Text,
                            modifier = Modifier.weight(1f),
                        )
                        Text("${apps.size}", color = tint, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                items(apps, key = { "${category.name}-${it.packageName}" }) { app ->
                    GlassCard(
                        contentPadding = 14.dp,
                        onClick = {
                            runCatching {
                                context.startActivity(container.privacyAuditor.appSettingsIntent(app.packageName))
                            }
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AppIcon(app.packageName, size = 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.label,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Palette.Text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    color = Palette.Muted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text("›", color = Palette.Muted, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun SensitiveCategory.label(): String = when (this) {
    SensitiveCategory.SMS -> "Text messages"
    SensitiveCategory.CALL_LOG -> "Call log"
    SensitiveCategory.CAMERA -> "Camera"
    SensitiveCategory.MICROPHONE -> "Microphone"
    SensitiveCategory.BACKGROUND_LOCATION -> "Background location"
    SensitiveCategory.CONTACTS -> "Contacts"
    SensitiveCategory.ALL_FILES -> "All files"
    SensitiveCategory.OVERLAY -> "Draw over other apps"
    SensitiveCategory.INSTALL_PACKAGES -> "Install other apps"
    SensitiveCategory.ACCESSIBILITY -> "Accessibility service"
}

private fun SensitiveCategory.visual(): Pair<ImageVector, Color> = when (this) {
    SensitiveCategory.SMS -> Icons.Filled.Sms to Palette.Warning
    SensitiveCategory.CALL_LOG -> Icons.Filled.Call to Palette.Warning
    SensitiveCategory.CAMERA -> Icons.Filled.CameraAlt to Palette.Pink
    SensitiveCategory.MICROPHONE -> Icons.Filled.Mic to Palette.Pink
    SensitiveCategory.BACKGROUND_LOCATION -> Icons.Filled.LocationOn to Palette.Critical
    SensitiveCategory.CONTACTS -> Icons.Filled.Contacts to Palette.Cyan
    SensitiveCategory.ALL_FILES -> Icons.Filled.Folder to Palette.Violet
    SensitiveCategory.OVERLAY -> Icons.Filled.Layers to Palette.Critical
    SensitiveCategory.INSTALL_PACKAGES -> Icons.Filled.GetApp to Palette.Critical
    SensitiveCategory.ACCESSIBILITY -> Icons.Filled.Accessibility to Palette.Critical
}
