package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {
  @Test
  fun parsesNameplateCommandCaseInsensitively() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.CaptureNameplate),
        VoiceCommandParser.parse(" Capture Nameplate. "),
    )
  }

  @Test
  fun parsesDamageRoomAndSurface() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage("kitchen", "north wall")),
        VoiceCommandParser.parse("capture damage kitchen north wall"),
    )
  }

  @Test
  fun parsesDelimitedDamageRoomAndSurface() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage("utility room", "east wall")),
        VoiceCommandParser.parse("capture damage utility room, east wall"),
    )
  }

  @Test
  fun parsesFreeTextNote() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.Note("subfloor soft by the cabinet")),
        VoiceCommandParser.parse("note: subfloor soft by the cabinet"),
    )
  }

  @Test
  fun rejectsDamageCommandWithoutRoomOrSurface() {
    val result = VoiceCommandParser.parse("capture damage kitchen")
    assertTrue(result is VoiceCommandParseResult.Invalid)
  }
}
