package com.example.data.repository

import com.example.audio.engine.EqMath
import com.example.audio.engine.FxLibrary
import com.example.audio.models.AnalyzerConfig
import com.example.audio.models.AudioRouting
import com.example.audio.models.ConsoleSnapshotPayload
import com.example.audio.models.DspConfiguration
import com.example.audio.models.GraphicEqParameters
import com.example.audio.models.MasterMixerParameters
import com.example.audio.models.ParametricEqParameters
import com.example.audio.models.UiSettings
import com.example.data.local.MixerDao
import com.example.data.local.PresetEntity
import com.example.data.local.SceneEntity
import com.example.data.local.SettingsDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull

class MixerRepository(
    private val dao: MixerDao,
    private val settingsDataStore: SettingsDataStore
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val snapshotAdapter = moshi.adapter(ConsoleSnapshotPayload::class.java)
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    val presets: Flow<List<PresetEntity>> = dao.observePresets()
    val scenes: Flow<List<SceneEntity>> = dao.observeScenes()
    val dspConfiguration: Flow<DspConfiguration> = settingsDataStore.dspConfiguration
    val uiSettings: Flow<UiSettings> = settingsDataStore.uiSettings
    val analyzerConfig: Flow<AnalyzerConfig> = settingsDataStore.analyzerConfig

    suspend fun seedInitialPresetsAndScenesIfEmpty() {
        if (dao.getPresetCount() == 0) {
            val flatPayload = ConsoleSnapshotPayload(
                dspConfig = DspConfiguration(),
                routing = AudioRouting(),
                parametricEq = ParametricEqParameters(),
                graphicEq = GraphicEqParameters(),
                fxSlots = FxLibrary.createDefault8Slots(),
                masterMixer = MasterMixerParameters()
            )
            dao.insertPreset(
                PresetEntity(
                    name = "Studio Reference Flat",
                    category = "Factory",
                    payloadJson = snapshotAdapter.toJson(flatPayload)
                )
            )
            val liveWarmPayload = flatPayload.copy(
                parametricEq = EqMath.parametricPresets.getValue("Warm Studio"),
                graphicEq = GraphicEqParameters(
                    bypassed = false,
                    bandGainsDb = EqMath.graphicPresets.getValue("Acoustic Studio"),
                    activePresetName = "Acoustic Studio"
                )
            )
            dao.insertPreset(
                PresetEntity(
                    name = "Acoustic Studio Warm",
                    category = "Factory",
                    payloadJson = snapshotAdapter.toJson(liveWarmPayload)
                )
            )
            val edmPayload = flatPayload.copy(
                parametricEq = EqMath.parametricPresets.getValue("EDM Festival"),
                graphicEq = GraphicEqParameters(
                    bypassed = false,
                    bandGainsDb = EqMath.graphicPresets.getValue("Club & EDM"),
                    activePresetName = "Club & EDM"
                )
            )
            dao.insertPreset(
                PresetEntity(
                    name = "EDM Festival Punch",
                    category = "Factory",
                    payloadJson = snapshotAdapter.toJson(edmPayload)
                )
            )
            val hiphopPayload = flatPayload.copy(
                parametricEq = EqMath.parametricPresets.getValue("Deep Sub Bass"),
                graphicEq = GraphicEqParameters(
                    bypassed = false,
                    bandGainsDb = EqMath.graphicPresets.getValue("Hip-Hop Heavy"),
                    activePresetName = "Hip-Hop Heavy"
                )
            )
            dao.insertPreset(
                PresetEntity(
                    name = "Hip-Hop Sub Heavy",
                    category = "Factory",
                    payloadJson = snapshotAdapter.toJson(hiphopPayload)
                )
            )
            val rockPayload = flatPayload.copy(
                parametricEq = EqMath.parametricPresets.getValue("Rock Stadium"),
                graphicEq = GraphicEqParameters(
                    bypassed = false,
                    bandGainsDb = EqMath.graphicPresets.getValue("Rock & Metal"),
                    activePresetName = "Rock & Metal"
                )
            )
            dao.insertPreset(
                PresetEntity(
                    name = "Rock Stadium Live",
                    category = "Factory",
                    payloadJson = snapshotAdapter.toJson(rockPayload)
                )
            )
        }
        if (dao.getSceneCount() == 0) {
            val defaultScene = ConsoleSnapshotPayload(
                dspConfig = DspConfiguration(),
                routing = AudioRouting(),
                parametricEq = ParametricEqParameters(),
                graphicEq = GraphicEqParameters(),
                fxSlots = FxLibrary.createDefault8Slots(),
                masterMixer = MasterMixerParameters()
            )
            dao.insertScene(
                SceneEntity(
                    sceneNumber = 1,
                    name = "Init Console Scene 01",
                    payloadJson = snapshotAdapter.toJson(defaultScene)
                )
            )
        }
    }

    suspend fun savePreset(name: String, category: String, payload: ConsoleSnapshotPayload) {
        val json = snapshotAdapter.toJson(payload)
        dao.insertPreset(
            PresetEntity(
                name = name.trim(),
                category = category,
                payloadJson = json,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun renamePreset(id: Long, newName: String) {
        if (newName.isNotBlank()) {
            dao.renamePreset(id, newName.trim())
        }
    }

    suspend fun deletePreset(id: Long) {
        dao.deletePreset(id)
    }

    suspend fun saveScene(sceneNumber: Int, name: String, payload: ConsoleSnapshotPayload) {
        val json = snapshotAdapter.toJson(payload)
        dao.insertScene(
            SceneEntity(
                sceneNumber = sceneNumber,
                name = name.trim(),
                payloadJson = json,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameScene(id: Long, newName: String) {
        if (newName.isNotBlank()) {
            dao.renameScene(id, newName.trim())
        }
    }

    suspend fun deleteScene(id: Long) {
        dao.deleteScene(id)
    }

    fun decodePayload(json: String): ConsoleSnapshotPayload? {
        return runCatching { snapshotAdapter.fromJson(json) }.getOrNull()
    }

    suspend fun persistActiveConsoleSnapshot(payload: ConsoleSnapshotPayload) {
        settingsDataStore.saveActiveConsoleSnapshotJson(snapshotAdapter.toJson(payload))
    }

    suspend fun loadActiveConsoleSnapshot(): ConsoleSnapshotPayload? {
        val json = settingsDataStore.activeConsoleSnapshotJson.firstOrNull() ?: return null
        return decodePayload(json)
    }

    suspend fun saveDspConfiguration(config: DspConfiguration) {
        settingsDataStore.saveDspConfiguration(config)
    }

    suspend fun saveUiSettings(settings: UiSettings) {
        settingsDataStore.saveUiSettings(settings)
    }

    suspend fun saveAnalyzerConfig(config: AnalyzerConfig) {
        settingsDataStore.saveAnalyzerConfig(config)
    }

    suspend fun persistTrackUris(uris: List<String>) {
        settingsDataStore.saveTrackUrisJson(stringListAdapter.toJson(uris))
    }

    suspend fun loadSavedTrackUris(): List<String> {
        val json = settingsDataStore.savedTrackUrisJson.firstOrNull() ?: return emptyList()
        return runCatching { stringListAdapter.fromJson(json) }.getOrNull().orEmpty()
    }
}
