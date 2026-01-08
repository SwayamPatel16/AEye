package com.example.aeye

import android.accessibilityservice.AccessibilityService
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.util.Log
import java.util.Locale

class AeyeAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Initialize the Text-to-Speech engine
        tts = TextToSpeech(this, this)
        Log.d("Aeye_Log", "Service Connected: Starting TTS Engine...")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)

            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("Aeye_Log", "English language is not supported on this device.")
            } else {
                isTtsReady = true
                Log.d("Aeye_Log", "TTS Engine is Ready!")
                speak("Aeye is active.")
            }
        } else {
            Log.e("Aeye_Log", "TTS Initialization Failed!")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Only speak if the TTS is ready and the event is a click
        if (isTtsReady && event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {

            // Get the text from the item that was clicked
            val textToSpeak = event.text?.toString()

            // Speak the text if it exists
            if (!textToSpeak.isNullOrEmpty()) {
                Log.d("Aeye_Log", "Speaking: $textToSpeak")
                speak("You clicked $textToSpeak")
            }
        }
    }

    private fun speak(message: String) {
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    override fun onInterrupt() {
        Log.d("Aeye_Log", "Service Interrupted")
    }

    override fun onDestroy() {
        if (tts != null) {
            tts?.stop()
            tts?.shutdown()
        }
        super.onDestroy()
    }
}
