package com.example.shieldguard.ui.privacy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.shieldguard.core.model.SensitiveCategory
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.privacy.PrivacyAuditor.AppAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PrivacyAuditorScreen(container: AppContainer) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<AppAccess>?>(null) }

    LaunchedEffect(Unit) {
        rows = withContext(Dispatchers.IO) { container.privacyAuditor.audit() }
    }

    val groups = rows.orEmpty()
        .flatMap { app -> app.categories.map { category -> category to app } }
        .groupBy(keySelector = { it.first }, valueTransform = { it.second })
        .entries
        .sortedBy { it.key.ordinal }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Privacy auditor", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Apps that can access sensitive data. Tap an app to open its permission settings.",
            style = MaterialTheme.typography.bodySmall,
        )

        val loaded = rows
        when {
            loaded == null -> CircularProgressIndicator(Modifier.padding(top = 24.dp).align(Alignment.CenterHorizontally))
            loaded.isEmpty() -> Text("No apps with sensitive access found.", modifier = Modifier.padding(top = 16.dp))
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { (category, apps) ->
                    item(key = "header-${category.name}") {
                        Text(
                            "${category.label()} (${apps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    items(apps, key = { "${category.name}-${it.packageName}" }) { app ->
                        Card(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    context.startActivity(container.privacyAuditor.appSettingsIntent(app.packageName))
                                },
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(app.label, fontWeight = FontWeight.SemiBold)
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                            }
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
