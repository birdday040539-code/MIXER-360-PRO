package com.example

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.engine.AudioEffectSessionReceiver
import com.example.audio.engine.GlobalAudioEffectController
import com.example.ui.navigation.MixerConsoleApp
import com.example.ui.state.MixerViewModel
import com.example.ui.theme.Mixer360ProTheme

class MainActivity : ComponentActivity() {
    private val sessionReceiver = AudioEffectSessionReceiver()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        registerSessionReceiver()
        handleSessionIntent(intent)

        setContent {
            Mixer360ProTheme {
                val mixerViewModel: MixerViewModel = viewModel()
                MixerConsoleApp(viewModel = mixerViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSessionIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        handleSessionIntent(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(sessionReceiver) }
    }

    private fun registerSessionReceiver() {
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(sessionReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(sessionReceiver, filter)
        }
    }

    private fun handleSessionIntent(intent: Intent?) {
        val sessionId = intent?.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0) ?: 0
        if (sessionId > 0) {
            GlobalAudioEffectController.sharedInstance?.onAudioSessionOpened(sessionId)
        }
    }
}
