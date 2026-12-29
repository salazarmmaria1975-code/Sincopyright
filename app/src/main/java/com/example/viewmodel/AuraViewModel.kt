package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AuraHiFiApp
import com.example.audio.AudioDspController
import com.example.audio.BluetoothAudioMonitor
import com.example.audio.HiResPlayerEngine
import com.example.audio.PlaybackService
import com.example.data.AudioMetadataExtractor
import com.example.data.PreferencesRepository
import com.example.data.TrackEntity
import com.example.model.AudioEngineState
import com.example.model.BluetoothAudioState
import com.example.model.EqPreset
import com.example.model.EqPresets
import com.example.model.LibraryFilter
import com.example.model.PlaybackUiState
import com.example.model.TrackItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val trackDao = (application as AuraHiFiApp).database.trackDao()
    private val prefsRepo = PreferencesRepository(appContext)
    private val extractor = AudioMetadataExtractor(appContext)
    private val btMonitor = BluetoothAudioMonitor(appContext)
    private val dspController = AudioDspController()

    private val _engineState = MutableStateFlow(AudioEngineState())
    val engineState: StateFlow<AudioEngineState> = _engineState.asStateFlow()

    private val playerEngine = HiResPlayerEngine(appContext) { sessionId ->
        val updated = dspController.attachToSession(sessionId, _engineState.value)
        _engineState.value = updated
    }

    val playbackState: StateFlow<PlaybackUiState> = playerEngine.state
    val bluetoothState: StateFlow<BluetoothAudioState> = btMonitor.state

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val userTracks: StateFlow<List<TrackItem>> = trackDao.observeAll()
        .map { entities -> entities.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredTracks: StateFlow<List<TrackItem>> = combine(
        userTracks,
        _libraryFilter,
        _searchQuery
    ) { tracks, filter, query ->
        val q = query.trim().lowercase()
        tracks.filter { track ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.HIRES -> track.isHiRes
                LibraryFilter.LOSSLESS -> track.isLossless
                LibraryFilter.FAVORITES -> track.isFavorite
            }
            val matchesQuery = q.isEmpty() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q) ||
                track.formatLabel.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        btMonitor.startMonitoring()

        PlaybackService.commandListener = object : PlaybackService.CommandListener {
            override fun onTogglePlayPause() = togglePlayPause()
            override fun onNext() = nextTrack()
            override fun onPrevious() = previousTrack()
        }

        // Load saved DSP preferences once
        viewModelScope.launch {
            val prefs = prefsRepo.prefsFlow.first()
            val savedLevels = prefs.bandLevelsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            val preset = EqPresets.all.firstOrNull { it.id == prefs.activePresetId } ?: EqPresets.LdacStudio
            val baseBands = AudioEngineState.defaultDisplayBands().let { defaults ->
                if (savedLevels.size == defaults.size) {
                    defaults.mapIndexed { i, b -> b.copy(levelMb = savedLevels[i]) }
                } else {
                    dspController.mapPresetToBands(preset, defaults)
                }
            }
            _engineState.value = _engineState.value.copy(
                dspEnabled = prefs.dspEnabled,
                activePresetId = prefs.activePresetId,
                eqBands = baseBands,
                bassBoostStrength = prefs.bassBoost,
                virtualizerStrength = prefs.virtualizer,
                loudnessGainMb = prefs.loudnessMb,
                preferFloatOutput = prefs.preferFloatOutput,
                autoOptimizeBt = prefs.autoOptimizeBt,
                smoothAnimations = prefs.smoothAnimations
            )
            playerEngine.setPreferFloatOutput(prefs.preferFloatOutput)
        }

        // Keep ExoPlayer queue synchronized with user's imported library
        viewModelScope.launch {
            userTracks.collect { tracks ->
                playerEngine.updateQueue(tracks)
            }
        }
    }

    fun setFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearPlayerError() {
        playerEngine.clearError()
    }

    fun importAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            var added = 0
            val entities = mutableListOf<TrackEntity>()
            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val item = extractor.extractTrack(uri)
                if (item != null) {
                    entities.add(TrackEntity.fromModel(item))
                    added++
                }
            }
            if (entities.isNotEmpty()) {
                trackDao.insertAll(entities)
                _statusBanner.value = if (added == 1) {
                    "Se añadió 1 pista a tu biblioteca"
                } else {
                    "Se añadieron $added pistas a tu biblioteca"
                }
            } else {
                _statusBanner.value = "No se encontraron archivos de audio compatibles"
            }
            _isImporting.value = false
        }
    }

    fun importAudioFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isImporting.value = true
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val foundUris = extractor.scanFolderTree(treeUri)
            val entities = mutableListOf<TrackEntity>()
            for (uri in foundUris) {
                val item = extractor.extractTrack(uri)
                if (item != null) {
                    entities.add(TrackEntity.fromModel(item))
                }
            }
            if (entities.isNotEmpty()) {
                trackDao.insertAll(entities)
                _statusBanner.value = "Carpeta importada: ${entities.size} pistas añadidas"
            } else {
                _statusBanner.value = "No se detectaron pistas de audio en la carpeta"
            }
            _isImporting.value = false
        }
    }

    fun playFromExternalIntent(uri: Uri) {
        viewModelScope.launch {
            val item = extractor.extractTrack(uri) ?: return@launch
            trackDao.insertAll(listOf(TrackEntity.fromModel(item)))
            playerEngine.playTrack(item, listOf(item) + userTracks.value)
        }
    }

    fun playTrack(track: TrackItem) {
        val queue = filteredTracks.value.ifEmpty { userTracks.value.ifEmpty { listOf(track) } }
        playerEngine.playTrack(track, queue)
    }

    fun togglePlayPause() {
        if (playerEngine.state.value.currentTrack == null) {
            val first = userTracks.value.firstOrNull() ?: return
            playTrack(first)
        } else {
            playerEngine.togglePlayPause()
        }
    }

    fun nextTrack() = playerEngine.next()
    fun previousTrack() = playerEngine.previous()
    fun seekTo(positionMs: Long) = playerEngine.seekTo(positionMs)

    fun toggleShuffle() {
        val enabled = playerEngine.toggleShuffle()
        viewModelScope.launch { prefsRepo.setShuffle(enabled) }
    }

    fun cycleRepeatMode() = playerEngine.cycleRepeatMode()

    fun toggleFavorite(track: TrackItem) {
        val newFav = !track.isFavorite
        viewModelScope.launch {
            trackDao.setFavorite(track.id, newFav)
        }
    }

    fun removeTrack(track: TrackItem) {
        viewModelScope.launch {
            if (playbackState.value.currentTrack?.id == track.id) {
                playerEngine.stopAll()
            }
            trackDao.deleteById(track.id)
        }
    }

    // ---- DSP / Equalizer controls ----

    fun setDspEnabled(enabled: Boolean) {
        val updated = _engineState.value.copy(dspEnabled = enabled)
        _engineState.value = updated
        dspController.applyAll(updated)
        viewModelScope.launch { prefsRepo.setDspEnabled(enabled) }
    }

    fun applyPreset(preset: EqPreset) {
        val current = _engineState.value
        val mappedBands = dspController.mapPresetToBands(preset, current.eqBands)
        val updated = current.copy(
            dspEnabled = true,
            activePresetId = preset.id,
            eqBands = mappedBands,
            bassBoostStrength = preset.bassBoost,
            virtualizerStrength = preset.virtualizer,
            loudnessGainMb = preset.loudnessGainMb
        )
        _engineState.value = updated
        dspController.applyAll(updated)
        viewModelScope.launch {
            prefsRepo.savePreset(
                presetId = preset.id,
                bandLevelsMb = mappedBands.map { it.levelMb },
                bassBoost = preset.bassBoost,
                virtualizer = preset.virtualizer,
                loudnessMb = preset.loudnessGainMb
            )
        }
    }

    fun updateBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _engineState.value
        val updatedBands = current.eqBands.map { band ->
            if (band.index == bandIndex) {
                band.copy(levelMb = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb))
            } else band
        }
        val updated = current.copy(activePresetId = "custom", eqBands = updatedBands)
        _engineState.value = updated
        dspController.setBandLevel(bandIndex, levelMb)
        viewModelScope.launch {
            prefsRepo.saveBandLevels(updatedBands.map { it.levelMb })
        }
    }

    fun updateBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        val updated = _engineState.value.copy(bassBoostStrength = clamped)
        _engineState.value = updated
        dspController.applyAll(updated)
        viewModelScope.launch { prefsRepo.setBassBoost(clamped) }
    }

    fun updateVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        val updated = _engineState.value.copy(virtualizerStrength = clamped)
        _engineState.value = updated
        dspController.applyAll(updated)
        viewModelScope.launch { prefsRepo.setVirtualizer(clamped) }
    }

    fun updateLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1200)
        val updated = _engineState.value.copy(loudnessGainMb = clamped)
        _engineState.value = updated
        dspController.applyAll(updated)
        viewModelScope.launch { prefsRepo.setLoudnessMb(clamped) }
    }

    fun setPreferFloatOutput(enabled: Boolean) {
        _engineState.update { it.copy(preferFloatOutput = enabled) }
        playerEngine.setPreferFloatOutput(enabled)
        viewModelScope.launch { prefsRepo.setPreferFloat(enabled) }
    }

    fun setAutoOptimizeBt(enabled: Boolean) {
        _engineState.update { it.copy(autoOptimizeBt = enabled) }
        viewModelScope.launch { prefsRepo.setAutoOptimizeBt(enabled) }
    }

    fun setSmoothAnimations(enabled: Boolean) {
        _engineState.update { it.copy(smoothAnimations = enabled) }
        viewModelScope.launch { prefsRepo.setSmoothAnimations(enabled) }
    }

    // ---- Bluetooth Actions ----

    fun refreshBluetoothState() = btMonitor.refresh()
    fun openBluetoothSettings(): Boolean = btMonitor.openBluetoothSettings()
    fun openDeveloperOptions(): Boolean = btMonitor.openDeveloperOptions()

    override fun onCleared() {
        PlaybackService.commandListener = null
        btMonitor.stopMonitoring()
        playerEngine.release()
        dspController.releaseEffects()
        super.onCleared()
    }
}
