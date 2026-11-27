package com.meta.wearable.dat.externalsampleapps.cameraaccess.fieldcapture

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MlKitTextRecognizer {
  suspend fun recognize(bitmap: Bitmap): String =
      suspendCancellableCoroutine { continuation ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        continuation.invokeOnCancellation { recognizer.close() }
        recognizer
            .process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
              recognizer.close()
              if (continuation.isActive) continuation.resume(result.text)
            }
            .addOnFailureListener { error ->
              recognizer.close()
              if (continuation.isActive) {
                continuation.resumeWithException(TextRecognitionFailure(error))
              }
            }
      }
}

class TextRecognitionFailure(cause: Exception) :
    Exception("On-device text recognition failed.", cause)
