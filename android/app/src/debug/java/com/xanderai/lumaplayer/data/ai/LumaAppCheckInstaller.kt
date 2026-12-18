package com.xanderai.lumaplayer.data.ai

import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Installs Firebase App Check Debug provider exclusively in debug builds.
 */
object LumaAppCheckInstaller {
    const val providerName: String = "DebugAppCheckProviderFactory"

    fun install(app: FirebaseApp) {
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    }
}
