package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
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
    DASHBOARD(1, "page_01_dashboard", "มิกเซอร์", "01 คอนโซลควบคุมเสียง (Mixer)", Icons.Default.Dashboard),
    GRAPHIC_EQ(2, "page_04_graphic_eq", "EQ 30", "02 กราฟิก EQ 30 แบนด์", Icons.Default.Equalizer),
    PARAMETRIC_EQ(3, "page_03_parametric_eq", "พาราเมตริก", "03 พาราเมตริก EQ", Icons.Default.GraphicEq),
    FX_RACK(4, "page_05_fx_rack", "แร็ก FX", "04 แร็กเอฟเฟ็ค 1-8", Icons.Default.Tune),
    FX_EDITOR(5, "page_06_fx_editor", "แก้ไข FX", "05 ตัวแก้ไขเอฟเฟ็คขั้นสูง", Icons.Default.AutoFixHigh),
    AUDIO_EFFECTS(6, "page_02_audio_effects", "ไดนามิกส์", "06 คอมเพรสเซอร์ & ซับเบส", Icons.Default.AutoFixHigh),
    ANALYZER(7, "page_07_analyzer", "วิเคราะห์", "07 RTA และตัวสร้างสัญญาณ", Icons.Default.Analytics),
    MASTER_MIXER(8, "page_08_master_mixer", "มาสเตอร์", "08 มาสเตอร์คอนโซลและบัส", Icons.Default.VolumeUp),
    PRESETS_SETTINGS(9, "page_09_presets_settings", "พรีเซ็ต", "09 บันทึกค่าและตั้งค่า", Icons.Default.Settings);

    companion object {
        fun fromIndex(index: Int): MixerPage = entries.getOrElse(index) { DASHBOARD }
    }
}

enum class BottomNavGroup(val label: String, val primaryPage: MixerPage) {
    MIXER("มิกเซอร์", MixerPage.DASHBOARD),
    EQ("EQ 30", MixerPage.GRAPHIC_EQ),
    FX("แร็ก FX", MixerPage.FX_RACK),
    DYNAMICS("ไดนามิกส์", MixerPage.AUDIO_EFFECTS),
    CONSOLE("มาสเตอร์", MixerPage.MASTER_MIXER)
}
