package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

data class ExtractedField(
    val value: String? = null,
    val confidence: Double = 0.0,
    val source: String = "not_found",
)

enum class CaptureKind {
  NAMEPLATE,
  DAMAGE,
  NOTE,
}

enum class QualityIssue {
  TOO_DARK,
  BLURRY,
  BAD_FRAMING,
}

data class CaptureQuality(
    val meanLuminance: Double,
    val laplacianVariance: Double,
    val centerEdgeDensity: Double,
    val borderEdgeFraction: Double,
    val issues: List<QualityIssue>,
) {
  val isUsable: Boolean
    get() = issues.isEmpty()
}

data class CaptureRecord(
    val id: String,
    val kind: CaptureKind,
    val capturedAt: String,
    val evidenceFile: String?,
    val quality: CaptureQuality?,
    val fields: Map<String, ExtractedField>,
)

data class EstimateLineItem(
    val code: String,
    val description: String,
    val unit: String,
    val quantity: Double? = null,
    val confidence: Double,
)

data class JobRecord(
    val schemaVersion: Int = 1,
    val revision: Int = 1,
    val jobId: String,
    val createdAt: String,
    val updatedAt: String,
    val captures: List<CaptureRecord>,
    val lineItems: List<EstimateLineItem>,
    val syncState: String = "pending",
)

sealed interface VoiceCommand {
  data object CaptureNameplate : VoiceCommand

  data class CaptureDamage(val room: String, val surface: String) : VoiceCommand

  data class Note(val text: String) : VoiceCommand
}

sealed interface VoiceCommandParseResult {
  data class Parsed(val command: VoiceCommand) : VoiceCommandParseResult

  data class Invalid(val reason: VoiceCommandError) : VoiceCommandParseResult
}

enum class VoiceCommandError {
  UNKNOWN_COMMAND,
  UNKNOWN_ROOM,
  UNKNOWN_SURFACE,
}
