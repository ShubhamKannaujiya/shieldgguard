package com.example.shieldguard.di

import android.content.Context
import androidx.room.Room
import com.example.shieldguard.BuildConfig
import com.example.shieldguard.core.AppSettings
import com.example.shieldguard.core.DeviceHealth
import com.example.shieldguard.core.SecurityCheckOrchestrator
import com.example.shieldguard.data.AppDatabase
import com.example.shieldguard.data.DatabaseKeyProvider
import com.example.shieldguard.data.ScanHistoryRepository
import com.example.shieldguard.filter.BuiltInBlocklist
import com.example.shieldguard.filter.SmsScamAnalyzer
import com.example.shieldguard.filter.TrackerBlocklist
import com.example.shieldguard.filter.UrlThreatAnalyzer
import com.example.shieldguard.network.WifiInspector
import com.example.shieldguard.network.WireGuardManager
import com.example.shieldguard.privacy.PrivacyAuditor
import com.example.shieldguard.scanner.AppScanner
import com.example.shieldguard.scanner.FileScanner
import com.example.shieldguard.scanner.HttpThreatIntelClient
import com.example.shieldguard.scanner.NoOpThreatIntelClient
import com.example.shieldguard.scanner.QuarantineManager
import com.example.shieldguard.scanner.SignatureDatabase
import com.example.shieldguard.scanner.ThreatIntelClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Manual dependency container. Each module depends only on the constructors it receives,
 * so this can be replaced with Hilt or Koin without touching the modules.
 */
class AppContainer(context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = AppSettings(context)

    /** History DB is encrypted with SQLCipher. The key is wrapped by the Android Keystore. */
    private val database: AppDatabase = run {
        // sqlcipher-android needs its native library loaded before the first database open.
        System.loadLibrary("sqlcipher")
        val passphrase = DatabaseKeyProvider(context).passphrase()
        Room.databaseBuilder(context, AppDatabase::class.java, "shieldguard.db")
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .fallbackToDestructiveMigration()
            .build()
    }
    val history = ScanHistoryRepository(database.scanDao())

    val signatures = SignatureDatabase()
    val threatIntel: ThreatIntelClient =
        if (BuildConfig.THREAT_INTEL_URL.isBlank()) {
            NoOpThreatIntelClient()
        } else {
            HttpThreatIntelClient(BuildConfig.THREAT_INTEL_URL, BuildConfig.THREAT_INTEL_KEY)
        }
    val appScanner = AppScanner(context, signatures, threatIntel)
    val fileScanner = FileScanner(context, signatures)

    /** Domains the on-device DNS shield blocks: known-bad sites plus common trackers and ad servers. */
    val dnsBlocklist: Set<String> = BuiltInBlocklist.domains + TrackerBlocklist.domains
    val urlAnalyzer = UrlThreatAnalyzer(BuiltInBlocklist.domains)
    val smsAnalyzer = SmsScamAnalyzer(urlAnalyzer)

    val wifiInspector = WifiInspector(context)
    val privacyAuditor = PrivacyAuditor(context)
    val deviceHealth = DeviceHealth()
    val orchestrator = SecurityCheckOrchestrator(appScanner, fileScanner, wifiInspector, deviceHealth, history, settings)
    val wireGuard by lazy { WireGuardManager(context) }

    /** Latest scan result, shared between the dashboard and the results screen. */
    val lastQuickScan = MutableStateFlow<SecurityCheckOrchestrator.QuickScanResult?>(null)

    val quarantine = QuarantineManager(context)

    /** Packages the user marked as trusted; screens observe this. */
    val trustedApps = MutableStateFlow(settings.trustedApps)

    fun setTrusted(packageName: String, trusted: Boolean) {
        settings.setTrusted(packageName, trusted)
        trustedApps.value = settings.trustedApps
        lastQuickScan.value?.let { lastQuickScan.value = orchestrator.rescore(it) }
    }

    /** Drops a handled (quarantined or deleted) file from the last result and updates the score. */
    fun resolveFileThreat(name: String) {
        lastQuickScan.value?.let { result ->
            lastQuickScan.value = orchestrator.rescore(
                result.copy(fileThreats = result.fileThreats.filterNot { it.name == name }),
            )
        }
    }
}
