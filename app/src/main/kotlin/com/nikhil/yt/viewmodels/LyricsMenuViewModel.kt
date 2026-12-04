/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nikhil.yt.db.MusicDatabase
import com.nikhil.yt.db.entities.LyricsEntity
import com.nikhil.yt.lyrics.LyricsHelper
import com.nikhil.yt.lyrics.LyricsResult
import com.nikhil.yt.models.MediaMetadata
import com.nikhil.yt.utils.NetworkConnectivityObserver
import com.nikhil.yt.utils.reportRecoverableException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
 
import javax.inject.Inject

@HiltViewModel
class LyricsMenuViewModel
@Inject
constructor(
    private val lyricsHelper: LyricsHelper,
    val database: MusicDatabase,
    private val networkConnectivity: NetworkConnectivityObserver,
) : ViewModel() {
    private var job: Job? = null
    private val searchLock = Any()
    private var searchGeneration: Long = 0L
    val results = MutableStateFlow(emptyList<LyricsResult>())
    val isLoading = MutableStateFlow(false)
    val searchFailed = MutableStateFlow(false)

    private val _isNetworkAvailable = MutableStateFlow(false)
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    init {
        viewModelScope.launch {
            networkConnectivity.networkStatus.collect { isConnected ->
                _isNetworkAvailable.value = isConnected
            }
        }
        
        // Set initial state using synchronous check
        _isNetworkAvailable.value = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true // Assume connected as fallback
        }
    }

    fun search(
        mediaId: String,
        title: String,
        artist: String,
        duration: Int,
        providerId: String? = null,
        synchronizedOnly: Boolean = false,
        album: String? = null,
    ) {
        job?.cancel()
        val generation = synchronized(searchLock) {
            ++searchGeneration
            results.value = emptyList()
            searchFailed.value = false
            isLoading.value = true
            searchGeneration
        }
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                lyricsHelper.getAllLyrics(
                    mediaId, title, artist, album, duration,
                    providerId = providerId,
                    synchronizedOnly = synchronizedOnly,
                ) { result ->
                    // Discard an old, late source result if a new track/search is active.
                    synchronized(searchLock) {
                        if (generation != searchGeneration) return@synchronized
                        results.update { current ->
                            if (current.any {
                                    it.providerName == result.providerName &&
                                        it.lyrics == result.lyrics
                                }) current else current + result
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                synchronized(searchLock) {
                    if (generation == searchGeneration) searchFailed.value = true
                }
                reportRecoverableException("LyricsMenu", "manual lyrics search", error)
            } finally {
                synchronized(searchLock) {
                    if (generation == searchGeneration) isLoading.value = false
                }
            }
        }
    }

    fun cancelSearch() {
        synchronized(searchLock) {
            ++searchGeneration
            isLoading.value = false
        }
        job?.cancel()
        job = null
    }

    fun refetchLyrics(
        mediaMetadata: MediaMetadata,
        lyricsEntity: LyricsEntity?,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val lyrics = lyricsHelper.getLyrics(mediaMetadata, forceRefresh = true)
                database.query {
                    lyricsEntity?.let(::delete)
                    upsert(LyricsEntity(mediaMetadata.id, lyrics))
                }
            } catch (error: Exception) {
                reportRecoverableException("LyricsMenu", "refetch lyrics", error)
            }
        }
    }

    fun updateLyrics(
        mediaMetadata: MediaMetadata,
        lyrics: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            database.query {
                upsert(LyricsEntity(mediaMetadata.id, lyrics))
            }
        }
    }
}
