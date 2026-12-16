package com.example.shieldguard.scanner

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.shieldguard.ShieldGuardApp
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.ThreatLevel
import kotlinx.coroutines.launch

/** Scans apps as they are installed (PACKAGE_ADDED) and alerts on risky ones. */
class PackageInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return   // updates, not new installs
        val packageName = intent.data?.schemeSpecificPart ?: return

        val container = (context.applicationContext as ShieldGuardApp).container
        if (!container.settings.realtimeScanning) return

        val pending = goAsync()
        container.appScope.launch {
            try {
                val report = container.appScanner.scanPackage(packageName)
                if (report != null && report.level != ThreatLevel.SAFE) {
                    container.history.record(
                        kind = "APP",
                        target = report.packageName,
                        score = report.riskScore,
                        verdict = report.level.name,
                        detail = report.findings.joinToString("; ") { it.title },
                    )
                    notifyThreat(context, report)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun notifyThreat(context: Context, report: AppScanReport) {
        val title = "${report.level.name.lowercase().replaceFirstChar { it.uppercase() }} risk: ${report.label}"
        val notification = NotificationCompat.Builder(context, ShieldGuardApp.CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(report.findings.firstOrNull()?.title ?: "Review this app")
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(report.packageName.hashCode(), notification)
    }
}
