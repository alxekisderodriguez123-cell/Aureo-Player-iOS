package com.xanderai.lumaplayer.data.ai

import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Installs Firebase App Check Play Integrity provider in release builds.
 */
object LumaAppCheckInstaller {
    const val providerName: String = "PlayIntegrityAppCheckProviderFactory"

    fun install(app: FirebaseApp) {
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
    }
}
