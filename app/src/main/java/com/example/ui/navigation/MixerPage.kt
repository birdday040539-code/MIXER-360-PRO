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
    DASHBOARD(1, "page_01_dashboard", "หน้าหลัก", "01 หน้าหลัก", Icons.Default.Dashboard),
    MUSIC_เครื่องเล่น(2, "page_02_music_player", "เครื่องเล่น", "02 เครื่องเล่นเพลง", Icons.Default.LibraryMusic),
    PARAMETRIC_อีควอไลเซอร์(3, "page_03_parametric_eq", "พารา อีควอไลเซอร์", "03 อีควอไลเซอร์พาราเมตริก", Icons.Default.GraphicEq),
    GRAPHIC_อีควอไลเซอร์(4, "page_04_graphic_eq", "กราฟิก อีควอไลเซอร์", "04 อีควอไลเซอร์ 31 แบนด์", Icons.Default.Equalizer),
    เอฟเฟกต์_RACK(5, "page_05_fx_rack", "เอฟเฟกต์", "05 แร็กเอฟเฟกต์ 8 ช่อง", Icons.Default.Tune),
    เอฟเฟกต์_EDITOR(6, "page_06_fx_editor", "ตั้งค่า เอฟเฟกต์", "06 ตั้งค่าเอฟเฟกต์", Icons.Default.AutoFixHigh),
    วิเคราะห์(7, "page_07_analyzer", "วิเคราะห์", "07 วิเคราะห์เสียง", Icons.Default.Analytics),
    มาสเตอร์_MIXER(8, "page_08_master_mixer", "มาสเตอร์", "08 มิกเซอร์หลัก", Icons.Default.VolumeUp),
    ตั้งค่า_SETTINGS(9, "page_09_presets_settings", "ตั้งค่า", "09 พรีเซ็ตและตั้งค่า", Icons.Default.Settings);

    companion object {
        fun fromIndex(index: Int): MixerPage = entries.getOrElse(index) { DASHBOARD }
    }
}

enum class BottomNavGroup(val label: String, val primaryPage: MixerPage) {
    หน้าหลัก("หน้าหลัก", MixerPage.DASHBOARD),
    เครื่องเล่น("เพลง", MixerPage.MUSIC_เครื่องเล่น),
    อีควอไลเซอร์("อีควอไลเซอร์", MixerPage.PARAMETRIC_อีควอไลเซอร์),
    เอฟเฟกต์("เอฟเฟกต์", MixerPage.เอฟเฟกต์_RACK),
    CONSOLE("มิกเซอร์", MixerPage.มาสเตอร์_MIXER)
}
