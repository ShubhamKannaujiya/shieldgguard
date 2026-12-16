package com.example.shieldguard.scanner

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/** Shared package-manager helpers used by the scanner and the privacy auditor. */
internal object PackageQueries {

    val trustedInstallers = setOf(
        "com.android.vending",
        "com.amazon.venezia",
        "com.sec.android.app.samsungapps",
    )

    fun installed(pm: PackageManager): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }

    fun isSystem(info: PackageInfo): Boolean {
        val flags = info.applicationInfo?.flags ?: 0
        return (flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }

    fun installerOf(pm: PackageManager, pkg: String): String? = try {
        if (Build.VERSION.SDK_INT >= 30) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkg)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** Package names that currently have an enabled accessibility service. */
    fun accessibilityPackages(context: Context): Set<String> =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty()
            .split(':')
            .mapNotNull { entry -> entry.substringBefore('/').takeIf { it.isNotBlank() } }
            .toSet()
}
