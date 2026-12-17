package com.xanderai.lumaplayer.data.youtube

import com.xanderai.lumaplayer.data.model.YouTubeErrorType
import com.xanderai.lumaplayer.data.model.YouTubeSearchUiState
import com.xanderai.lumaplayer.data.model.YouTubeVideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class YouTubeRepository(
    private val apiService: YouTubeApiService,
    val accountPort: YouTubeAccountPort
) {
    private data class CachedSearchEntry(
        val page: YouTubeSearchPage,
        val timestampMs: Long
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(YouTubeSearchUiState())
    val uiState: StateFlow<YouTubeSearchUiState> = _uiState.asStateFlow()

    private val _selectedVideo = MutableStateFlow<YouTubeVideoItem?>(null)
    val selectedVideo: StateFlow<YouTubeVideoItem?> = _selectedVideo.asStateFlow()

    private var activeSearchJob: Job? = null
    private var debounceJob: Job? = null
    private var loadMoreJob: Job? = null

    private val memoryCache = object : LinkedHashMap<String, CachedSearchEntry>(36, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSearchEntry>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    fun isApiConfigured(): Boolean = apiService.isApiKeyConfigured()

    fun updateQueryText(newQuery: String, autoSearchDebounced: Boolean = true) {
        _uiState.update { it.copy(query = newQuery) }
        debounceJob?.cancel()

        val clean = newQuery.trim()
        if (clean.isEmpty()) {
            activeSearchJob?.cancel()
            loadMoreJob?.cancel()
            _uiState.update {
                it.copy(
                    items = emptyList(),
                    nextPageToken = null,
                    isLoading = false,
                    isLoadingMore = false,
                    hasSearched = false,
                    isFromCache = false,
                    errorType = null,
                    errorMessage = null
                )
            }
            return
        }

        if (!autoSearchDebounced || clean.length < 2) return

        debounceJob = scope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            executeSearch(query = clean, bypassCache = false)
        }
    }

    fun submitSearch(query: String = _uiState.value.query) {
        debounceJob?.cancel()
        val clean = query.trim()
        _uiState.update { it.copy(query = clean) }
        if (clean.isEmpty()) return
        executeSearch(query = clean, bypassCache = false)
    }

    fun refreshCurrentSearch() {
        debounceJob?.cancel()
        val clean = _uiState.value.query.trim()
        if (clean.isEmpty()) return
        executeSearch(query = clean, bypassCache = true)
    }

    fun loadNextPage() {
        val current = _uiState.value
        val clean = current.query.trim()
        val token = current.nextPageToken
        if (clean.isEmpty() || token.isNullOrBlank() || current.isLoading || current.isLoadingMore) return

        loadMoreJob?.cancel()
        loadMoreJob = scope.launch {
            val cacheKey = buildCacheKey(clean, token)
            val cached = getValidCachedPage(cacheKey)
            if (cached != null) {
                appendPageResults(cached, fromCache = true)
                return@launch
            }

            _uiState.update { it.copy(isLoadingMore = true, errorType = null, errorMessage = null) }
            try {
                val page = apiService.searchVideos(query = clean, pageToken = token)
                putCachedPage(cacheKey, page)
                appendPageResults(page, fromCache = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: YouTubeApiException) {
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        errorType = e.type,
                        errorMessage = e.message
                    )
                }
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingMore = false,
                        errorType = YouTubeErrorType.UNKNOWN,
                        errorMessage = "No se pudieron cargar más resultados."
                    )
                }
            }
        }
    }

    fun selectVideo(item: YouTubeVideoItem) {
        _selectedVideo.value = item
    }

    fun findCachedVideoById(videoId: String): YouTubeVideoItem? {
        return _selectedVideo.value?.takeIf { it.videoId == videoId }
            ?: _uiState.value.items.firstOrNull { it.videoId == videoId }
    }

    private fun executeSearch(query: String, bypassCache: Boolean) {
        activeSearchJob?.cancel()
        loadMoreJob?.cancel()

        val cacheKey = buildCacheKey(query, null)
        if (!bypassCache) {
            val cached = getValidCachedPage(cacheKey)
            if (cached != null) {
                recordRecentQuery(query)
                _uiState.update {
                    it.copy(
                        query = query,
                        items = cached.items,
                        nextPageToken = cached.nextPageToken,
                        isLoading = false,
                        isLoadingMore = false,
                        hasSearched = true,
                        isFromCache = true,
                        errorType = null,
                        errorMessage = null
                    )
                }
                return
            }
        }

        activeSearchJob = scope.launch {
            _uiState.update {
                it.copy(
                    query = query,
                    isLoading = true,
                    isLoadingMore = false,
                    hasSearched = true,
                    isFromCache = false,
                    errorType = null,
                    errorMessage = null
                )
            }
            try {
                val page = apiService.searchVideos(query = query, pageToken = null)
                putCachedPage(cacheKey, page)
                recordRecentQuery(query)
                _uiState.update {
                    it.copy(
                        query = query,
                        items = page.items,
                        nextPageToken = page.nextPageToken,
                        isLoading = false,
                        isLoadingMore = false,
                        hasSearched = true,
                        isFromCache = false,
                        errorType = null,
                        errorMessage = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: YouTubeApiException) {
                _uiState.update {
                    it.copy(
                        query = query,
                        isLoading = false,
                        isLoadingMore = false,
                        hasSearched = true,
                        errorType = e.type,
                        errorMessage = e.message
                    )
                }
            } catch (_: Throwable) {
                _uiState.update {
                    it.copy(
                        query = query,
                        isLoading = false,
                        isLoadingMore = false,
                        hasSearched = true,
                        errorType = YouTubeErrorType.UNKNOWN,
                        errorMessage = "Ocurrió un error al buscar en YouTube. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    private fun appendPageResults(page: YouTubeSearchPage, fromCache: Boolean) {
        _uiState.update { current ->
            val existingIds = current.items.mapTo(HashSet(current.items.size)) { it.videoId }
            val uniqueNew = page.items.filter { it.videoId !in existingIds }
            current.copy(
                items = current.items + uniqueNew,
                nextPageToken = page.nextPageToken,
                isLoadingMore = false,
                isFromCache = fromCache,
                errorType = null,
                errorMessage = null
            )
        }
    }

    private fun recordRecentQuery(query: String) {
        _uiState.update { state ->
            val updated = (listOf(query) + state.recentQueries.filterNot { it.equals(query, ignoreCase = true) })
                .take(MAX_RECENT_QUERIES)
            state.copy(recentQueries = updated)
        }
    }

    private fun buildCacheKey(query: String, pageToken: String?): String {
        val normalized = query.trim().lowercase().replace(Regex("\\s+"), " ")
        return "$normalized|${pageToken.orEmpty()}"
    }

    @Synchronized
    private fun getValidCachedPage(key: String): YouTubeSearchPage? {
        val entry = memoryCache[key] ?: return null
        val age = System.currentTimeMillis() - entry.timestampMs
        return if (age <= CACHE_TTL_MS) {
            entry.page
        } else {
            memoryCache.remove(key)
            null
        }
    }

    @Synchronized
    private fun putCachedPage(key: String, page: YouTubeSearchPage) {
        memoryCache[key] = CachedSearchEntry(
            page = page,
            timestampMs = System.currentTimeMillis()
        )
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 550L
        private const val CACHE_TTL_MS = 12L * 60L * 1000L
        private const val MAX_CACHE_ENTRIES = 36
        private const val MAX_RECENT_QUERIES = 8
    }
}
