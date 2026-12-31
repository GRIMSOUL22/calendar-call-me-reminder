package com.calendarcallmereminder.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun parsesSnoozeCommandsInWordsAndDigits() {
        assertEquals(VoiceCommand.Snooze(5), VoiceCommandParser.parse("snooze five"))
        assertEquals(VoiceCommand.Snooze(5), VoiceCommandParser.parse("snooze 5 minutes"))
        assertEquals(VoiceCommand.Snooze(10), VoiceCommandParser.parse("snooze ten"))
        assertEquals(VoiceCommand.Snooze(10), VoiceCommandParser.parse("snooze 10"))
        assertEquals(VoiceCommand.Snooze(15), VoiceCommandParser.parse("snooze fifteen"))
        assertEquals(VoiceCommand.Snooze(15), VoiceCommandParser.parse("snooze 15 minutes"))
    }

    @Test
    fun incompleteSnoozeDoesNotTrigger() {
        assertNull(VoiceCommandParser.parse("snooze"))
        assertNull(VoiceCommandParser.parse("snooze twenty"))
    }

    @Test
    fun parsesRepeatAndReplayCommands() {
        assertEquals(VoiceCommand.Repeat, VoiceCommandParser.parse("repeat"))
        assertEquals(VoiceCommand.Repeat, VoiceCommandParser.parse("replay"))
        assertEquals(VoiceCommand.Repeat, VoiceCommandParser.parse("say again"))
        assertEquals(VoiceCommand.Repeat, VoiceCommandParser.parse("read again"))
    }

    @Test
    fun parsesDoneStopAndFinishCommands() {
        assertEquals(VoiceCommand.Done, VoiceCommandParser.parse("done"))
        assertEquals(VoiceCommand.Done, VoiceCommandParser.parse("okay done"))
        assertEquals(VoiceCommand.Done, VoiceCommandParser.parse("stop"))
        assertEquals(VoiceCommand.Done, VoiceCommandParser.parse("finish"))
    }

    @Test
    fun ignoresUnknownAndEmptyText() {
        assertNull(VoiceCommandParser.parse(""))
        assertNull(VoiceCommandParser.parse("   "))
        assertNull(VoiceCommandParser.parse("[unk]"))
        assertNull(VoiceCommandParser.parse("hello world"))
    }

    @Test
    fun extractsAndParsesFromVoskJson() {
        assertEquals(
            VoiceCommand.Snooze(15),
            VoiceCommandParser.parseFromVoskJson("""{"partial": "snooze fifteen"}""")
        )
        assertEquals(
            VoiceCommand.Done,
            VoiceCommandParser.parseFromVoskJson("""{"text": "ok done"}""")
        )
        assertEquals("", VoiceCommandParser.extractTextFromVoskJson("""{"text": ""}"""))
    }
}
