package com.example.aeye

import java.util.regex.Pattern

data class AeyeCommand(
    val type: CommandType,
    val app: String,
    val recipient: String? = null,
    val messageContent: String? = null
)

enum class CommandType {
    OPEN_APP,
    SEND_MESSAGE,
    CHECK_UNREAD,
    READ_CHAT,
    READ_LAST_UNREAD,
    UNKNOWN
}

class AeyeBrain {

    fun process(spokenText: String): AeyeCommand {
        var lowerText = spokenText.lowercase().trim()

        // 1. COMPLEX: "Open [Name] and read the last message"
        if (lowerText.startsWith("open") && lowerText.contains("and read the last message")) {
            // Logic: Cut out the instruction, keep the name
            // "open minor project and read the last message" -> "minor project"
            val name = lowerText.replace("open", "")
                .split("and read")[0] // Stops at "and read"
                .trim()
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name)
        }

        // 2. COMPLEX: "Open [Name] and read them"
        if (lowerText.startsWith("open") && (lowerText.contains("and read") || lowerText.contains("and check"))) {
            var name = lowerText.replace("open", "")
            name = name.split("and read")[0]
            name = name.split("and check")[0]
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name.trim())
        }

        // 3. SPECIFIC: "Read message from [Name]"
        if (lowerText.startsWith("read message from") || lowerText.startsWith("read messages from")) {
            val name = lowerText.replace("read messages from", "")
                .replace("read message from", "")
                .trim()
            return AeyeCommand(CommandType.READ_CHAT, "whatsapp", recipient = name)
        }

        // 4. CONTEXT: "Read them"
        if (lowerText == "read them" || lowerText == "read it" || lowerText == "read messages") {
            return AeyeCommand(CommandType.READ_LAST_UNREAD, "whatsapp")
        }

        // 5. CHECK MESSAGES
        if (lowerText.contains("check") || lowerText.contains("new message")) {
            return AeyeCommand(CommandType.CHECK_UNREAD, "whatsapp")
        }

        // 6. SEND MESSAGE
        if (lowerText.contains("message") || lowerText.contains("send")) {
            return extractMessageCommand(lowerText)
        }

        // 7. SIMPLE OPEN
        if (lowerText.startsWith("open")) {
            val name = lowerText.replace("open", "").trim()
            if (name == "whatsapp") return AeyeCommand(CommandType.OPEN_APP, "whatsapp")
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