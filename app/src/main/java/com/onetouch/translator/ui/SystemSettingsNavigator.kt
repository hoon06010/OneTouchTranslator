package com.onetouch.translator.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech

/**
 * Safely launches Android system settings screens for TTS voices, offline speech packs,
 * and application permissions across different OEM builds.
 */
object SystemSettingsNavigator {
    fun openTtsSettings(context: Context) {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(Settings.ACTION_SETTINGS)
        )
        launchFirstAvailable(context, candidates)
    }

    fun openOfflineSpeechSettings(context: Context) {
        val candidates = listOf(
            Intent("com.google.android.googlequicksearchbox.action.VOICE_IME_SETTINGS"),
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_SETTINGS)
        )
        launchFirstAvailable(context, candidates)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        launchFirstAvailable(context, listOf(intent, Intent(Settings.ACTION_SETTINGS)))
    }

    fun openBrowserUrl(context: Context, url: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        launchFirstAvailable(context, listOf(viewIntent))
    }

    private fun launchFirstAvailable(context: Context, intents: List<Intent>) {
        for (intent in intents) {
            val resolved = intent.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(resolved)
                true
            }.getOrDefault(false)
            if (started) return
        }
    }
}
