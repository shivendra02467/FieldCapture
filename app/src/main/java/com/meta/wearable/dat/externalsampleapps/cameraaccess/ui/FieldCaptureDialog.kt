package com.meta.wearable.dat.externalsampleapps.cameraaccess.ui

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
import com.meta.wearable.dat.externalsampleapps.cameraaccess.R
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.CaptureRecord
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.FieldCaptureViewModel
import com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture.PhoneSpeechCommandListener
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import com.meta.wearable.dat.mockdevice.api.speech.MockSpeechKit
import com.meta.wearable.dat.mockdevice.api.speech.MockSpeechSource
import kotlinx.coroutines.launch

@Composable
fun FieldCaptureDialog(
    viewModel: FieldCaptureViewModel,
    isStreaming: Boolean,
    requestWearablesMicrophone: suspend () -> PermissionStatus,
    requestPhoneMicrophone: suspend () -> Boolean,
    startDeviceSpeech: ((String) -> Unit, (String) -> Unit) -> Boolean,
    stopDeviceSpeech: () -> Unit,
    mockSpeechKit: MockSpeechKit?,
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
  val mockSpeechUnavailableMessage = stringResource(R.string.fieldcapture_mock_speech_unavailable)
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
            when {
              !isStreaming -> stringResource(R.string.fieldcapture_camera_not_streaming)
              state.lastTranscript.isNotBlank() || state.currentJob != null ->
                  state.statusMessage
              else -> stringResource(R.string.fieldcapture_ready)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (state.isListening) {
          Text(
              stringResource(
                  speechSourceString(
                      usePhoneSpeech = usePhoneSpeech,
                      isMockDeviceKitEnabled = isMockDeviceKitEnabled,
                      mockSpeechKit = mockSpeechKit,
                  ),
              ),
              modifier = Modifier.testTag("fieldcapture_speech_source"),
              style = MaterialTheme.typography.bodySmall,
          )
        }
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
                      val mockSpeech = mockSpeechKit
                      if (mockSpeech == null) {
                        phoneFallback(mockSpeechUnavailableMessage)
                      } else if (!requestPhoneMicrophone()) {
                        usePhoneSpeech = false
                        viewModel.setListening(false)
                        viewModel.reportVoiceError(phoneMicDeniedMessage)
                      } else {
                        usePhoneSpeech = false
                        mockSpeech.setTranscriptionSource(MockSpeechSource.LIVE_DEVICE_ASR)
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
                      }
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
              modifier = Modifier.testTag("fieldcapture_finish_button"),
              onClick = {
                usePhoneSpeech = false
                viewModel.setListening(false)
                stopDeviceSpeech()
                if (state.currentJob?.captures?.isNotEmpty() == true) {
                  viewModel.startNewJob()
                }
                onDismiss()
              },
              enabled = !state.isProcessing,
          ) {
            Text(
                stringResource(
                    if (state.currentJob?.captures?.isNotEmpty() == true) {
                      R.string.fieldcapture_finish_walk
                    } else {
                      R.string.fieldcapture_close
                    },
                ),
            )
          }
        }

        Text(
            stringResource(R.string.fieldcapture_voice_examples),
            style = MaterialTheme.typography.bodySmall,
        )
        state.currentJob?.let { job ->
          Text(
              stringResource(R.string.fieldcapture_saved_count, job.captures.size),
              style = MaterialTheme.typography.bodySmall,
          )
          job.captures.lastOrNull()?.let { CaptureSummary(it) }
        }
      }
    }
  }
}

private fun speechSourceString(
    usePhoneSpeech: Boolean,
    isMockDeviceKitEnabled: Boolean,
    mockSpeechKit: MockSpeechKit?,
): Int =
    when {
      usePhoneSpeech -> R.string.fieldcapture_speech_source_phone
      isMockDeviceKitEnabled && mockSpeechKit?.isListening != true ->
          R.string.fieldcapture_speech_source_mock_waiting
      isMockDeviceKitEnabled -> R.string.fieldcapture_speech_source_mock_live
      else -> R.string.fieldcapture_speech_source_dat
    }

@Composable
private fun CaptureSummary(capture: CaptureRecord) {
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(
        stringResource(
            R.string.fieldcapture_capture_heading,
            capture.kind.name.lowercase(),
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

