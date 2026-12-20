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
        /** "remote" (any case) gives [Remote], empty gives null (not set); anything else [Local]. */
        fun parse(text: String?): DataMode? = when {
            text.isNullOrBlank() -> null
            text.trim().equals("remote", ignoreCase = true) -> Remote
            else -> Local
        }

        /**
         * The mode an app shell asked for. When none is set, an API token (from the build or pasted
         * in Settings) means the developer wants the backend ([Remote]); otherwise [Local].
         */
        fun resolve(setting: DataMode?, apiToken: String): DataMode =
            setting ?: if (apiToken.isNotBlank()) Remote else Local
    }
}

/** Set by each app shell: Android from BuildConfig (local.properties), iOS from Info.plist. */
data class AppConfig(
    /** Null when not set: see [DataMode.resolve]. */
    val dataMode: DataMode? = null,
    val apiBaseUrl: String = "",
    /**
     * Debug builds only: a fixed backend API token (Android: local.properties `mikhuy.apiToken`;
     * iOS: Info.plist `MikhuyApiToken` from the gitignored Secrets.xcconfig). Empty means no token.
     * Replaced by Google / Apple sign-in later.
     */
    val apiToken: String = "",
    val userAgent: String = "Mikhuy",
    /** Shown in Settings → About. */
    val appVersion: String = "",
    /** Debug builds: developer entries such as a sample score from "Take photo". */
    val debugTools: Boolean = false,
) {
    /** Keeps the token out of logs. */
    override fun toString(): String =
        "AppConfig(dataMode=$dataMode, apiBaseUrl=$apiBaseUrl, apiToken=${if (apiToken.isBlank()) "none" else "set"}, " +
            "userAgent=$userAgent, appVersion=$appVersion, debugTools=$debugTools)"
}

/** What the shared code needs from the platform. */
class AppPlatform(
    val config: AppConfig,
    /** Device-only key-value storage (SharedPreferences, NSUserDefaults). */
    val settings: Settings,
    /** Folder for the API cache; the system may clear it. */
    val cacheDir: String,
)
