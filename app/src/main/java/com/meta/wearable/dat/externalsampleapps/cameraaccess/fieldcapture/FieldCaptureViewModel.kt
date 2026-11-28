package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonParseException
import com.meta.wearable.dat.externalsampleapps.cameraaccess.R
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FieldCaptureUiState(
    val currentJob: JobRecord? = null,
    val savedJobCount: Int = 0,
    val isProcessing: Boolean = false,
    val isListening: Boolean = false,
    val lastTranscript: String = "",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val lastQualityIssues: List<QualityIssue> = emptyList(),
)

class FieldCaptureViewModel(application: Application) : AndroidViewModel(application) {
  private val repository =
      FieldCaptureRepository(File(application.filesDir, FIELD_CAPTURE_DIRECTORY))
  private val publicExporter = FieldCapturePublicExporter(application.contentResolver)
  private val textRecognizer = MlKitTextRecognizer()
  private val _uiState = MutableStateFlow(FieldCaptureUiState())
  val uiState: StateFlow<FieldCaptureUiState> = _uiState.asStateFlow()

  init {
    _uiState.update {
      it.copy(
          statusMessage =
              getApplication<Application>().getString(R.string.fieldcapture_start_camera),
      )
    }
    viewModelScope.launch(Dispatchers.IO) {
      val savedJobs =
          try {
            repository.readAll()
          } catch (error: IOException) {
            reportStorageError(R.string.fieldcapture_read_failed, error)
            return@launch
          } catch (error: JsonParseException) {
            reportStorageError(R.string.fieldcapture_invalid_saved_json, error)
            return@launch
          }
      try {
        savedJobs.forEach { job ->
          job.captures.mapNotNull { it.evidenceFile }.distinct().forEach { path ->
            publicExporter.publishEvidence(repository.evidenceFile(path), job.jobId)
          }
          publicExporter.publishJob(job)
        }
        _uiState.update { it.copy(savedJobCount = savedJobs.size) }
      } catch (error: IOException) {
        reportStorageError(R.string.fieldcapture_public_export_failed, error)
      }
    }
  }

  private fun reportStorageError(messageId: Int, error: Exception) {
    val message =
        getApplication<Application>().getString(messageId, error.message ?: "")
    _uiState.update { it.copy(errorMessage = message, statusMessage = message) }
  }

  fun setListening(isListening: Boolean) {
    _uiState.update { it.copy(isListening = isListening) }
  }

  fun reportVoiceError(message: String) {
    _uiState.update { it.copy(errorMessage = message, statusMessage = message) }
  }

  suspend fun acceptTranscript(
      transcript: String,
      capturePhoto: suspend () -> Bitmap?,
  ) {
    val parsed = VoiceCommandParser.parse(transcript)
    if (parsed is VoiceCommandParseResult.Invalid) {
      _uiState.update {
        it.copy(
            lastTranscript = transcript,
            statusMessage = getApplication<Application>().getString(
                when (parsed.reason) {
                  VoiceCommandError.UNKNOWN_COMMAND -> R.string.fieldcapture_unknown_command
                  VoiceCommandError.UNKNOWN_ROOM -> R.string.fieldcapture_unknown_room
                  VoiceCommandError.UNKNOWN_SURFACE -> R.string.fieldcapture_unknown_surface
                },
            ),
            errorMessage = null,
            lastQualityIssues = emptyList(),
        )
      }
      return
    }

    val command = (parsed as VoiceCommandParseResult.Parsed).command
    if (_uiState.value.isProcessing) return
    _uiState.update {
      it.copy(
          isProcessing = true,
          lastTranscript = transcript,
          errorMessage = null,
          lastQualityIssues = emptyList(),
          statusMessage =
              getApplication<Application>().getString(R.string.fieldcapture_processing),
      )
    }

    try {
      when (command) {
        VoiceCommand.CaptureNameplate -> {
          val bitmap = capturePhoto() ?: return captureFailed()
          saveImageCapture(CaptureKind.NAMEPLATE, bitmap, emptyMap())
        }
        is VoiceCommand.CaptureDamage -> {
          val initialFields =
              mapOf(
                  "room" to ExtractedField(command.room, 0.96, "voice_command"),
                  "surface" to ExtractedField(command.surface, 0.94, "voice_command"),
                  "damage_type" to ExtractedField(),
                  "rough_size" to ExtractedField(),
              )
          val bitmap = capturePhoto() ?: return captureFailed()
          saveImageCapture(CaptureKind.DAMAGE, bitmap, initialFields)
        }
        is VoiceCommand.Note -> saveNote(command.text)
      }
    } catch (error: IOException) {
      setProcessingError(
          getApplication<Application>().getString(
              R.string.fieldcapture_save_failed,
              error.message ?: "",
          ),
      )
    } catch (error: TextRecognitionFailure) {
      setProcessingError(
          getApplication<Application>().getString(
              R.string.fieldcapture_ocr_failed,
              error.message ?: "",
          ),
      )
    } catch (error: JsonParseException) {
      setProcessingError(
          getApplication<Application>().getString(
              R.string.fieldcapture_json_failed,
              error.message ?: "",
          ),
      )
    } finally {
      _uiState.update { it.copy(isProcessing = false) }
    }
  }

  fun startNewJob() {
    _uiState.update {
      it.copy(
          currentJob = null,
          statusMessage = getApplication<Application>().getString(R.string.fieldcapture_new_job),
          errorMessage = null,
          lastQualityIssues = emptyList(),
      )
    }
  }

  fun markQueuedForUpload() {
    FieldCaptureUploadWorker.enqueue(getApplication())
  }

  private suspend fun saveImageCapture(
      kind: CaptureKind,
      bitmap: Bitmap,
      initialFields: Map<String, ExtractedField>,
  ) {
    val captureId = UUID.randomUUID().toString()
    val quality = assessBitmap(bitmap)
    val evidenceFile = withContext(Dispatchers.IO) { repository.saveEvidence(bitmap, captureId) }
    val fields =
        if (quality.isUsable) {
          val ocrText = textRecognizer.recognize(bitmap)
          when (kind) {
            CaptureKind.NAMEPLATE -> FieldExtractor.nameplate(ocrText)
            CaptureKind.DAMAGE -> {
              val room = initialFields.getValue("room").value.orEmpty()
              val surface = initialFields.getValue("surface").value.orEmpty()
              FieldExtractor.damage(room, surface, ocrText)
            }
            CaptureKind.NOTE -> initialFields
          }
        } else {
          initialFields
        }
    val capture =
        CaptureRecord(
            id = captureId,
            kind = kind,
            capturedAt = Instant.now().toString(),
            evidenceFile = "evidence/${evidenceFile.name}",
            quality = quality,
            fields = fields,
        )
    appendCapture(capture)
    if (quality.isUsable) {
      _uiState.update {
        it.copy(
            statusMessage =
                if (kind == CaptureKind.NAMEPLATE) {
                  getApplication<Application>().getString(R.string.fieldcapture_nameplate_saved)
                } else {
                  getApplication<Application>().getString(R.string.fieldcapture_damage_saved)
                },
            lastQualityIssues = emptyList(),
        )
      }
    } else {
      _uiState.update {
        it.copy(
            statusMessage =
                getApplication<Application>().getString(
                    R.string.fieldcapture_retake,
                    quality.issues.joinToString { issue -> issue.label() },
                ),
            lastQualityIssues = quality.issues,
        )
      }
    }
  }

  private suspend fun saveNote(text: String) {
    val capture =
        CaptureRecord(
            id = UUID.randomUUID().toString(),
            kind = CaptureKind.NOTE,
            capturedAt = Instant.now().toString(),
            evidenceFile = null,
            quality = null,
            fields = FieldExtractor.note(text),
        )
    appendCapture(capture, supplementalNote = text)
    _uiState.update {
      it.copy(
          statusMessage = getApplication<Application>().getString(R.string.fieldcapture_note_saved),
          lastQualityIssues = emptyList(),
      )
    }
  }

  private suspend fun appendCapture(capture: CaptureRecord, supplementalNote: String? = null) {
    withContext(Dispatchers.IO) {
      val existing = _uiState.value.currentJob
      val captures = existing?.captures.orEmpty().toMutableList()
      if (supplementalNote != null) {
        val damageIndex = captures.indexOfLast { it.kind == CaptureKind.DAMAGE }
        if (damageIndex >= 0) {
          val priorDamage = captures[damageIndex]
          val supplementalFields =
              FieldExtractor.damage(
                      priorDamage.fields["room"]?.value.orEmpty(),
                      priorDamage.fields["surface"]?.value.orEmpty(),
                      supplementalNote,
                  )
                  .filter { (name, value) ->
                    name in setOf("damage_type", "rough_size", "estimated_area_sq_ft") &&
                        value.value != null
                  }
          captures[damageIndex] = priorDamage.copy(fields = priorDamage.fields + supplementalFields)
        }
      }
      captures.add(capture)
      val job =
          existing?.copy(
              revision = existing.revision + 1,
              updatedAt = Instant.now().toString(),
              captures = captures,
          )
              ?: JobRecord(
                  jobId = UUID.randomUUID().toString(),
                  createdAt = Instant.now().toString(),
                  updatedAt = Instant.now().toString(),
                  captures = captures,
                  lineItems = emptyList(),
              )
      val suggested =
          EstimateLineItemCatalog.suggest(
              job.captures
                  .filter { it.quality?.isUsable != false }
                  .flatMap { it.fields.entries }
                  .associate { it.key to it.value },
          )
      val updatedJob = job.copy(lineItems = suggested)
      repository.saveJob(updatedJob)
      updatedJob.captures.mapNotNull { it.evidenceFile }.distinct().forEach { path ->
        publicExporter.publishEvidence(repository.evidenceFile(path), updatedJob.jobId)
      }
      publicExporter.publishJob(updatedJob)
      _uiState.update {
        it.copy(
            currentJob = updatedJob,
            savedJobCount = repository.readAll().size,
        )
      }
    }
    markQueuedForUpload()
  }

  private fun assessBitmap(bitmap: Bitmap): CaptureQuality {
    val width = 64
    val height = 64
    val sample = Bitmap.createScaledBitmap(bitmap, width, height, true)
    return try {
      val colors = IntArray(width * height)
      sample.getPixels(colors, 0, width, 0, 0, width, height)
      val luminance =
          IntArray(colors.size) { index ->
            val color = colors[index]
            val red = (color shr 16) and 0xff
            val green = (color shr 8) and 0xff
            val blue = color and 0xff
            (0.299 * red + 0.587 * green + 0.114 * blue).toInt()
          }
      CaptureQualityAssessor.assess(width, height, luminance)
    } finally {
      if (sample !== bitmap) sample.recycle()
    }
  }

  private fun captureFailed() {
    val message =
        getApplication<Application>().getString(R.string.fieldcapture_camera_capture_failed)
    _uiState.update {
      it.copy(
          statusMessage = message,
          errorMessage = message,
      )
    }
  }

  private fun setProcessingError(message: String) {
    _uiState.update { it.copy(statusMessage = message, errorMessage = message) }
  }

  private fun QualityIssue.label(): String =
      when (this) {
        QualityIssue.TOO_DARK ->
            getApplication<Application>().getString(R.string.fieldcapture_quality_too_dark)
        QualityIssue.BLURRY ->
            getApplication<Application>().getString(R.string.fieldcapture_quality_blurry)
        QualityIssue.BAD_FRAMING ->
            getApplication<Application>().getString(R.string.fieldcapture_quality_bad_framing)
      }

  companion object {
    private const val FIELD_CAPTURE_DIRECTORY = "field-capture"
  }

  class Factory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(FieldCaptureViewModel::class.java)) {
        @Suppress("UNCHECKED_CAST")
        return FieldCaptureViewModel(application) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class")
    }
  }
}
