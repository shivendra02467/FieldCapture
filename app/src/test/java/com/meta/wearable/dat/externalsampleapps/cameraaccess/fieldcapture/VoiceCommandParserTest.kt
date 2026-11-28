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
  fun acceptsNaturalNameplatePhrasing() {
    listOf(
            "please capture the name plate",
            "take a picture of the nameplate",
            "could you photograph nameplate please",
        )
        .forEach { transcript ->
          assertEquals(
              transcript,
              VoiceCommandParseResult.Parsed(VoiceCommand.CaptureNameplate),
              VoiceCommandParser.parse(transcript),
          )
        }
  }

  @Test
  fun parsesDamageRoomAndSurface() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage("kitchen", "north wall")),
        VoiceCommandParser.parse("capture damage kitchen north wall"),
    )
  }

  @Test
  fun acceptsDamageLocationWithSpokenPrepositionsAndPunctuation() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage("kitchen", "north wall")),
        VoiceCommandParser.parse("Please capture damage in the kitchen, on the north wall."),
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
  fun parsesNoteWithoutColonFromSpeechRecognition() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.Note("Subfloor soft by the cabinet")),
        VoiceCommandParser.parse("Note Subfloor soft by the cabinet"),
    )
  }

  @Test
  fun acceptsNaturalNotePhrasingAndKeepsTheEntireNote() {
    assertEquals(
        VoiceCommandParseResult.Parsed(VoiceCommand.Note("water staining about 2 x 3 ft")),
        VoiceCommandParser.parse("Could you make a note that water staining about 2 x 3 ft."),
    )
  }

  @Test
  fun rejectsDamageCommandWithoutRoomOrSurface() {
    val result = VoiceCommandParser.parse("capture damage kitchen")
    assertTrue(result is VoiceCommandParseResult.Invalid)
  }
}
