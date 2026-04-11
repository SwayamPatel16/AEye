package com.example.aeye

import java.util.regex.Pattern

data class AeyeCommand(
    val type: CommandType,
    val app: String,
    val recipient: String? = null,
    val messageContent: String? = null,
    val foodItem: String? = null
)

enum class CommandType {
    OPEN_APP, SEND_MESSAGE, CHECK_UNREAD, READ_CHAT, READ_LAST_UNREAD, ORDER_FOOD, NEXT, CONFIRM, CANCEL, UNKNOWN,
    // CALL COMMANDS
    ANSWER_CALL,
    END_CALL,
    MAKE_CALL, // <-- Outgoing Call
    SPEAKER_ON, SPEAKER_OFF, MUTE_MIC, UNMUTE_MIC, HOLD_CALL, UNHOLD_CALL
}

class AeyeBrain {

    private fun String.containsAny(vararg words: String): Boolean {
        return words.any { this.contains(it) }
    }

    fun process(spokenText: String): AeyeCommand {
        val lowerText = spokenText.lowercase().trim()

        // 1. OUTGOING CALLS
        if (lowerText.startsWith("call ") || lowerText.startsWith("dial ")) {
            val name = lowerText.replace("call ", "").replace("dial ", "").trim()
            return AeyeCommand(CommandType.MAKE_CALL, "system", recipient = name)
        }

        // 2. INCOMING CALL HANDLING
        if (lowerText.containsAny("pick up", "answer", "receive", "accept", "take it", "take the call")) {
            return AeyeCommand(CommandType.ANSWER_CALL, "system")
        }
        if (lowerText.containsAny("end", "cut", "decline", "reject", "do not pick", "hang up", "busy", "disconnect")) {
            return AeyeCommand(CommandType.END_CALL, "system")
        }

        if (lowerText.containsAny("unmute", "un mute", "turn on mic", "turn on microphone", "unmute me", "unmute the call")) {
            return AeyeCommand(CommandType.UNMUTE_MIC, "system")
        } else if (lowerText.containsAny("mute", "silence", "quiet", "turn off mic", "mute me", "mute the call")) {
            return AeyeCommand(CommandType.MUTE_MIC, "system")
        }

        if (lowerText.containsAny("off speaker", "earpiece", "turn off speaker", "remove from speaker")) {
            return AeyeCommand(CommandType.SPEAKER_OFF, "system")
        } else if (lowerText.containsAny("speaker", "loud", "loudspeaker", "put on speaker")) {
            return AeyeCommand(CommandType.SPEAKER_ON, "system")
        }

        if (lowerText.containsAny("unhold", "resume", "take off hold", "continue")) {
            return AeyeCommand(CommandType.UNHOLD_CALL, "system")
        } else if (lowerText.containsAny("hold", "pause", "wait", "keep on hold", "put on hold")) {
            return AeyeCommand(CommandType.HOLD_CALL, "system")
        }

        // 3. NAVIGATION / SELECTION COMMANDS
        if (lowerText == "next" || lowerText.containsAny("read further", "further", "continue", "yes")) {
            return AeyeCommand(CommandType.NEXT, "")
        }
        if (lowerText.containsAny("order it", "order this", "order", "ok")) {
            return AeyeCommand(CommandType.CONFIRM, "")
        }
        if (lowerText.containsAny("close the app", "close app", "stop", "cancel")) {
            return AeyeCommand(CommandType.CANCEL, "")
        }

        // 4. FOOD ORDERING
        if (lowerText.contains("order") && (lowerText.contains("zomato") || lowerText.contains("swiggy"))) {
            val app = if (lowerText.contains("swiggy")) "swiggy" else "zomato"
            val food = lowerText.replace("open", "")
                .replace("order", "")
                .replace(app, "")
                .replace("and", "")
                .replace("a ", " ")
                .replace("  ", " ")
                .trim()
            return AeyeCommand(CommandType.ORDER_FOOD, app, foodItem = food)
        }

        // 5. WHATSAPP COMMANDS
        if (lowerText.startsWith("open") && lowerText.contains("and read the last message")) {
            val name = lowerText.replace("open", "").split("and read")[0].trim()
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name)
        }

        if (lowerText.startsWith("open") && (lowerText.contains("and read") || lowerText.contains("and check"))) {
            var name = lowerText.replace("open", "")
            name = name.split("and read")[0]
            name = name.split("and check")[0]
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name.trim())
        }

        if (lowerText.startsWith("read message from") || lowerText.startsWith("read messages from")) {
            val name = lowerText.replace("read messages from", "").replace("read message from", "").trim()
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name)
        }

        if (lowerText == "read them" || lowerText == "read it" || lowerText == "read messages") {
            return AeyeCommand(CommandType.READ_LAST_UNREAD, "whatsapp")
        }

        if (lowerText.contains("check") || lowerText.contains("new message")) {
            return AeyeCommand(CommandType.CHECK_UNREAD, "whatsapp")
        }

        if (lowerText.contains("message") || lowerText.contains("send")) {
            return extractMessageCommand(lowerText)
        }

        if (lowerText.startsWith("open")) {
            val name = lowerText.replace("open", "").trim()
            if (name == "whatsapp") return AeyeCommand(CommandType.OPEN_APP, "whatsapp")
            if (name == "zomato") return AeyeCommand(CommandType.OPEN_APP, "zomato")
            if (name == "swiggy") return AeyeCommand(CommandType.OPEN_APP, "swiggy")
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name)
        }

        return AeyeCommand(CommandType.UNKNOWN, "")
    }

    private fun extractMessageCommand(text: String): AeyeCommand {
        val app = "whatsapp"
        var recipient = ""
        var message = ""

        if (text.contains("saying")) {
            val parts = text.split("saying")
            if (parts.size >= 2) {
                val rawPre = parts[0].trim()
                message = parts[1].trim()
                recipient = rawPre.replace("open whatsapp and", "")
                    .replace("open whatsapp", "")
                    .replace("message", "")
                    .replace("send a", "")
                    .replace("send", "")
                    .trim()
                return AeyeCommand(CommandType.SEND_MESSAGE, app, recipient, message)
            }
        }
        val patternA = Pattern.compile("message\\s+([a-zA-Z\\s]+)\\s+(.*)")
        val matcherA = patternA.matcher(text)
        if (matcherA.find()) {
            recipient = matcherA.group(1) ?: ""
            message = matcherA.group(2) ?: ""
        }
        return AeyeCommand(CommandType.SEND_MESSAGE, app, recipient, message)
    }
}