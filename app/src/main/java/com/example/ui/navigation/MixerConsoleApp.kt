package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.models.EngineConnectionState
import com.example.audio.models.EqBandId
import com.example.ui.components.LedStatusPill
import com.example.ui.components.MiniMusicPlayer
import com.example.ui.components.X32CompactMeterBridge
import com.example.ui.pages.analyzer.AnalyzerScreen
import com.example.ui.pages.audioeffects.AudioEffectsScreen
import com.example.ui.pages.dashboard.DashboardScreen
import com.example.ui.pages.fxeditor.FxEditorScreen
import com.example.ui.pages.fxrack.FxRackScreen
import com.example.ui.pages.graphiceq.GraphicEqScreen
import com.example.ui.pages.mastermixer.MasterMixerScreen
import com.example.ui.pages.parametriceq.ParametricEqScreen
import com.example.ui.pages.presetsettings.PresetSettingsScreen
import com.example.ui.state.MixerUiState
import com.example.ui.state.MixerViewModel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCoral
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCanvas
import com.example.ui.theme.StudioChannelStrip
import com.example.ui.theme.StudioInsetWell
import com.example.ui.theme.StudioRackSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MixerConsoleApp(
    viewModel: MixerViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val view = LocalView.current

    DisposableEffect(uiState.uiSettings.keepScreenOn) {
        view.keepScreenOn = uiState.uiSettings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(uiState.statusBannerMessage) {
        val msg = uiState.statusBannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBannerMessage()
        }
    }

    // System Back navigation across custom page stack
    BackHandler(enabled = uiState.currentPage != MixerPage.DASHBOARD) {
        val backTarget = when (uiState.currentPage) {
            MixerPage.FX_EDITOR -> MixerPage.FX_RACK
            else -> MixerPage.DASHBOARD
        }
        viewModel.navigateTo(backTarget)
    }

    val activeBottomGroup = when (uiState.currentPage) {
        MixerPage.DASHBOARD -> BottomNavGroup.HOME
        MixerPage.AUDIO_EFFECTS -> BottomNavGroup.EFFECTS
        MixerPage.PARAMETRIC_EQ, MixerPage.GRAPHIC_EQ -> BottomNavGroup.EQ
        MixerPage.FX_RACK, MixerPage.FX_EDITOR -> BottomNavGroup.FX
        MixerPage.ANALYZER, MixerPage.MASTER_MIXER, MixerPage.PRESETS_SETTINGS -> BottomNavGroup.CONSOLE
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioCanvas)
    ) {
        val useRail = maxWidth >= 700.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = StudioRackSurface,
                    contentColor = TextPrimary,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    BottomNavGroup.entries.forEach { group ->
                        val selected = group == activeBottomGroup
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                val target = when (group) {
                                    BottomNavGroup.EQ ->
                                        if (uiState.currentPage == MixerPage.PARAMETRIC_EQ) MixerPage.GRAPHIC_EQ
                                        else MixerPage.PARAMETRIC_EQ
                                    BottomNavGroup.FX ->
                                        if (uiState.currentPage == MixerPage.FX_RACK) MixerPage.FX_EDITOR
                                        else MixerPage.FX_RACK
                                    BottomNavGroup.CONSOLE ->
                                        when (uiState.currentPage) {
                                            MixerPage.MASTER_MIXER -> MixerPage.ANALYZER
                                            MixerPage.ANALYZER -> MixerPage.PRESETS_SETTINGS
                                            else -> MixerPage.MASTER_MIXER
                                        }
                                    else -> group.primaryPage
                                }
                                viewModel.navigateTo(target)
                            },
                            icon = {
                                Icon(
                                    imageVector = group.primaryPage.icon,
                                    contentDescription = group.label
                                )
                            },
                            label = {
                                Text(group.label, fontSize = 10.sp)
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = SignalCyan,
                                selectedTextColor = SignalCyan,
                                indicatorColor = SignalCyan.copy(alpha = 0.16f),
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = StudioCanvas,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        StudioConsoleTopBar(
                            uiState = uiState,
                            compact = true,
                            onSelectPage = viewModel::navigateTo,
                            onProbeEngine = viewModel::toggleEngineConnection
                        )
                    },
                    bottomBar = {
                        MiniMusicPlayer(
                            playerState = uiState.musicPlayer,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onPrevious = viewModel::skipPrevious,
                            onNext = viewModel::skipNext,
                            onExpandPlayer = { viewModel.navigateTo(MixerPage.AUDIO_EFFECTS) },
                            modifier = Modifier.navigationBarsPadding()
                        )
                    }
                ) { innerPadding ->
                    MixerPageContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = StudioCanvas,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    StudioConsoleTopBar(
                        uiState = uiState,
                        compact = false,
                        onSelectPage = viewModel::navigateTo,
                        onProbeEngine = viewModel::toggleEngineConnection
                    )
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioRackSurface)
                            .navigationBarsPadding()
                    ) {
                        MiniMusicPlayer(
                            playerState = uiState.musicPlayer,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onPrevious = viewModel::skipPrevious,
                            onNext = viewModel::skipNext,
                            onExpandPlayer = { viewModel.navigateTo(MixerPage.AUDIO_EFFECTS) }
                        )
                        NavigationBar(
                            containerColor = StudioRackSurface,
                            contentColor = TextPrimary,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            BottomNavGroup.entries.forEach { group ->
                                val selected = group == activeBottomGroup
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        val target = when (group) {
                                            BottomNavGroup.EQ ->
                                                if (uiState.currentPage == MixerPage.PARAMETRIC_EQ) MixerPage.GRAPHIC_EQ
                                                else MixerPage.PARAMETRIC_EQ
                                            BottomNavGroup.FX ->
                                                if (uiState.currentPage == MixerPage.FX_RACK) MixerPage.FX_EDITOR
                                                else MixerPage.FX_RACK
                                            BottomNavGroup.CONSOLE ->
                                                when (uiState.currentPage) {
                                                    MixerPage.MASTER_MIXER -> MixerPage.ANALYZER
                                                    MixerPage.ANALYZER -> MixerPage.PRESETS_SETTINGS
                                                    else -> MixerPage.MASTER_MIXER
                                                }
                                            else -> group.primaryPage
                                        }
                                        viewModel.navigateTo(target)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = group.primaryPage.icon,
                                            contentDescription = group.label
                                        )
                                    },
                                    label = {
                                        Text(group.label, fontSize = 10.sp)
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = SignalCyan,
                                        selectedTextColor = SignalCyan,
                                        indicatorColor = SignalCyan.copy(alpha = 0.16f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("bottom_nav_${group.name}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                MixerPageContent(
                    uiState = uiState,
                    viewModel = viewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun StudioConsoleTopBar(
    uiState: MixerUiState,
    compact: Boolean,
    onSelectPage: (MixerPage) -> Unit,
    onProbeEngine: () -> Unit
) {
    val conn = uiState.engineStatus.connectionState
    val connected = conn == EngineConnectionState.CONNECTED
    Surface(
        color = StudioRackSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "MIXER 360 PRO",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = SignalAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = "X32 CONSOLE",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = SignalAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    X32CompactMeterBridge(
                        leftDb = uiState.analyzerSnapshot.peakLeftDb,
                        rightDb = uiState.analyzerSnapshot.peakRightDb,
                        clippedLeft = uiState.analyzerSnapshot.clippedLeft,
                        clippedRight = uiState.analyzerSnapshot.clippedRight
                    )
                    LedStatusPill(
                        label = when (conn) {
                            EngineConnectionState.CONNECTED -> "DSP LIVE"
                            EngineConnectionState.ERROR -> "ERROR"
                            else -> "STANDBY"
                        },
                        ledColor = when (conn) {
                            EngineConnectionState.CONNECTED -> SignalEmerald
                            EngineConnectionState.ERROR -> SignalCoral
                            else -> SignalAmber
                        },
                        onClick = onProbeEngine
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

            // 9-Page X32 Backlit Bank Switcher Strip with automatic active-tab scrolling
            val stripState = rememberLazyListState()
            LaunchedEffect(uiState.currentPage) {
                stripState.animateScrollToItem(uiState.currentPage.ordinal)
            }
            LazyRow(
                state = stripState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(MixerPage.entries, key = { it.routeId }) { page ->
                    val selected = page == uiState.currentPage
                    Surface(
                        onClick = { onSelectPage(page) },
                        shape = RoundedCornerShape(5.dp),
                        color = if (selected) SignalAmber.copy(alpha = 0.18f) else StudioChannelStrip,
                        border = BorderStroke(
                            width = if (selected) 1.3.dp else 1.dp,
                            color = if (selected) SignalAmber else StudioBorder
                        ),
                        modifier = Modifier.testTag("top_strip_${page.routeId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "0${page.pageNumber}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (selected) SignalAmber else TextMuted
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = page.shortLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MixerPageContent(
    uiState: MixerUiState,
    viewModel: MixerViewModel,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState.currentPage) {
            MixerPage.DASHBOARD -> DashboardScreen(
                uiState = uiState,
                onNavigate = viewModel::navigateTo,
                onProbeEngine = viewModel::toggleEngineConnection,
                onSelectSignalGenerator = viewModel::setSignalGeneratorMode,
                onToggleGlobalEq = viewModel::toggleGlobalAudioEffect,
                onInputGainChange = { g -> viewModel.updateDspConfiguration { it.copy(inputGainDb = g) } },
                onPeqLowGainChange = { g -> viewModel.updateParametricBand(EqBandId.LOW, gainDb = g) },
                onTogglePeqBypass = viewModel::toggleParametricEqBypass,
                onFx1SendChange = { s -> viewModel.updateFxSlotLevels(0, sendLevelDb = s) },
                onToggleFx1Enabled = { viewModel.toggleFxSlotEnabled(0) },
                onMasterCompThreshChange = { t -> viewModel.updateMasterCompressor { it.copy(thresholdDb = t) } },
                onToggleMasterComp = { viewModel.updateMasterCompressor { it.copy(enabled = !it.enabled) } },
                onMasterVolumeChange = { vol -> viewModel.updateMasterMixer { it.copy(masterVolumeDb = vol) } },
                onToggleMasterMute = { viewModel.updateMasterMixer { it.copy(muted = !it.muted) } },
                onUpdateBassEnhancer = viewModel::updateBassEnhancer,
                onApplyBassProfile = viewModel::applyBassProfile,
                onSelectStereoFocus = viewModel::selectStereoChannelFocus,
                onTogglePlayPause = viewModel::togglePlayPause
            )
            MixerPage.AUDIO_EFFECTS -> AudioEffectsScreen(
                uiState = uiState,
                onUpdateBassEnhancer = viewModel::updateBassEnhancer,
                onApplyBassProfile = viewModel::applyBassProfile,
                onUpdateStereoSeparation = viewModel::updateStereoSeparation,
                onUpdateCompressor = viewModel::updateMasterCompressor,
                onUpdateLimiter = viewModel::updateMasterLimiter,
                onUpdateMaster = viewModel::updateMasterMixer,
                onSelectSignalGenerator = viewModel::setSignalGeneratorMode,
                onNavigate = viewModel::navigateTo
            )
            MixerPage.PARAMETRIC_EQ -> ParametricEqScreen(
                uiState = uiState,
                onSelectBand = viewModel::selectParametricBand,
                onUpdateBand = viewModel::updateParametricBand,
                onUpdateHpf = viewModel::updateParametricHpf,
                onUpdateLpf = viewModel::updateParametricLpf,
                onToggleBypass = viewModel::toggleParametricEqBypass,
                onReset = viewModel::resetParametricEq,
                onApplyPreset = viewModel::applyParametricPreset
            )
            MixerPage.GRAPHIC_EQ -> GraphicEqScreen(
                uiState = uiState,
                onBandGainChange = viewModel::updateGraphicEqBand,
                onFlatten = viewModel::flattenGraphicEq,
                onReset = viewModel::resetGraphicEq,
                onToggleBypass = viewModel::toggleGraphicEqBypass,
                onApplyPreset = viewModel::applyGraphicEqPreset
            )
            MixerPage.FX_RACK -> FxRackScreen(
                uiState = uiState,
                onToggleSlotEnabled = viewModel::toggleFxSlotEnabled,
                onToggleRoutingMode = viewModel::toggleFxSlotRoutingMode,
                onChangeSlotType = viewModel::changeFxSlotType,
                onUpdateSlotLevels = { idx, inp, out, wet, snd, ret ->
                    viewModel.updateFxSlotLevels(idx, inp, out, wet, snd, ret, null)
                },
                onEditSlot = viewModel::openFxEditorForSlot
            )
            MixerPage.FX_EDITOR -> FxEditorScreen(
                uiState = uiState,
                onSelectSlot = viewModel::selectFxEditorSlot,
                onChangeFxType = viewModel::changeFxSlotType,
                onToggleEnabled = viewModel::toggleFxSlotEnabled,
                onToggleRoutingMode = viewModel::toggleFxSlotRoutingMode,
                onUpdateParam = viewModel::updateFxParameter,
                onUpdateLevels = { idx, inp, out, wet, mix, snd, ret ->
                    viewModel.updateFxSlotLevels(idx, inp, out, wet, snd, ret, mix)
                },
                onSwitchBank = viewModel::switchFxCompareBank,
                onCopyActiveBank = viewModel::copyActiveBankToOther,
                onApplyPreset = viewModel::applyFxSlotPreset,
                onResetSlot = viewModel::resetFxSlot
            )
            MixerPage.ANALYZER -> AnalyzerScreen(
                uiState = uiState,
                onUpdateConfig = viewModel::updateAnalyzerConfig,
                onResetClips = viewModel::resetAnalyzerClips,
                onSelectSignalGenerator = viewModel::setSignalGeneratorMode
            )
            MixerPage.MASTER_MIXER -> MasterMixerScreen(
                uiState = uiState,
                onUpdateMaster = viewModel::updateMasterMixer,
                onUpdateCompressor = viewModel::updateMasterCompressor,
                onUpdateLimiter = viewModel::updateMasterLimiter,
                onUpdateBassEnhancer = viewModel::updateBassEnhancer,
                onApplyBassProfile = viewModel::applyBassProfile,
                onUpdateStereoSeparation = viewModel::updateStereoSeparation,
                onSelectStereoFocus = viewModel::selectStereoChannelFocus,
                onSelectOutputBus = viewModel::selectOutputBus,
                onSelectOutputDevice = viewModel::selectOutputDevice,
                onNavigate = viewModel::navigateTo
            )
            MixerPage.PRESETS_SETTINGS -> PresetSettingsScreen(
                uiState = uiState,
                onSavePreset = { name -> viewModel.savePreset(name) },
                onLoadPreset = viewModel::loadPreset,
                onRenamePreset = viewModel::renamePreset,
                onDeletePreset = viewModel::deletePreset,
                onSaveScene = viewModel::saveScene,
                onLoadScene = viewModel::loadScene,
                onRenameScene = viewModel::renameScene,
                onDeleteScene = viewModel::deleteScene,
                onUpdateDspConfig = viewModel::updateDspConfiguration,
                onUpdateUiSettings = viewModel::updateUiSettings
            )
        }
    }
}
