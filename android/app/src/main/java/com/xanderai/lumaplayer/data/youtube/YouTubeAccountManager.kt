package com.xanderai.lumaplayer.data.youtube

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Arquitectura preparada para una futura vinculación opcional de cuenta YouTube
 * mediante OAuth 2.0 con consentimiento independiente de Google Drive.
 *
 * La búsqueda y reproducción pública funcionan completamente sin iniciar sesión.
 */
@Immutable
data class YouTubeAccountState(
    val isLinked: Boolean = false,
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val consentGranted: Boolean = false
)

interface YouTubeAccountPort {
    val accountState: StateFlow<YouTubeAccountState>
    suspend fun getAccessTokenIfAuthorized(): String?
    suspend fun unlinkAccount()

    companion object {
        const val YOUTUBE_READONLY_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    }
}

class StandaloneYouTubeAccountManager : YouTubeAccountPort {
    private val _accountState = MutableStateFlow(YouTubeAccountState())
    override val accountState: StateFlow<YouTubeAccountState> = _accountState.asStateFlow()

    override suspend fun getAccessTokenIfAuthorized(): String? = null

    override suspend fun unlinkAccount() {
        _accountState.value = YouTubeAccountState()
    }
}
