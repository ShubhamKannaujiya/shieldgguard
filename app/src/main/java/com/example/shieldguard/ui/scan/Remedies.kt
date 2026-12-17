package com.example.shieldguard.ui.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.shieldguard.core.isMalware
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.ThreatLevel

/** One concrete fix for a finding: a label and the system screen that applies it. */
data class Remedy(val label: String, val icon: ImageVector, val intentFor: (String) -> Intent)

fun appDetailsIntent(packageName: String): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))

/** Maps an app's findings to the system settings that remove each risky capability. */
fun remediesFor(app: AppScanReport): List<Remedy> {
    val ids = app.findings.map { it.id }
    fun has(vararg keys: String) = keys.any { key -> ids.any { it.contains(key) } }
    val list = mutableListOf<Remedy>()

    if (has("overlay")) {
        list += Remedy("Turn off \"Display over other apps\"", Icons.Filled.Layers) { pkg ->
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$pkg"))
        }
    }
    if (has("a11y", "accessibility")) {
        list += Remedy("Turn off its accessibility service", Icons.Filled.Accessibility) {
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
    }
    if (has("install_packages", "self_install")) {
        list += Remedy("Block it from installing other apps", Icons.Filled.GetApp) { pkg ->
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$pkg"))
        }
    }
    if (has("all_files") && Build.VERSION.SDK_INT >= 30) {
        list += Remedy("Remove \"All files access\"", Icons.Filled.Folder) { pkg ->
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$pkg"))
        }
    }
    if (has("perm_sms", "perm_call_log", "perm_camera", "perm_microphone", "perm_background_location", "perm_contacts")) {
        list += Remedy("Revoke SMS, call, camera, mic or location permissions", Icons.Filled.Lock) { pkg ->
            appDetailsIntent(pkg)
        }
    }
    list += Remedy(
        if (app.isSystemApp) "Disable or force stop it" else "Force stop it or clear its data",
        Icons.Filled.Block,
    ) { pkg -> appDetailsIntent(pkg) }
    return list
}

/** Plain-language explanation of why the app was flagged and what's normal. */
fun whyFlagged(app: AppScanReport, fromStore: Boolean): String = when {
    app.isMalware() ->
        "This app matches known malware. Uninstall it now, then change passwords you used on this phone."
    app.isSystemApp ->
        "Preinstalled by your phone maker. You can't uninstall it, but you can disable it or limit its permissions."
    !fromStore ->
        "Installed from outside an app store, so nobody vetted it. If you don't remember installing it, uninstall it."
    app.level == ThreatLevel.SAFE ->
        "No risky permission combinations found."
    else ->
        "From an app store. Banking, carrier, payment and messaging apps often need SMS or overlay access " +
            "for OTPs and chat bubbles. If you recognise and use this app, mark it trusted. If not, take away " +
            "the permissions below or uninstall it."
}

/** Opens [intent], falling back to the app's settings page if this phone doesn't support that screen. */
fun Context.openRemedy(intent: Intent, packageName: String) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { startActivity(appDetailsIntent(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
