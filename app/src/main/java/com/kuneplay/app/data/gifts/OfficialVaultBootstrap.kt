package com.kuneplay.app.data.gifts

import android.content.Context

/**
 * Reflection loader that attaches the official [com.kuneplay.app.core.gifts.SupporterVaultBridge]
 * when compiled into official release builds, while allowing open-source source trees
 * to omit the `com.kuneplay.app.official` package without compile errors.
 */
object OfficialVaultBootstrap {
    private const val OFFICIAL_BRIDGE_CLASS = "com.kuneplay.app.official.OfficialSupporterVaultBridge"

    fun registerIfPresent(context: Context) {
        runCatching {
            val bridgeClass = Class.forName(OFFICIAL_BRIDGE_CLASS)
            val registerMethod = bridgeClass.getMethod("register", Context::class.java)
            registerMethod.invoke(null, context.applicationContext)
        }
    }
}
