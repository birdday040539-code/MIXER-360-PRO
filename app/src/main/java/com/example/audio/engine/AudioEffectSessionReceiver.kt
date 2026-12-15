package com.example.audio.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

/**
 * Receives the optional session lifecycle broadcasts sent by compatible media players.
 * Receiving a broadcast is only a session notification; it is not proof that this app
 * owns the effect control or that the external audio is audibly being processed.
 */
class AudioEffectSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action != AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION &&
            action != AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        ) return

        // Android's AudioEffect contract includes both the player package and session ID.
        val playerPackage = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() } ?: return
        if (playerPackage == context.packageName) return

        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
        if (sessionId <= 0) return

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                GlobalAudioEffectController.sharedInstance?.onAudioSessionOpened(sessionId)
            }
            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                GlobalAudioEffectController.sharedInstance?.onAudioSessionClosed(sessionId)
            }
        }
    }
}
