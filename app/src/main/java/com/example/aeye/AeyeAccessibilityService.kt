package com.example.aeye

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

class AeyeAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private val LOG_TAG = "AeyeBlind"
    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private val brain = AeyeBrain()

    // CONSTANTS
    private val MODE_IDLE = 0
    private val MODE_SEND_MESSAGE = 1
    private val MODE_CHECK_UNREAD = 2
    private val MODE_READ_CHAT = 3

    // STATE
    private var currentMode = MODE_IDLE
    private var isListening = false
    private var isAutomationRunning = false
    private var targetContact = ""
    private var targetMessage = ""
    private var lastUnreadContact = ""
    private var retryCounter = 0

    // COMPONENTS
    private var speechRecognizer: SpeechRecognizer? = null
    private var speechIntent: Intent? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(VoiceListener())
        speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US)
        }
    }

    override fun onServiceConnected() {
        val info = serviceInfo
        info.flags = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        serviceInfo = info
        speak("Aeye Ready.")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (!isListening) {
                    isListening = true
                    speak("Listening...")
                    handler.postDelayed({
                        try {
                            speechRecognizer?.startListening(speechIntent)
                        } catch (e: Exception) {
                            isListening = false
                            speak("Mic Error")
                        }
                    }, 800)
                }
            }
            return true
        }
        return super.onKeyEvent(event)
    }

    inner class VoiceListener : RecognitionListener {
        override fun onResults(results: Bundle?) {
            isListening = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) onVoiceCommandReceived(matches[0])
        }
        override fun onError(error: Int) {
            isListening = false
            if (error == SpeechRecognizer.ERROR_NO_MATCH) speak("I didn't hear anything.")
        }
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun onVoiceCommandReceived(spokenText: String) {
        val command = brain.process(spokenText)
        isAutomationRunning = true
        retryCounter = 0

        when (command.type) {
            CommandType.READ_CHAT -> {
                speak("Opening ${command.recipient}")
                targetContact = command.recipient ?: ""
                currentMode = MODE_READ_CHAT
                openApp("whatsapp")
                handler.postDelayed(findSearchBarRunnable, 1000)
            }
            CommandType.CHECK_UNREAD -> {
                speak("Checking messages")
                currentMode = MODE_CHECK_UNREAD
                openApp("whatsapp")
                handler.postDelayed(scanUnreadRunnable, 3000)
            }
            CommandType.READ_LAST_UNREAD -> {
                if (lastUnreadContact.isNotEmpty()) {
                    speak("Opening chat with $lastUnreadContact")
                    targetContact = lastUnreadContact
                    currentMode = MODE_READ_CHAT
                    openApp("whatsapp")
                    handler.postDelayed(findSearchBarRunnable, 1000)
                } else {
                    speak("I don't remember any unread messages.")
                    isAutomationRunning = false
                }
            }
            CommandType.SEND_MESSAGE -> {
                speak("Messaging ${command.recipient}")
                targetContact = command.recipient ?: ""
                targetMessage = command.messageContent ?: ""
                currentMode = MODE_SEND_MESSAGE
                openApp("whatsapp")
                handler.postDelayed(findSearchBarRunnable, 1000)
            }
            CommandType.OPEN_APP -> {
                speak("Opening ${command.app}")
                openApp(command.app)
                isAutomationRunning = false
            }
            else -> speak("I didn't understand.")
        }
    }

    // --- 1. SEARCH & CLICK ---
    private val findSearchBarRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return
            val searchNode = findNodeByDesc(root, "Search") ?: findNodeById(root, "menu_search")
            if (searchNode != null) {
                val clickable = if (searchNode.isClickable) searchNode else findClickableParent(searchNode)
                clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                handler.postDelayed(typeNameRunnable, 1000)
            } else {
                handler.postDelayed(this, 500)
            }
        }
    }

    private val typeNameRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return
            val searchBox = findTopMostEditText(root)
            if (searchBox != null) {
                searchBox.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                val args = Bundle()
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, targetContact)
                searchBox.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                handler.postDelayed(clickContactRunnable, 3000)
            } else {
                handler.postDelayed(this, 500)
            }
        }
    }

    private val clickContactRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return

            if (root.findAccessibilityNodeInfosByText("No results").isNotEmpty()) {
                speak("Contact $targetContact not found.")
                isAutomationRunning = false
                performGlobalAction(GLOBAL_ACTION_BACK)
                return
            }

            val matches = root.findAccessibilityNodeInfosByText(targetContact)
            var bestNode: AccessibilityNodeInfo? = null

            for (node in matches) {
                if (node.className == "android.widget.EditText") continue
                if (node.className == "android.widget.ImageView") continue
                if (node.className?.toString()?.contains("TextView") == false) continue
                val desc = node.contentDescription?.toString() ?: ""
                if (desc.contains("Profile photo", ignoreCase = true)) continue

                bestNode = node
                break
            }

            if (bestNode != null) {
                val clickable = if (bestNode.isClickable) bestNode else findClickableParent(bestNode)
                clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK)

                if (currentMode == MODE_SEND_MESSAGE) {
                    handler.postDelayed(typeMessageRunnable, 2000)
                } else if (currentMode == MODE_READ_CHAT) {
                    retryCounter = 0
                    handler.postDelayed(waitForChatOpenRunnable, 1000)
                }
            } else {
                retryCounter++
                if (retryCounter > 10) {
                    speak("I cannot find $targetContact.")
                    isAutomationRunning = false
                } else handler.postDelayed(this, 500)
            }
        }
    }

    // --- 2. WAIT FOR CHAT ---
    private val waitForChatOpenRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return
            val inputBox = findBottomMostEditText(root)
            if (inputBox != null) {
                handler.postDelayed(readChatMessagesRunnable, 1000)
            } else {
                retryCounter++
                if (retryCounter > 8) {
                    speak("Chat didn't open.")
                    isAutomationRunning = false
                } else handler.postDelayed(this, 500)
            }
        }
    }

    // --- 3. FIX: STRICT FILTERING (No Payment/Camera/Attach) ---
    private val readChatMessagesRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return
            val allNodes = getAllNodes(root)

            val messages = ArrayList<Pair<Int, String>>()

            for (node in allNodes) {
                var text = node.text?.toString()
                if (text.isNullOrEmpty()) text = node.contentDescription?.toString()

                if (!text.isNullOrEmpty()) {
                    val lower = text!!.lowercase()

                    // --- BLOCKLIST (Bottom Bar Buttons) ---
                    if (lower == "payment") continue
                    if (lower == "attach") continue
                    if (lower == "camera") continue
                    if (lower.contains("sticker")) continue
                    if (lower.contains("emoji")) continue

                    // --- BLOCKLIST (Standard UI) ---
                    if (node.className == "android.widget.EditText") continue // Input box
                    if (lower == "message") continue
                    if (lower == "type a message") continue
                    if (lower.contains("voice message")) continue
                    if (lower.contains("navigate up")) continue
                    if (lower.contains("more options")) continue
                    if (lower.contains("hold to record")) continue
                    if (lower.contains("double tap")) continue

                    // --- BLOCKLIST (Timestamps) ---
                    if (text.length < 10 && (text.contains("AM") || text.contains("PM"))) continue

                    // --- BLOCKLIST (Sent Messages) ---
                    if (text.startsWith("You:")) continue

                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (messages.none { it.second == text }) {
                        messages.add(Pair(rect.top, text))
                    }
                }
            }

            // Sort Top to Bottom
            messages.sortBy { it.first }

            if (messages.isNotEmpty()) {
                val lastMsg = messages.last().second
                speak("The last message is: $lastMsg")
            } else {
                speak("I cannot see any text messages.")
            }
            isAutomationRunning = false
        }
    }

    // --- 4. SCANNERS & SENDERS ---
    private val scanUnreadRunnable: Runnable = object : Runnable {
        override fun run() {
            if (!isAutomationRunning) return
            val root = rootInActiveWindow ?: return

            val allNodes = getAllNodes(root)
            val unreadMap = mutableMapOf<String, String>()

            for (node in allNodes) {
                val desc = node.contentDescription?.toString() ?: ""
                if (desc.contains("unread", ignoreCase = true)) {
                    var name = ""
                    val countMatch = Regex("(\\d+)").find(desc)
                    val count = countMatch?.value ?: "New"

                    if (desc.contains(",")) {
                        name = desc.split(",")[0].replace("Message from", "").replace("Chat with", "").trim()
                    }
                    if (name.isEmpty() || name.contains("unread")) {
                        val parent = node.parent
                        if (parent != null) name = findNameInRow(parent)
                    }

                    if (name.isNotEmpty() && !name.lowercase().contains("chat")) {
                        unreadMap[name] = count
                        lastUnreadContact = name
                    }
                }
            }
            if (unreadMap.isNotEmpty()) {
                val sb = StringBuilder()
                for ((name, count) in unreadMap) sb.append("$count from $name. ")
                speak(sb.toString())
            } else speak("No new messages.")
            isAutomationRunning = false
        }
    }

    private val typeMessageRunnable: Runnable = object : Runnable {
        override fun run() {
            val root = rootInActiveWindow ?: return
            val inputBox = findBottomMostEditText(root)
            if (inputBox != null) {
                val args = Bundle()
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, targetMessage)
                inputBox.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                handler.postDelayed(clickSendRunnable, 1000)
            } else handler.postDelayed(this, 500)
        }
    }

    private val clickSendRunnable: Runnable = object : Runnable {
        override fun run() {
            val root = rootInActiveWindow ?: return
            val sendBtn = findNodeByDesc(root, "Send") ?: findNodeById(root, "send")
            if (sendBtn != null) {
                sendBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                speak("Message sent")
                handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME); isAutomationRunning = false }, 2000)
            } else handler.postDelayed(this, 500)
        }
    }

    // UTILS
    private fun getAllNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>()
        list.add(root)
        for (i in 0 until root.childCount) {
            root.getChild(i)?.let { list.addAll(getAllNodes(it)) }
        }
        return list
    }
    private fun findNameInRow(row: AccessibilityNodeInfo): String {
        for (i in 0 until row.childCount) {
            val child = row.getChild(i) ?: continue
            val text = child.text?.toString()
            val desc = child.contentDescription?.toString()
            if (!text.isNullOrEmpty() && !text.contains(":") && !text.contains("AM") && !text.contains("PM") && (desc == null || !desc.contains("unread"))) return text
        }
        return ""
    }
    private fun findBottomMostEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val all = findAllNodesByClass(root, "android.widget.EditText")
        return all.maxByOrNull { val r = Rect(); it.getBoundsInScreen(r); r.top }
    }
    private fun findTopMostEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val all = findAllNodesByClass(root, "android.widget.EditText")
        return all.minByOrNull { val r = Rect(); it.getBoundsInScreen(r); r.top }
    }
    private fun findAllNodesByClass(root: AccessibilityNodeInfo, className: String): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>()
        if (root.className?.toString() == className) list.add(root)
        for (i in 0 until root.childCount) {
            root.getChild(i)?.let { list.addAll(findAllNodesByClass(it, className)) }
        }
        return list
    }
    private fun findNodeByDesc(root: AccessibilityNodeInfo, desc: String): AccessibilityNodeInfo? {
        if (root.contentDescription?.toString()?.contains(desc, ignoreCase = true) == true) return root
        for (i in 0 until root.childCount) {
            val found = findNodeByDesc(root.getChild(i) ?: continue, desc)
            if (found != null) return found
        }
        return null
    }
    private fun findNodeById(root: AccessibilityNodeInfo, idPart: String): AccessibilityNodeInfo? {
        val list = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/$idPart")
        return if (list.isNotEmpty()) list[0] else null
    }
    private fun findClickableParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node
        while (!current.isClickable) { current = current.parent ?: return null }
        return current
    }
    private fun openApp(appName: String) {
        val pkg = when (appName.lowercase()) { "whatsapp" -> "com.whatsapp"; else -> "" }
        if (pkg.isNotEmpty()) {
            packageManager.getLaunchIntentForPackage(pkg)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(it)
            } ?: speak("App not installed.")
        }
    }
    private fun speak(text: String) { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "Aeye") }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onInit(status: Int) { if (status == TextToSpeech.SUCCESS) tts?.setLanguage(Locale.US) }
    override fun onDestroy() { super.onDestroy(); tts?.shutdown(); speechRecognizer?.destroy() }
}