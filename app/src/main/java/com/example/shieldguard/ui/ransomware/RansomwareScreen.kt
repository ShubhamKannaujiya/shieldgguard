package com.example.shieldguard.ui.ransomware

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.theme.AccentBrush
import com.example.shieldguard.ui.theme.Palette

private data class Step(val title: String, val detail: String)

private val steps = listOf(
    Step(
        "Disconnect from networks",
        "Turn off Wi-Fi and mobile data on the infected device so it can't spread to shared drives or cloud sync.",
    ),
    Step(
        "Don't pay or reply to the attacker",
        "Payment doesn't guarantee decryption, and it marks you as a paying target.",
    ),
    Step(
        "Check if a free decryptor exists",
        "The No More Ransom project (nomoreransom.org) hosts free decryptors for many families. Identify the strain from the ransom note or the file extension first.",
    ),
    Step(
        "Keep evidence",
        "Photograph the ransom note and a sample of encrypted files. Don't delete them yet. Reports need them.",
    ),
    Step(
        "Remove the malicious app",
        "Uninstall the app that caused it. If it has device admin rights, revoke them in Settings first. Run a full scan afterwards.",
    ),
    Step(
        "Restore from a backup",
        "Restore from a backup that was disconnected when the attack happened. Check that restored files open before you delete anything.",
    ),
    Step(
        "Reset credentials from a clean device",
        "Change passwords and revoke sessions for the accounts used on the infected device. Turn on two-factor authentication everywhere.",
    ),
    Step(
        "Report it",
        "In India, report incidents to CERT-In (cert-in.org.in) or cybercrime.gov.in. Elsewhere, use your national CERT or the police cybercrime unit.",
    ),
)

@Composable
fun RansomwareScreen(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader("Ransomware recovery", "Follow these steps in order", onBack = onBack)
        Text(
            "General guidance, not legal or forensic advice.",
            color = Palette.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        steps.forEachIndexed { index, step ->
            GlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(AccentBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${index + 1}", color = Color.White, fontWeight = FontWeight.Black)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(step.title, fontWeight = FontWeight.Bold, color = Palette.Text)
                        Text(step.detail, color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
