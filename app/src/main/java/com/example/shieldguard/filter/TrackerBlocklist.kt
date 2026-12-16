package com.example.shieldguard.filter

/**
 * Common ad and tracking domains blocked by the on-device DNS shield. Subdomains match too.
 * Short on purpose so it doesn't break apps; swap in a maintained list (check its license) for more.
 */
object TrackerBlocklist {
    val domains: Set<String> = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "app-measurement.com",
        "adservice.google.com",
        "scorecardresearch.com",
        "adnxs.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "moatads.com",
        "applovin.com",
        "applvn.com",
        "unityads.unity3d.com",
        "ads.yahoo.com",
        "adcolony.com",
        "chartboost.com",
        "inmobi.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "amazon-adsystem.com",
        "quantserve.com",
        "hotjar.com",
        "mixpanel.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "startappservice.com",
    )
}
