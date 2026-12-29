package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aurahifi_prefs")

data class StoredDspPrefs(
    val dspEnabled: Boolean = true,
    val activePresetId: String = "ldac_studio",
    val bandLevelsCsv: String = "",
    val bassBoost: Int = 120,
    val virtualizer: Int = 220,
    val loudnessMb: Int = 150,
    val preferFloatOutput: Boolean = true,
    val autoOptimizeBt: Boolean = true,
    val smoothAnimations: Boolean = true,
    val shuffleEnabled: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DSP_ENABLED = booleanPreferencesKey("dsp_enabled")
        val ACTIVE_PRESET = stringPreferencesKey("active_preset")
        val BAND_LEVELS_CSV = stringPreferencesKey("band_levels_csv")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val VIRTUALIZER = intPreferencesKey("virtualizer")
        val LOUDNESS_MB = intPreferencesKey("loudness_mb")
        val PREFER_FLOAT = booleanPreferencesKey("prefer_float")
        val AUTO_OPT_BT = booleanPreferencesKey("auto_opt_bt")
        val SMOOTH_ANIM = booleanPreferencesKey("smooth_anim")
        val SHUFFLE = booleanPreferencesKey("shuffle")
    }

    val prefsFlow: Flow<StoredDspPrefs> = context.auraDataStore.data.map { prefs ->
        StoredDspPrefs(
            dspEnabled = prefs[Keys.DSP_ENABLED] ?: true,
            activePresetId = prefs[Keys.ACTIVE_PRESET] ?: "ldac_studio",
            bandLevelsCsv = prefs[Keys.BAND_LEVELS_CSV] ?: "",
            bassBoost = prefs[Keys.BASS_BOOST] ?: 120,
            virtualizer = prefs[Keys.VIRTUALIZER] ?: 220,
            loudnessMb = prefs[Keys.LOUDNESS_MB] ?: 150,
            preferFloatOutput = prefs[Keys.PREFER_FLOAT] ?: true,
            autoOptimizeBt = prefs[Keys.AUTO_OPT_BT] ?: true,
            smoothAnimations = prefs[Keys.SMOOTH_ANIM] ?: true,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false
        )
    }

    suspend fun setDspEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.DSP_ENABLED] = enabled }
    }

    suspend fun savePreset(
        presetId: String,
        bandLevelsMb: List<Int>,
        bassBoost: Int,
        virtualizer: Int,
        loudnessMb: Int
    ) {
        context.auraDataStore.edit {
            it[Keys.ACTIVE_PRESET] = presetId
            it[Keys.BAND_LEVELS_CSV] = bandLevelsMb.joinToString(",")
            it[Keys.BASS_BOOST] = bassBoost
            it[Keys.VIRTUALIZER] = virtualizer
            it[Keys.LOUDNESS_MB] = loudnessMb
        }
    }

    suspend fun saveBandLevels(bandLevelsMb: List<Int>) {
        context.auraDataStore.edit {
            it[Keys.ACTIVE_PRESET] = "custom"
            it[Keys.BAND_LEVELS_CSV] = bandLevelsMb.joinToString(",")
        }
    }

    suspend fun setBassBoost(value: Int) {
        context.auraDataStore.edit { it[Keys.BASS_BOOST] = value }
    }

    suspend fun setVirtualizer(value: Int) {
        context.auraDataStore.edit { it[Keys.VIRTUALIZER] = value }
    }

    suspend fun setLoudnessMb(value: Int) {
        context.auraDataStore.edit { it[Keys.LOUDNESS_MB] = value }
    }

    suspend fun setPreferFloat(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.PREFER_FLOAT] = enabled }
    }

    suspend fun setAutoOptimizeBt(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.AUTO_OPT_BT] = enabled }
    }

    suspend fun setSmoothAnimations(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.SMOOTH_ANIM] = enabled }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }
}
