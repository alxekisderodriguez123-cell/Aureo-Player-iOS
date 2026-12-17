package com.xanderai.lumaplayer.data.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.xanderai.lumaplayer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class GoogleSignInOutcome {
    data class Success(val profile: GoogleAccountProfile) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class ConfigurationMissing(val message: String) : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

sealed class DriveAuthOutcome {
    data class Authorized(val accessToken: String) : DriveAuthOutcome()
    data class ResolutionRequired(val intentSender: IntentSender) : DriveAuthOutcome()
    data class Error(val message: String) : DriveAuthOutcome()
}

class GoogleAuthManager(private val context: Context) {

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }

    private val credentialManager by lazy { CredentialManager.create(context) }

    fun isWebClientIdConfigured(): Boolean = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun signInWithGoogle(activity: Activity): GoogleSignInOutcome {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isEmpty()) {
            return GoogleSignInOutcome.ConfigurationMissing(
                "Falta configurar el ID de cliente web OAuth (LUMA_GOOGLE_WEB_CLIENT_ID) en gradle.properties para iniciar sesión con Google."
            )
        }

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            extractProfileFromCredential(result.credential)
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (_: NoCredentialException) {
            tryGoogleIdFallback(activity, webClientId)
        } catch (t: Throwable) {
            tryGoogleIdFallback(activity, webClientId, fallbackError = t)
        }
    }

    private suspend fun tryGoogleIdFallback(
        activity: Activity,
        webClientId: String,
        fallbackError: Throwable? = null
    ): GoogleSignInOutcome {
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            extractProfileFromCredential(result.credential)
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (t: Throwable) {
            val msg = t.localizedMessage ?: fallbackError?.localizedMessage
                ?: "No se pudo completar el inicio de sesión con Google."
            GoogleSignInOutcome.Error(msg)
        }
    }

    private fun extractProfileFromCredential(credential: androidx.credentials.Credential): GoogleSignInOutcome {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            val profile = GoogleAccountProfile(
                email = googleCred.id,
                displayName = googleCred.displayName?.takeIf { it.isNotBlank() } ?: googleCred.id,
                photoUrl = googleCred.profilePictureUri?.toString()
            )
            return GoogleSignInOutcome.Success(profile)
        }
        return GoogleSignInOutcome.Error("Credencial de Google no compatible recibida del sistema.")
    }

    suspend fun authorizeDriveScope(): DriveAuthOutcome = withContext(Dispatchers.IO) {
        try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .await()

            val pending = result.pendingIntent
            if (result.hasResolution() && pending != null) {
                DriveAuthOutcome.ResolutionRequired(pending.intentSender)
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveAuthOutcome.Authorized(token)
                } else {
                    DriveAuthOutcome.Error("Google no devolvió un token de acceso válido para Google Drive.")
                }
            }
        } catch (t: Throwable) {
            DriveAuthOutcome.Error(
                t.localizedMessage ?: "No se pudo verificar la autorización de Google Drive."
            )
        }
    }

    fun extractTokenFromResolutionIntent(data: Intent?): DriveAuthOutcome {
        if (data == null) {
            return DriveAuthOutcome.Error("Autorización de Google Drive cancelada por el usuario.")
        }
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveAuthOutcome.Authorized(token)
            } else {
                DriveAuthOutcome.Error("No se concedió el permiso de acceso a Google Drive.")
            }
        } catch (t: Throwable) {
            DriveAuthOutcome.Error(
                t.localizedMessage ?: "No se pudo completar la autorización de Google Drive."
            )
        }
    }

    suspend fun signOut() {
        runCatching {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
