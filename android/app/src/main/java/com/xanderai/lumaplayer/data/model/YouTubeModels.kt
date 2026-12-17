package com.xanderai.lumaplayer.data.model

import androidx.compose.runtime.Immutable

enum class YouTubeFallbackSearchMode(
    val label: String,
    val subtitle: String
) {
    CONFIRM_BEFORE_SEARCH(
        label = "Confirmar antes de buscar",
        subtitle = "Muestra un diálogo con opción para buscar en YouTube cuando no haya resultados locales"
    ),
    AUTOMATIC(
        label = "Búsqueda automática",
        subtitle = "Abre YouTube directamente con la misma consulta si no hay coincidencias locales"
    )
}

enum class YouTubeErrorType {
    API_KEY_MISSING,
    QUOTA_EXCEEDED,
    FORBIDDEN_OR_KEY_INVALID,
    NETWORK,
    BAD_REQUEST,
    UNKNOWN
}

@Immutable
data class YouTubeVideoItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val channelId: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val highThumbnailUrl: String = "",
    val publishedAtIso: String = "",
    val publishedLabel: String = "",
    val durationMs: Long? = null,
    val durationLabel: String = "",
    val viewCount: Long? = null,
    val viewCountLabel: String = "",
    val isLiveContent: Boolean = false,
    val isEmbeddable: Boolean = true
)

@Immutable
data class YouTubeSearchUiState(
    val query: String = "",
    val items: List<YouTubeVideoItem> = emptyList(),
    val nextPageToken: String? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasSearched: Boolean = false,
    val isFromCache: Boolean = false,
    val errorType: YouTubeErrorType? = null,
    val errorMessage: String? = null,
    val recentQueries: List<String> = emptyList()
)

@Immutable
data class YouTubePlayerStatus(
    val videoId: String = "",
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasEnded: Boolean = false,
    val currentTimeSec: Float = 0f,
    val durationSec: Float = 0f,
    val errorCode: Int? = null,
    val errorMessage: String? = null
)
