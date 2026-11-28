package com.meta.wearable.dat.externalsampleapps.cameraaccess.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meta.wearable.dat.externalsampleapps.cameraaccess.BuildConfig
import com.meta.wearable.dat.externalsampleapps.cameraaccess.R
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.CaptureRecord
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.FieldCaptureViewModel
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.PhoneSpeechCommandListener
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import kotlinx.coroutines.launch

@Composable
fun FieldCaptureDialog(
    viewModel: FieldCaptureViewModel,
    isStreaming: Boolean,
    requestWearablesMicrophone: suspend () -> PermissionStatus,
    requestPhoneMicrophone: suspend () -> Boolean,
    startDeviceSpeech: ((String) -> Unit, (String) -> Unit) -> Boolean,
    stopDeviceSpeech: () -> Unit,
    capturePhoto: suspend () -> Bitmap?,
    onDismiss: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val speechUnavailableMessage = stringResource(R.string.fieldcapture_speech_unavailable)
  val phoneMicDeniedMessage = stringResource(R.string.fieldcapture_mic_denied)
  val datSpeechUnavailableMessage = stringResource(R.string.fieldcapture_dat_speech_unavailable)
  val wearableMicDeniedMessage = stringResource(R.string.fieldcapture_wearable_mic_denied)
  val isMockDeviceKitEnabled = remember(context) { MockDeviceKit.getInstance(context).isEnabled }
  var usePhoneSpeech by remember { mutableStateOf(isMockDeviceKitEnabled) }
  val transcriptHandler by rememberUpdatedState<(String) -> Unit> { transcript ->
    scope.launch { viewModel.acceptTranscript(transcript, capturePhoto) }
  }
  val errorHandler by rememberUpdatedState<(String) -> Unit> { message ->
    viewModel.reportVoiceError(message)
    if (message == speechUnavailableMessage) {
      viewModel.setListening(false)
    }
  }
  val phoneFallback by
      rememberUpdatedState<(String?) -> Unit> { reason ->
        reason?.let(viewModel::reportVoiceError)
        usePhoneSpeech = true
        scope.launch {
          if (requestPhoneMicrophone()) {
            viewModel.setListening(true)
          } else {
            usePhoneSpeech = false
            viewModel.setListening(false)
            viewModel.reportVoiceError(phoneMicDeniedMessage)
          }
        }
      }
  val deviceSpeechUnavailable by
      rememberUpdatedState<(String) -> Unit> { message -> phoneFallback(message) }
  val stopDeviceSpeechUpdated by rememberUpdatedState(stopDeviceSpeech)
  val listener =
      remember(context) {
        PhoneSpeechCommandListener(
            context = context,
            onTranscript = { transcriptHandler(it) },
            onError = { errorHandler(it) },
        )
      }

  LaunchedEffect(state.isListening, usePhoneSpeech) {
    if (state.isListening && usePhoneSpeech) listener.start() else listener.stop()
    if (!state.isListening) stopDeviceSpeechUpdated()
  }
  DisposableEffect(listener) {
    onDispose {
      listener.close()
      stopDeviceSpeechUpdated()
    }
  }

  Dialog(
      onDismissRequest = {
        usePhoneSpeech = false
        viewModel.setListening(false)
        stopDeviceSpeech()
        onDismiss()
      },
  ) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
    ) {
      Column(
          modifier =
              Modifier.heightIn(max = 680.dp)
                  .verticalScroll(rememberScrollState())
                  .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(stringResource(R.string.fieldcapture_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(
                if (isMockDeviceKitEnabled) R.string.fieldcapture_mock_audio_explanation
                else R.string.fieldcapture_device_speech_explanation,
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            stringResource(
                when {
                  !state.isListening -> R.string.fieldcapture_speech_source_inactive
                  usePhoneSpeech -> R.string.fieldcapture_speech_source_phone
                  else -> R.string.fieldcapture_speech_source_dat
                },
            ),
            modifier = Modifier.testTag("fieldcapture_speech_source"),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            stringResource(R.string.fieldcapture_public_storage_location),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            if (isStreaming) state.statusMessage
            else stringResource(R.string.fieldcapture_camera_not_streaming),
            style = MaterialTheme.typography.bodyMedium,
        )
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.lastTranscript.takeIf(String::isNotBlank)?.let {
          Text(
              stringResource(R.string.fieldcapture_heard, it),
              style = MaterialTheme.typography.bodySmall,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
              modifier = Modifier.testTag("fieldcapture_listen_button"),
              enabled = isStreaming && !state.isProcessing,
              onClick = {
                if (state.isListening) {
                  usePhoneSpeech = false
                  viewModel.setListening(false)
                  stopDeviceSpeech()
                } else {
                  scope.launch {
                    if (isMockDeviceKitEnabled) {
                      phoneFallback(null)
                    } else {
                      val permission = requestWearablesMicrophone()
                      if (permission == PermissionStatus.Granted) {
                        usePhoneSpeech = false
                        if (
                            startDeviceSpeech(
                                transcriptHandler,
                                deviceSpeechUnavailable,
                            )
                        ) {
                          viewModel.setListening(true)
                        } else {
                          phoneFallback(datSpeechUnavailableMessage)
                        }
                      } else {
                        phoneFallback(wearableMicDeniedMessage)
                      }
                    }
                  }
                }
              },
          ) {
            Text(
                stringResource(
                    if (state.isListening) R.string.fieldcapture_listening_stop
                    else R.string.fieldcapture_listening_start,
                ),
            )
          }
          OutlinedButton(
              onClick = {
                usePhoneSpeech = false
                viewModel.setListening(false)
                stopDeviceSpeech()
                viewModel.startNewJob()
              },
              enabled = !state.isProcessing,
          ) {
            Text(stringResource(R.string.fieldcapture_new_job_button))
          }
        }

        Text(
            stringResource(R.string.fieldcapture_voice_examples),
            style = MaterialTheme.typography.bodySmall,
        )
        state.currentJob?.let { job ->
          Text(
              stringResource(R.string.fieldcapture_job_id, job.jobId),
              style = MaterialTheme.typography.titleSmall,
          )
          job.captures.forEach { capture -> CaptureSummary(capture) }
          if (job.lineItems.isNotEmpty()) {
            Text(
                stringResource(R.string.fieldcapture_estimate_heading),
                style = MaterialTheme.typography.titleSmall,
            )
            job.lineItems.forEach { item ->
              Text(
                  stringResource(
                      R.string.fieldcapture_line_item,
                      item.code,
                      item.description,
                      item.unit,
                      (item.confidence * 100).toInt(),
                  ),
              )
            }
          }
          Text(
              stringResource(
                  when {
                    job.syncState == "uploaded" -> R.string.fieldcapture_upload_complete
                    BuildConfig.FIELD_CAPTURE_UPLOAD_URL.isBlank() ->
                        R.string.fieldcapture_upload_not_configured
                    else -> R.string.fieldcapture_upload_pending
                  },
              ),
              style = MaterialTheme.typography.bodySmall,
          )
          OutlinedButton(
              onClick = { shareJobJson(context, viewModel.jsonForSharing()) },
              enabled = job.captures.isNotEmpty(),
          ) {
            Text(stringResource(R.string.fieldcapture_share_json))
          }
        }
        OutlinedButton(
            modifier = Modifier.fillMaxWidth().testTag("fieldcapture_close_button"),
            onClick = {
              usePhoneSpeech = false
              viewModel.setListening(false)
              stopDeviceSpeech()
              onDismiss()
            },
        ) {
          Text(stringResource(R.string.fieldcapture_close))
        }
      }
    }
  }
}

@Composable
private fun CaptureSummary(capture: CaptureRecord) {
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(
        stringResource(
            R.string.fieldcapture_capture_heading,
            capture.kind.name.lowercase(),
            capture.capturedAt,
        ),
        style = MaterialTheme.typography.titleSmall,
    )
    capture.quality?.let { quality ->
      Text(
          stringResource(
              R.string.fieldcapture_quality,
              if (quality.isUsable) {
                stringResource(R.string.fieldcapture_usable)
              } else {
                qualityIssueText(quality.issues)
              },
          ),
          style = MaterialTheme.typography.bodySmall,
      )
    }
    capture.fields.forEach { (name, value) ->
      Text(
          stringResource(
              R.string.fieldcapture_field_value,
              name,
              value.value ?: stringResource(R.string.fieldcapture_not_extracted),
              (value.confidence * 100).toInt(),
          ),
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Composable
private fun qualityIssueText(issues: List<com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.QualityIssue>): String =
    run {
      val tooDark = stringResource(R.string.fieldcapture_quality_too_dark)
      val blurry = stringResource(R.string.fieldcapture_quality_blurry)
      val badFraming = stringResource(R.string.fieldcapture_quality_bad_framing)
      issues.joinToString {
        when (it) {
          com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.QualityIssue.TOO_DARK ->
              tooDark
          com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.QualityIssue.BLURRY ->
              blurry
          com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.QualityIssue.BAD_FRAMING ->
              badFraming
        }
      }
    }

private fun shareJobJson(context: Context, json: String?) {
  if (json == null) return
  val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_TEXT, json)
      }
  context.startActivity(
      Intent.createChooser(intent, context.getString(R.string.fieldcapture_share_chooser)),
  )
}
