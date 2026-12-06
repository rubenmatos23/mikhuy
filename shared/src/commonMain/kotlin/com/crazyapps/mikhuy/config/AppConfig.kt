package com.crazyapps.mikhuy.config

import com.russhwolf.settings.Settings

/** Where player data comes from (docs/architecture.md, section 1.5). */
enum class DataMode {
    /** Sample JSON bundled in the app. The default until the backend exists. */
    Local,

    /** The backend at [AppConfig.apiBaseUrl], with the last answers cached on the device. */
    Remote,
    ;

    companion object {
        /** "remote" (any case) gives [Remote]; anything else [Local]. */
        fun parse(text: String?): DataMode = if (text.equals("remote", ignoreCase = true)) Remote else Local
    }
}

/** Set by each app shell: Android from BuildConfig (local.properties), iOS from Info.plist. */
data class AppConfig(
    val dataMode: DataMode = DataMode.Local,
    val apiBaseUrl: String = "",
    val userAgent: String = "Mikhuy",
    /** Shown in Settings → About. */
    val appVersion: String = "",
    /** Debug builds: developer entries such as a sample score from "Take photo". */
    val debugTools: Boolean = false,
) {
    /** Remote without a base URL cannot work: it falls back to local data. */
    val effectiveDataMode: DataMode
        get() = if (dataMode == DataMode.Remote && apiBaseUrl.isBlank()) DataMode.Local else dataMode
}

/** What the shared code needs from the platform. */
class AppPlatform(
    val config: AppConfig,
    /** Device-only key-value storage (SharedPreferences, NSUserDefaults). */
    val settings: Settings,
    /** Folder for the API cache; the system may clear it. */
    val cacheDir: String,
)
