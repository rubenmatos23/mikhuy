package com.crazyapps.mikhuy.config

import com.crazyapps.mikhuy.data.auth.KeychainSecureStore
import com.russhwolf.settings.NSUserDefaultsSettings
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask

/**
 * Data settings come from Info.plist keys (all optional), filled from iosApp/Configuration:
 * `MikhuyDataMode` ("local" or "remote"; empty: remote when a token is set), `MikhuyApiBaseUrl`
 * and `MikhuyApiToken` (Debug only, from the gitignored Secrets.xcconfig).
 */
@OptIn(ExperimentalNativeApi::class)
fun iosPlatform(): AppPlatform {
    val bundle = NSBundle.mainBundle
    fun info(key: String): String? = bundle.objectForInfoDictionaryKey(key) as? String
    val version = info("CFBundleShortVersionString") ?: "0"
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String ?: ""
    val apiToken = info("MikhuyApiToken").orEmpty().trim()
    val defaults = NSUserDefaults.standardUserDefaults
    val secureStore = KeychainSecureStore()
    // The Keychain outlives an uninstall: a new installation starts signed out.
    if (!defaults.boolForKey(INSTALLED)) {
        secureStore.write(null)
        defaults.setBool(true, INSTALLED)
    }
    return AppPlatform(
        config = AppConfig(
            dataMode = DataMode.parse(info("MikhuyDataMode")),
            apiBaseUrl = info("MikhuyApiBaseUrl").orEmpty(),
            apiToken = apiToken,
            userAgent = "Mikhuy/$version (iOS)",
            appVersion = version,
            debugTools = Platform.isDebugBinary,
        ),
        settings = NSUserDefaultsSettings(defaults),
        cacheDir = "$caches/api",
        secureStore = secureStore,
    )
}

private const val INSTALLED = "auth.installed"
