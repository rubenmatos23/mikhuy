package com.crazyapps.mikhuy.data.api

actual fun platformApiLogger(): ApiLogger = ApiLogger { println("${ApiLogger.TAG}: $it") }
