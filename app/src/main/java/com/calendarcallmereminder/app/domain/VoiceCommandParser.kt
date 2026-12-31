package com.calendarcallmereminder.app.domain

sealed class VoiceCommand {
    data class Snooze(val minutes: Int) : VoiceCommand()
    data object Repeat : VoiceCommand()
    data object Done : VoiceCommand()
}

/**
 * Pure Kotlin deterministic parser for offline Vosk English command results.
 * No LLM, no network, zero Android framework dependency.
 */
object VoiceCommandParser {

    /**
     * Focused Vosk grammar list to boost command accuracy and reject background noise.
     */
    const val VOSK_GRAMMAR_JSON = """[
        "snooze five",
        "snooze ten",
        "snooze fifteen",
        "snooze five minutes",
        "snooze ten minutes",
        "snooze fifteen minutes",
        "snooze five minute",
        "snooze ten minute",
        "snooze fifteen minute",
        "snooze",
        "five",
        "ten",
        "fifteen",
        "repeat",
        "replay",
        "say again",
        "read again",
        "done",
        "stop",
        "okay done",
        "ok done",
        "finish",
        "[unk]"
    ]"""

    private val TEXT_FIELD_REGEX = Regex(""""(?:text|partial)"\s*:\s*"([^"]*)"""")

    fun extractTextFromVoskJson(json: String?): String {
        if (json.isNullOrBlank()) return ""
        return TEXT_FIELD_REGEX.find(json)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    fun parseFromVoskJson(json: String?): VoiceCommand? {
        return parse(extractTextFromVoskJson(json))
    }

    fun parse(rawTranscript: String?): VoiceCommand? {
        if (rawTranscript.isNullOrBlank()) return null

        val normalized = rawTranscript
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (normalized.isEmpty() || normalized == "unk") return null

        val words = normalized.split(" ")

        // Check Snooze 5 / 10 / 15 (check "fifteen" / "15" before "five" / "5")
        if ("snooze" in words) {
            return when {
                "fifteen" in words || "15" in words -> VoiceCommand.Snooze(15)
                "ten" in words || "10" in words -> VoiceCommand.Snooze(10)
                "five" in words || "5" in words -> VoiceCommand.Snooze(5)
                else -> null
            }
        }

        // Repeat / Replay
        if (
            "repeat" in words ||
            "replay" in words ||
            normalized == "say again" ||
            normalized == "read again" ||
            normalized.contains("say again") ||
            normalized.contains("read again")
        ) {
            return VoiceCommand.Repeat
        }

        // Done / Stop / Finish
        if ("done" in words || "stop" in words || "finish" in words) {
            return VoiceCommand.Done
        }

        return null
    }
}
