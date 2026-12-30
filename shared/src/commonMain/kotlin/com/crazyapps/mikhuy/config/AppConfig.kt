package com.crazyapps.mikhuy.config

import com.crazyapps.mikhuy.data.auth.SecureStore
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
         * in Settings) or a way to sign in ([canSignIn]) means [Remote]; otherwise [Local].
         */
        fun resolve(setting: DataMode?, apiToken: String, canSignIn: Boolean = false): DataMode =
            setting ?: if (apiToken.isNotBlank() || canSignIn) Remote else Local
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
     * When set, it is used instead of a signed-in session and the login screen never shows.
     */
    val apiToken: String = "",
    /**
     * The backend's Google client ID (type "Web application"), the audience of the ID token. Public,
     * not a secret. Empty: no Google sign-in in this build.
     */
    val googleWebClientId: String = "",
    val userAgent: String = "Mikhuy",
    /** Shown in Settings → About. */
    val appVersion: String = "",
    /** Debug builds: developer entries such as the score picker on the cooking finish page. */
    val debugTools: Boolean = false,
) {
    /** This build can sign players in to a backend. */
    val canSignIn: Boolean get() = googleWebClientId.isNotBlank() && apiBaseUrl.isNotBlank()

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
    /** Encrypted storage for the session (Android Keystore, iOS Keychain). */
    val secureStore: SecureStore,
)
