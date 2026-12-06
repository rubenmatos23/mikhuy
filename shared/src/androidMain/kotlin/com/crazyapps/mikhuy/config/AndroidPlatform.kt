package com.crazyapps.mikhuy.config

import android.content.Context
import com.russhwolf.settings.SharedPreferencesSettings
import java.io.File

fun androidPlatform(context: Context, config: AppConfig): AppPlatform = AppPlatform(
    config = config,
    settings = SharedPreferencesSettings(context.getSharedPreferences("mikhuy", Context.MODE_PRIVATE)),
    cacheDir = File(context.cacheDir, "api").path,
)
