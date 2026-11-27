package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

object VoiceCommandParser {
  private val rooms =
      listOf(
          "living room",
          "dining room",
          "laundry room",
          "boiler room",
          "bedroom",
          "bathroom",
          "kitchen",
          "basement",
          "garage",
          "hallway",
          "attic",
          "office",
          "closet",
          "entryway",
      )
  private val surfaces =
      listOf(
          "north wall",
          "south wall",
          "east wall",
          "west wall",
          "subfloor",
          "countertop",
          "baseboard",
          "ceiling",
          "cabinet",
          "window",
          "door",
          "wall",
          "floor",
          "roof",
      )

  fun parse(transcript: String): VoiceCommandParseResult {
    val normalized = transcript.trim().trimEnd('.', '!', '?').replace(Regex("\\s+"), " ")
    if (normalized.equals("capture nameplate", ignoreCase = true)) {
      return VoiceCommandParseResult.Parsed(VoiceCommand.CaptureNameplate)
    }

    val noteMatch = Regex("^note\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(normalized)
    if (noteMatch != null) {
      return VoiceCommandParseResult.Parsed(VoiceCommand.Note(noteMatch.groupValues[1].trim()))
    }

    val damageMatch =
        Regex("^capture damage\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(normalized)
            ?: return VoiceCommandParseResult.Invalid(
                VoiceCommandError.UNKNOWN_COMMAND,
            )

    val location = damageMatch.groupValues[1].trim()
    val commaParts = location.split(',', limit = 2).map(String::trim)
    val room: String
    val surface: String
    if (commaParts.size == 2) {
      room = commaParts[0]
      surface = commaParts[1]
    } else {
      val normalizedLocation = location.lowercase()
      val matchedRoom = rooms.firstOrNull { normalizedLocation.startsWith("$it ") }
          ?: return VoiceCommandParseResult.Invalid(
              VoiceCommandError.UNKNOWN_ROOM,
          )
      room = matchedRoom
      val remainder = normalizedLocation.removePrefix(matchedRoom).trim()
      surface = surfaces.firstOrNull { remainder == it || remainder.startsWith("$it ") }
          ?: return VoiceCommandParseResult.Invalid(
              VoiceCommandError.UNKNOWN_SURFACE,
          )
    }

    if (room.isBlank() || surface.isBlank()) {
      return VoiceCommandParseResult.Invalid(VoiceCommandError.UNKNOWN_SURFACE)
    }
    return VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage(room, surface))
  }
}
