package com.example.shieldguard.ui.ransomware

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Step(val title: String, val detail: String)

private val steps = listOf(
    Step(
        "1. Disconnect from networks",
        "Turn off Wi-Fi and mobile data on the infected device so it can't spread to shared drives or cloud sync.",
    ),
    Step(
        "2. Don't pay or reply to the attacker",
        "Payment doesn't guarantee decryption, and it marks you as a paying target.",
    ),
    Step(
        "3. Check if a free decryptor exists",
        "The No More Ransom project (nomoreransom.org) hosts free decryptors for many families. Identify the strain from the ransom note or the file extension first.",
    ),
    Step(
        "4. Keep evidence",
        "Photograph the ransom note and a sample of encrypted files. Don't delete them yet. Reports need them.",
    ),
    Step(
        "5. Remove the malicious app",
        "On Android, uninstall the app that caused it. If it has admin rights, revoke them in Settings first. Run a scan afterwards.",
    ),
    Step(
        "6. Restore from a backup",
        "Restore from a backup that was disconnected when the attack happened. Check that restored files open before you delete anything.",
    ),
    Step(
        "7. Reset credentials from a clean device",
        "Change passwords and revoke sessions for the accounts used on the infected device. Turn on two-factor authentication everywhere.",
    ),
    Step(
        "8. Report it",
        "In India, report incidents to CERT-In (cert-in.org.in). Elsewhere, use your national CERT or the police cybercrime unit.",
    ),
)

@Composable
fun RansomwareScreen(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Ransomware recovery", style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            "Follow these steps in order. This is general guidance, not legal or forensic advice.",
            style = MaterialTheme.typography.bodySmall,
        )
        steps.forEach { step ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(step.title, fontWeight = FontWeight.SemiBold)
                    Text(step.detail, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
