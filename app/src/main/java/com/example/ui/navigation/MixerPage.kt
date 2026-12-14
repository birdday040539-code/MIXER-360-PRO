package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector

enum class MixerPage(
    val pageNumber: Int,
    val routeId: String,
    val shortLabel: String,
    val fullTitle: String,
    val icon: ImageVector
) {
    DASHBOARD(1, "page_01_dashboard", "HOME", "01 Dashboard", Icons.Default.Dashboard),
    MUSIC_PLAYER(2, "page_02_music_player", "PLAYER", "02 Music Player", Icons.Default.LibraryMusic),
    PARAMETRIC_EQ(3, "page_03_parametric_eq", "PEQ", "03 Parametric EQ", Icons.Default.GraphicEq),
    GRAPHIC_EQ(4, "page_04_graphic_eq", "GEQ", "04 Graphic EQ 31", Icons.Default.Equalizer),
    FX_RACK(5, "page_05_fx_rack", "FX RACK", "05 FX Rack 1–8", Icons.Default.Tune),
    FX_EDITOR(6, "page_06_fx_editor", "FX EDIT", "06 FX Editor", Icons.Default.AutoFixHigh),
    ANALYZER(7, "page_07_analyzer", "ANALYZER", "07 Analyzer", Icons.Default.Analytics),
    MASTER_MIXER(8, "page_08_master_mixer", "MASTER", "08 Master Mixer", Icons.Default.VolumeUp),
    PRESETS_SETTINGS(9, "page_09_presets_settings", "PRESETS", "09 Presets & Settings", Icons.Default.Settings);

    companion object {
        fun fromIndex(index: Int): MixerPage = entries.getOrElse(index) { DASHBOARD }
    }
}

enum class BottomNavGroup(val label: String, val primaryPage: MixerPage) {
    HOME("Home", MixerPage.DASHBOARD),
    PLAYER("Player", MixerPage.MUSIC_PLAYER),
    EQ("EQ", MixerPage.PARAMETRIC_EQ),
    FX("FX", MixerPage.FX_RACK),
    CONSOLE("Master", MixerPage.MASTER_MIXER)
}
