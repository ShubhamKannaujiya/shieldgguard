package com.example.shieldguard.privacy

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.example.shieldguard.core.model.SensitiveCategory
import com.example.shieldguard.core.scoring.PermissionRiskScorer
import com.example.shieldguard.scanner.PackageQueries

class PrivacyAuditor(private val context: Context) {

    data class AppAccess(
        val packageName: String,
        val label: String,
        val categories: Set<SensitiveCategory>,
    )

    /** One row per app that holds at least one sensitive category. */
    fun audit(includeSystem: Boolean = false): List<AppAccess> {
        val pm = context.packageManager
        val a11y = PackageQueries.accessibilityPackages(context)
        return PackageQueries.installed(pm)
            .filter { includeSystem || !PackageQueries.isSystem(it) }
            .mapNotNull { info ->
                val categories = PermissionRiskScorer.assess(
                    requested = info.requestedPermissions?.toList().orEmpty(),
                    hasAccessibilityService = info.packageName in a11y,
                    sideloaded = false,
                ).categories
                if (categories.isEmpty()) {
                    null
                } else {
                    AppAccess(
                        packageName = info.packageName,
                        label = info.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
                            ?: info.packageName,
                        categories = categories,
                    )
                }
            }
            .sortedBy { it.label.lowercase() }
    }

    /** Opens the system screen where the user can revoke that app's permissions. */
    fun appSettingsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
}
