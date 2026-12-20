package com.crazyapps.mikhuy.data.api

import android.util.Log

actual fun platformApiLogger(): ApiLogger = ApiLogger { Log.d(ApiLogger.TAG, it) }
