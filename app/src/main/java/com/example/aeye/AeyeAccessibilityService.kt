package com.example.aeye

import android.accessibilityservice.AccessibilityService
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityEvent
import android.util.Log
import java.util.Locale

class AeyeAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var lastSpokenText: String = ""

    // TIMESTAMPS
    private var lastTypingTime: Long = 0
    private var lastSentTime: Long = 0

    override fun onServiceConnected() { tts = TextToSpeech(this, this) }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setLanguage(Locale.US)
            isTtsReady = true
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!isTtsReady || event == null) return

        val packageName = event.packageName?.toString()?.lowercase() ?: ""
        if (!packageName.contains("whatsapp")) return

        val eventType = event.eventType
        val viewId = event.source?.viewIdResourceName?.toString()?.lowercase() ?: ""
        val text = event.text?.joinToString(", ") ?: ""
        val className = event.className?.toString()?.lowercase() ?: ""

        // --- TRACKER: EARN A "SEND TOKEN" BY TYPING ---
        // We detect typing, but we stay silent. We just record the time.
        if (eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED || className.contains("edittext")) {
            lastTypingTime = System.currentTimeMillis()
            return
        }

        // --- SCENARIO 1: DETECT SENT MESSAGE (Rapid Fire Fixed) ---
        // If we see the Checkmark/Status ID appear
        if (viewId.contains("id/status")) {

            // CONDITION 1: Did we type recently? (Within last 5 seconds)
            // This ensures we don't speak when just scrolling history.
            if (System.currentTimeMillis() - lastTypingTime < 5000) {

                // CONDITION 2: Anti-Spam (Reduced from 2000ms to 500ms)
                // If 0.5 seconds have passed since the last "Message Sent", we are good to go.
                if (System.currentTimeMillis() - lastSentTime > 500) {
                    speakNow("Message sent")

                    // Critical: Update the "Last Sent" time so we don't repeat immediately
                    lastSentTime = System.currentTimeMillis()

                    // Critical: Reset "Typing Time" to 0.
                    // This "spends" the token. You must type again to send again.
                    // This prevents the "Double Tick" update from triggering a second voice.
                    lastTypingTime = 0
                }
            }
            return
        }

        // --- SCENARIO 2: CLICKS (Opening Chats) ---
        if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (text.isNotEmpty() && !isControl(text)) {
                val chatName = extractChatName(text)
                // Filter out "Message" placeholder text
                if (chatName.lowercase() != "message" && !chatName.lowercase().contains("type a")) {
                    speakNow("Opened chat with $chatName")
                }
            }
        }

        // --- SCENARIO 3: OPENING APP ---
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (text.contains("Chats") || text.contains("Updates")) {
                // Don't say "Opened WhatsApp" if we are in the middle of a conversation (sent recently)
                if (System.currentTimeMillis() - lastSentTime > 3000) {
                    speakNow("Opened WhatsApp")
                }
            }
        }
    }

    // --- HELPER FUNCTIONS ---

    private fun speakNow(message: String) {
        // Strict duplicate check (prevents echo)
        if (message == lastSpokenText && System.currentTimeMillis() - lastSentTime < 500) return

        Log.d("Aeye_WhatsApp", "Speaking: $message")
        // Very short delay to keep it snappy
        try { Thread.sleep(200) } catch (e: Exception) {}
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, null)
        lastSpokenText = message
    }

    private fun isControl(text: String): Boolean {
        val t = text.lowercase()
        return t == "search" || t == "camera" || t == "more options" ||
                t == "calls" || t == "updates" || t == "communities" ||
                t == "selected" || t.contains("unread message") ||
                t == "message" || t.contains("voice message")
    }

    private fun extractChatName(fullText: String): String {
        return fullText.split(",")[0].trim()
    }

    override fun onInterrupt() {}
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}