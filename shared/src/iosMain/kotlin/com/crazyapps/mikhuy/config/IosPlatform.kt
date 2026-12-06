package com.crazyapps.mikhuy.config

import com.russhwolf.settings.NSUserDefaultsSettings
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/**
 * Data settings come from Info.plist keys (all optional):
 * `MikhuyDataMode` ("local" or "remote") and `MikhuyApiBaseUrl`.
 */
fun iosPlatform(): AppPlatform {
    val bundle = NSBundle.mainBundle
    fun info(key: String): String? = bundle.objectForInfoDictionaryKey(key) as? String
    val version = info("CFBundleShortVersionString") ?: "0"
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: ""
    return AppPlatform(
        config = AppConfig(
            dataMode = DataMode.parse(info("MikhuyDataMode")),
            apiBaseUrl = info("MikhuyApiBaseUrl").orEmpty(),
            userAgent = "Mikhuy/$version (iOS)",
            appVersion = version,
        ),
        settings = NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults),
        cacheDir = "$caches/api",
    )
}
