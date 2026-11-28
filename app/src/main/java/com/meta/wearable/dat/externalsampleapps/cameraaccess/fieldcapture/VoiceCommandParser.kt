package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

object VoiceCommandParser {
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
          .sortedByDescending(String::length)

  private val nameplateCommand =
      Regex(
          """^(?:(?:please|hey)\s+)?(?:(?:could you|can you)\s+)?(?:(?:capture|take|photograph|snap)(?:\s+(?:a|the))?(?:\s+(?:photo|picture|image)(?:\s+of)?)?\s+)?(?:the\s+)?name\s*plate(?:\s+(?:please|now))?$""",
          RegexOption.IGNORE_CASE,
      )
  private val noteCommand =
      Regex(
          """^(?:(?:please|hey)\s+)?(?:(?:could you|can you)\s+)?(?:(?:make|write|add|take)\s+(?:a\s+)?note|note)(?:\s+that)?(?:\s+about)?(?:\s*:\s*|\s*,\s*|\s*[-–—]\s*|\s+)(.+?)\s*[.!?]*$""",
          RegexOption.IGNORE_CASE,
      )
  private val damageCommand =
      Regex(
          """^(?:(?:please|hey)\s+)?(?:(?:could you|can you)\s+)?(?:(?:capture|take|photograph|snap)(?:\s+(?:a|the))?(?:\s+(?:photo|picture|image)(?:\s+of)?)?\s+)?(?:the\s+)?damage\b\s*[:,]?\s*(.+)$""",
          RegexOption.IGNORE_CASE,
      )

  fun parse(transcript: String): VoiceCommandParseResult {
    val normalized =
        transcript.trim().replace(Regex("\\s+"), " ").trimEnd('.', '!', '?').trim()
    if (normalized.replace(Regex("""\bname\s+plate\b""", RegexOption.IGNORE_CASE), "nameplate")
            .matches(nameplateCommand)
    ) {
      return VoiceCommandParseResult.Parsed(VoiceCommand.CaptureNameplate)
    }

    val noteMatch = noteCommand.matchEntire(normalized)
    if (noteMatch != null) {
      val note = noteMatch.groupValues[1].trim()
      if (note.isNotEmpty()) {
        return VoiceCommandParseResult.Parsed(VoiceCommand.Note(note))
      }
    }

    val damageMatch = damageCommand.matchEntire(normalized)
        ?: return VoiceCommandParseResult.Invalid(VoiceCommandError.UNKNOWN_COMMAND)
    val location = damageMatch.groupValues[1].trim()
    val normalizedLocation =
        location
            .lowercase()
            .replace(Regex("""\b(?:in|at|on|the|of)\b"""), " ")
            .replace(Regex("""[,;:]+"""), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    val surface = surfaces.firstOrNull { normalizedLocation == it || normalizedLocation.endsWith(" $it") }
        ?: return VoiceCommandParseResult.Invalid(VoiceCommandError.UNKNOWN_SURFACE)
    val room = normalizedLocation.removeSuffix(surface).trim().trimEnd(',')
    if (room.isEmpty()) {
      return VoiceCommandParseResult.Invalid(VoiceCommandError.UNKNOWN_ROOM)
    }
    return VoiceCommandParseResult.Parsed(VoiceCommand.CaptureDamage(room, surface))
  }
}
