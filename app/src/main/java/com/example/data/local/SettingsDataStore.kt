package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AudioBackendTarget
import com.example.audio.models.DspConfiguration
import com.example.audio.models.UiSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mixerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mixer360_preferences"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val SAMPLE_RATE = intPreferencesKey("dsp_sample_rate")
        val BUFFER_SIZE = intPreferencesKey("dsp_buffer_size")
        val BACKEND_TARGET = stringPreferencesKey("dsp_backend_target")
        val LOW_LATENCY = booleanPreferencesKey("dsp_low_latency")
        val FLOAT32_PROC = booleanPreferencesKey("dsp_float32")
        val INPUT_GAIN_DB = floatPreferencesKey("dsp_input_gain_db")

        val UI_PEAK_HOLD = booleanPreferencesKey("ui_peak_hold")
        val UI_SHOW_DB = booleanPreferencesKey("ui_show_db")
        val UI_COMPACT_FADERS = booleanPreferencesKey("ui_compact_faders")
        val UI_KEEP_SCREEN_ON = booleanPreferencesKey("ui_keep_screen_on")
        val UI_DEFAULT_PAGE = intPreferencesKey("ui_default_page")

        val ANALYZER_FFT_SIZE = intPreferencesKey("analyzer_fft_size")
        val ANALYZER_PEAK_HOLD = booleanPreferencesKey("analyzer_peak_hold")
        val ANALYZER_DECAY = floatPreferencesKey("analyzer_decay")
        val ANALYZER_FLOOR = floatPreferencesKey("analyzer_floor")
        val ANALYZER_RTA_OVERLAY = booleanPreferencesKey("analyzer_rta_overlay")

        val ACTIVE_CONSOLE_SNAPSHOT_JSON = stringPreferencesKey("active_console_snapshot_json")
        val SAVED_TRACK_URIS_JSON = stringPreferencesKey("saved_track_uris_json")
    }

    val dspConfiguration: Flow<DspConfiguration> = context.mixerDataStore.data.map { prefs ->
        val backendName = prefs[Keys.BACKEND_TARGET]
        val backend = AudioBackendTarget.entries.firstOrNull { it.name == backendName }
            ?: AudioBackendTarget.OBOE_AAUDIO
        DspConfiguration(
            sampleRateHz = prefs[Keys.SAMPLE_RATE] ?: 48000,
            bufferSizeFrames = prefs[Keys.BUFFER_SIZE] ?: 256,
            backendTarget = backend,
            lowLatencyMode = prefs[Keys.LOW_LATENCY] ?: true,
            float32Processing = prefs[Keys.FLOAT32_PROC] ?: true,
            inputGainDb = prefs[Keys.INPUT_GAIN_DB] ?: 0f
        )
    }

    val uiSettings: Flow<UiSettings> = context.mixerDataStore.data.map { prefs ->
        UiSettings(
            meterPeakHold = prefs[Keys.UI_PEAK_HOLD] ?: true,
            showDbReadouts = prefs[Keys.UI_SHOW_DB] ?: true,
            compactFaders = prefs[Keys.UI_COMPACT_FADERS] ?: false,
            keepScreenOn = prefs[Keys.UI_KEEP_SCREEN_ON] ?: false,
            defaultPageIndex = prefs[Keys.UI_DEFAULT_PAGE] ?: 0
        )
    }

    val analyzerConfig: Flow<AnalyzerConfig> = context.mixerDataStore.data.map { prefs ->
        AnalyzerConfig(
            fftSize = prefs[Keys.ANALYZER_FFT_SIZE] ?: 2048,
            peakHoldEnabled = prefs[Keys.ANALYZER_PEAK_HOLD] ?: true,
            decayDbPerSec = prefs[Keys.ANALYZER_DECAY] ?: 20f,
            dbRangeFloor = prefs[Keys.ANALYZER_FLOOR] ?: -90f,
            showRtaOverlay = prefs[Keys.ANALYZER_RTA_OVERLAY] ?: true
        )
    }

    val activeConsoleSnapshotJson: Flow<String?> = context.mixerDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_CONSOLE_SNAPSHOT_JSON]
    }

    val savedTrackUrisJson: Flow<String?> = context.mixerDataStore.data.map { prefs ->
        prefs[Keys.SAVED_TRACK_URIS_JSON]
    }

    suspend fun saveDspConfiguration(config: DspConfiguration) {
        context.mixerDataStore.edit { prefs ->
            prefs[Keys.SAMPLE_RATE] = config.sampleRateHz
            prefs[Keys.BUFFER_SIZE] = config.bufferSizeFrames
            prefs[Keys.BACKEND_TARGET] = config.backendTarget.name
            prefs[Keys.LOW_LATENCY] = config.lowLatencyMode
            prefs[Keys.FLOAT32_PROC] = config.float32Processing
            prefs[Keys.INPUT_GAIN_DB] = config.inputGainDb
        }
    }

    suspend fun saveUiSettings(settings: UiSettings) {
        context.mixerDataStore.edit { prefs ->
            prefs[Keys.UI_PEAK_HOLD] = settings.meterPeakHold
            prefs[Keys.UI_SHOW_DB] = settings.showDbReadouts
            prefs[Keys.UI_COMPACT_FADERS] = settings.compactFaders
            prefs[Keys.UI_KEEP_SCREEN_ON] = settings.keepScreenOn
            prefs[Keys.UI_DEFAULT_PAGE] = settings.defaultPageIndex
        }
    }

    suspend fun saveAnalyzerConfig(config: AnalyzerConfig) {
        context.mixerDataStore.edit { prefs ->
            prefs[Keys.ANALYZER_FFT_SIZE] = config.fftSize
            prefs[Keys.ANALYZER_PEAK_HOLD] = config.peakHoldEnabled
            prefs[Keys.ANALYZER_DECAY] = config.decayDbPerSec
            prefs[Keys.ANALYZER_FLOOR] = config.dbRangeFloor
            prefs[Keys.ANALYZER_RTA_OVERLAY] = config.showRtaOverlay
        }
    }

    suspend fun saveActiveConsoleSnapshotJson(json: String) {
        context.mixerDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CONSOLE_SNAPSHOT_JSON] = json
        }
    }

    suspend fun saveTrackUrisJson(json: String) {
        context.mixerDataStore.edit { prefs ->
            prefs[Keys.SAVED_TRACK_URIS_JSON] = json
        }
    }
}
